/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.voxelium.core.launch

import io.github.voxelium.core.Fixture
import io.github.voxelium.core.TempDir
import io.github.voxelium.core.accounts.OfflineIdentity
import io.github.voxelium.core.manifest.RemoteFile
import io.github.voxelium.core.manifest.VersionInfo
import io.github.voxelium.core.paths.PathException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class WindowsLaunchTests {
    @Test
    fun legacyVersionListsItsWindowsNatives() {
        TempDir().use { tmp ->
            val natives = GameFilePlanner(tmp.paths).legacyNatives(VersionInfo.decode(Fixture.text("1.12.2")))
            assertEquals(
                listOf("org.lwjgl.lwjgl:lwjgl-platform:2.9.4-nightly-20150209", "net.java.jinput:jinput-platform:2.0.5", "com.mojang:text2speech:1.10.3"),
                natives.map { it.library.name }
            )
            assertTrue(natives.all { it.file.path!!.endsWith("-natives-windows.jar") })
            assertTrue(natives.all { it.exclude == listOf("META-INF/") })
            // The macOS-only lwjgl-platform 2.9.2 entry is not used.
            assertFalse(natives.any { it.library.name.contains("2.9.2") })
        }
    }

    @Test
    fun legacyInstallDownloadsTheNativesJars() {
        TempDir().use { tmp ->
            val items = GameFilePlanner(tmp.paths).installItems(VersionInfo.decode(Fixture.text("1.12.2")))
            assertEquals(3, items.count { it.destination.name.endsWith("-natives-windows.jar") })
        }
    }

    @Test
    fun modernVersionHasNoLegacyNatives() {
        TempDir().use { tmp ->
            assertTrue(GameFilePlanner(tmp.paths).legacyNatives(VersionInfo.decode(Fixture.text("1.20.1"))).isEmpty())
        }
    }

    @Test
    fun legacyNativesArchPlaceholderIs64Bit() {
        TempDir().use { tmp ->
            val v = VersionInfo.decode(
                """{"id":"x","mainClass":"M","libraries":[{"name":"tv.twitch:twitch-platform:6.5","natives":{"windows":"natives-windows-${'$'}{arch}"},
                "downloads":{"classifiers":{"natives-windows-32":{"url":"https://e/32.jar","sha1":"a","size":1,"path":"t/32.jar"},
                "natives-windows-64":{"url":"https://e/64.jar","sha1":"b","size":1,"path":"t/64.jar"}}}}]}"""
            )
            assertEquals(listOf("t/64.jar"), GameFilePlanner(tmp.paths).legacyNatives(v).map { it.file.path })
        }
    }

    @Test
    fun classpathUsesTheSeparatorGiven() {
        TempDir().use { tmp ->
            val plan = LaunchPlanner(tmp.paths, classpathSeparator = ";").plan(VersionInfo.decode(Fixture.text("1.20.1")), OfflineIdentity.identity("Steve"))
            val cp = plan.jvmArguments[plan.jvmArguments.indexOf("-cp") + 1]
            assertEquals(plan.classpath.size, cp.split(";").size)
            assertFalse(cp.contains(":/") && !cp.contains(";"))
            // Mojang's Windows-only JVM argument for 1.20.1.
            assertTrue(plan.jvmArguments.contains("-XX:HeapDumpPath=MojangTricksIntelDriversForPerformance_javaw.exe_minecraft.exe.heapdump"))
            assertFalse(plan.jvmArguments.contains("-XstartOnFirstThread"))
        }
    }

    @Test
    fun legacyPlanPointsJavaAtTheNativesFolder() {
        TempDir().use { tmp ->
            val plan = LaunchPlanner(tmp.paths).plan(VersionInfo.decode(Fixture.text("1.12.2")), OfflineIdentity.identity("Steve"))
            assertTrue(plan.jvmArguments.contains("-Djava.library.path=" + tmp.paths.nativesDir("1.12.2").path))
        }
    }

    private fun jar(file: File, entries: Map<String, String>) {
        file.parentFile.mkdirs()
        ZipOutputStream(file.outputStream()).use { z ->
            for ((name, text) in entries) {
                z.putNextEntry(ZipEntry(name))
                z.write(text.toByteArray())
                z.closeEntry()
            }
        }
    }

    private fun native(tmp: TempDir, path: String, sha1: String, entries: Map<String, String>): GameFilePlanner.LegacyNative {
        jar(tmp.paths.library(path), entries)
        val v = VersionInfo.decode("""{"id":"x","mainClass":"M","libraries":[{"name":"a:b:1"}]}""")
        return GameFilePlanner.LegacyNative(v.libraries[0], RemoteFile(sha1, 1, "https://e/$path", path), listOf("META-INF/"))
    }

    @Test
    fun extractsDllsAndSkipsExcludedFolders() {
        TempDir().use { tmp ->
            val n = native(tmp, "a/b/1/b-1-natives-windows.jar", "s1", mapOf("lwjgl64.dll" to "dll", "META-INF/MANIFEST.MF" to "m", "sub/OpenAL64.dll" to "al"))
            val dir = NativesExtractor(tmp.paths).extract("1.12.2", listOf(n))
            assertEquals("dll", File(dir, "lwjgl64.dll").readText())
            assertEquals("al", File(dir, "sub/OpenAL64.dll").readText())
            assertFalse(File(dir, "META-INF").exists())
        }
    }

    @Test
    fun extractionIsKeptWhileTheJarsAreUnchanged() {
        TempDir().use { tmp ->
            val n = native(tmp, "a/b/1/b-1-natives-windows.jar", "s1", mapOf("lwjgl64.dll" to "dll"))
            val ex = NativesExtractor(tmp.paths)
            val dir = ex.extract("1.12.2", listOf(n))
            File(dir, "lwjgl64.dll").writeText("in use")
            ex.extract("1.12.2", listOf(n))
            assertEquals("in use", File(dir, "lwjgl64.dll").readText())
            // A different jar set rebuilds the folder.
            ex.extract("1.12.2", listOf(n.copy(file = n.file.copy(sha1 = "s2"))))
            assertEquals("dll", File(dir, "lwjgl64.dll").readText())
        }
    }

    @Test
    fun extractionRejectsPathsOutsideTheFolder() {
        TempDir().use { tmp ->
            val n = native(tmp, "a/b/1/evil.jar", "s1", mapOf("../../escape.dll" to "x"))
            try {
                NativesExtractor(tmp.paths).extract("1.12.2", listOf(n))
                fail("expected EscapesBase")
            } catch (_: PathException.EscapesBase) {
            }
            assertFalse(File(tmp.paths.versionsDir, "escape.dll").exists())
        }
    }
}
