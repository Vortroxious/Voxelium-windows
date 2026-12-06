/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.voxelium.core.runtime

import io.github.voxelium.core.MockTransport
import io.github.voxelium.core.TempDir
import io.github.voxelium.core.accounts.HttpClient
import io.github.voxelium.core.accounts.JsonResponse
import io.github.voxelium.core.download.FileHash
import io.github.voxelium.core.logging.Logger
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class RuntimeTests {
    private fun runtime(dir: File, name: String, version: String, vararg exes: String) {
        val home = File(dir, name)
        home.mkdirs()
        File(home, "release").writeText("IMPLEMENTOR=\"Eclipse Adoptium\"\nJAVA_VERSION=\"$version\"\nOS_NAME=\"Windows\"\nOS_ARCH=\"amd64\"\n")
        for (e in exes) File(home, e).apply { parentFile.mkdirs(); writeText("exe") }
    }

    @Test
    fun discoversRuntimesAndPicksJavaw() {
        TempDir().use { tmp ->
            val dir = tmp.paths.runtimesDir
            runtime(dir, "temurin-8-jre", "1.8.0_472", "bin/java.exe", "bin/javaw.exe")
            runtime(dir, "temurin-21-jre", "21.0.9", "bin/java.exe")
            File(dir, ".unpack-x").mkdirs()
            val catalog = RuntimeCatalog(dir)
            val found = catalog.discover()
            assertEquals(listOf(21, 8), found.map { it.majorVersion })
            assertEquals("javaw.exe", found.first { it.majorVersion == 8 }.executable.name)
            assertEquals("java.exe", found.first { it.majorVersion == 21 }.executable.name)
            assertEquals("Windows", found[0].osName)
            assertEquals(21, catalog.best(17, found)?.majorVersion)
            assertNull(catalog.best(25, found))
        }
    }

    @Test
    fun majorVersions() {
        assertEquals(8, RuntimeCatalog.majorVersion("1.8.0_472"))
        assertEquals(17, RuntimeCatalog.majorVersion("17.0.17"))
        assertEquals(25, RuntimeCatalog.majorVersion("25"))
        assertNull(RuntimeCatalog.majorVersion("x"))
    }

    private val adoptium = """[{"binary":{"installer":{"link":"https://github.com/adoptium/x.msi"},
        "package":{"link":"https://github.com/adoptium/temurin21-binaries/releases/download/jdk-21.0.9%2B10/OpenJDK21U-jre_x64_windows_hotspot_21.0.9_10.zip",
        "checksum":"ABCDEF","size":48000000}},"release_name":"jdk-21.0.9+10"}]"""

    @Test
    fun findsTheWindowsZip() = runBlocking {
        var asked = ""
        val http = HttpClient { req -> asked = req.url; JsonResponse(200, adoptium.toByteArray()) }
        val pkg = JavaDownloads(http).latest(21)
        assertTrue(asked.contains("/latest/21/hotspot?architecture=x64&image_type=jre&os=windows"))
        assertTrue(pkg.url.endsWith(".zip"))
        assertEquals("abcdef", pkg.sha256)
        assertEquals("temurin-21-jre", pkg.directoryName)
        assertEquals(48000000L, pkg.size)
    }

    @Test
    fun missingJavaIsNotFound() = runBlocking {
        try {
            JavaDownloads({ JsonResponse(404, ByteArray(0)) }).latest(9)
            fail("expected NotFound")
        } catch (e: JavaDownloadException.NotFound) {
            assertEquals(9, e.major)
        }
    }

    private fun zip(entries: Map<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            for ((name, text) in entries) {
                z.putNextEntry(ZipEntry(name))
                z.write(text.toByteArray())
                z.closeEntry()
            }
        }
        return out.toByteArray()
    }

    @Test
    fun installsAVerifiedZip() = runBlocking {
        TempDir().use { tmp ->
            val bytes = zip(mapOf(
                "jdk-21.0.9+10-jre/release" to "JAVA_VERSION=\"21.0.9\"\n",
                "jdk-21.0.9+10-jre/bin/javaw.exe" to "exe",
                "jdk-21.0.9+10-jre/bin/java.exe" to "exe",
                "jdk-21.0.9+10-jre/lib/modules" to "m"
            ))
            val transport = MockTransport()
            transport.enqueue("https://e/jre.zip", MockTransport.Response.Ok(bytes))
            val pkg = JavaPackage(21, "jdk-21.0.9+10-jre", "https://e/jre.zip", FileHash.sha256(bytes), bytes.size.toLong())
            val home = JavaInstaller(tmp.paths.runtimesDir, transport, Logger()).install(pkg)
            assertEquals("temurin-21-jre", home.name)
            val rt = RuntimeCatalog(tmp.paths.runtimesDir).discover().single()
            assertEquals(21, rt.majorVersion)
            assertEquals("javaw.exe", rt.executable.name)
            assertTrue(File(home, "VOXELIUM-SOURCE.txt").readText().startsWith("Temurin jdk-21.0.9+10-jre"))
            assertEquals(listOf("temurin-21-jre"), tmp.paths.runtimesDir.list()!!.toList())
        }
    }

    @Test
    fun damagedDownloadIsRejected() = runBlocking {
        TempDir().use { tmp ->
            val transport = MockTransport()
            transport.enqueue("https://e/jre.zip", MockTransport.Response.Ok(zip(mapOf("a/release" to "x"))))
            try {
                JavaInstaller(tmp.paths.runtimesDir, transport, Logger()).install(JavaPackage(21, "r", "https://e/jre.zip", "00", null))
                fail("expected Checksum")
            } catch (_: JavaDownloadException.Checksum) {
            }
            assertFalse(File(tmp.paths.runtimesDir, "temurin-21-jre").exists())
        }
    }

    @Test
    fun unzipRefusesEntriesOutsideTheFolder() {
        TempDir().use { tmp ->
            val archive = File(tmp.dir, "evil.zip").apply { writeBytes(zip(mapOf("../evil.txt" to "x"))) }
            try {
                JavaInstaller.unzip(archive, File(tmp.dir, "out"))
                fail("expected Extract")
            } catch (_: JavaDownloadException.Extract) {
            }
            assertFalse(File(tmp.dir, "evil.txt").exists())
        }
    }
}
