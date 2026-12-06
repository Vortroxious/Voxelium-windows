/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Ported from Voxelium for Mac, Sources/LauncherCore/Runtime/JavaDownloads.swift. Windows: Temurin
 * publishes JREs 8, 17, 21 and 25 for Windows x64 as .zip, so Azul Zulu (the Mac's Java 8 on Apple
 * Silicon) isn't needed.
 */

package io.github.voxelium.core.runtime

import io.github.voxelium.core.accounts.HttpClient
import io.github.voxelium.core.accounts.HttpHeaders
import io.github.voxelium.core.accounts.HttpRequest
import io.github.voxelium.core.accounts.OkHttpJsonClient
import io.github.voxelium.core.download.DownloadException
import io.github.voxelium.core.download.FileHash
import io.github.voxelium.core.download.HttpTransport
import io.github.voxelium.core.download.OkHttpTransport
import io.github.voxelium.core.logging.Logger
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import java.util.zip.ZipFile

/** A Java runtime archive to download: the newest GA Temurin JRE from Adoptium, found at install time. */
data class JavaPackage(
    val major: Int,
    /** e.g. "jdk-25.0.1+8-jre" */
    val release: String,
    val url: String,
    val sha256: String,
    val size: Long?
) {
    /** Folder name under `runtimes\`, e.g. "temurin-25-jre". */
    val directoryName: String get() = "temurin-$major-jre"
}

sealed class JavaDownloadException(message: String) : Exception(message) {
    data class NotFound(val major: Int) : JavaDownloadException("No Java $major runtime is published for Windows x64.")
    data class BadResponse(val what: String) : JavaDownloadException("Unexpected response from $what.")
    data class Checksum(val expected: String, val actual: String) :
        JavaDownloadException("The Java download is damaged (SHA-256 ${actual.take(12)}…, expected ${expected.take(12)}…).")
    data class Extract(val detail: String) : JavaDownloadException("The Java archive could not be unpacked: $detail")
}

class JavaDownloads(
    private val http: HttpClient = OkHttpJsonClient(),
    /** Adoptium's names: "windows" / "x64". */
    private val os: String = "windows",
    private val arch: String = "x64"
) {
    suspend fun latest(major: Int): JavaPackage {
        val url = "https://api.adoptium.net/v3/assets/latest/$major/hotspot?architecture=$arch&image_type=jre&os=$os&vendor=eclipse"
        val r = http.send(HttpRequest(url, headers = mapOf("Accept" to "application/json", "User-Agent" to HttpHeaders.userAgent)))
        if (r.status == 404) throw JavaDownloadException.NotFound(major)
        val list = runCatching { Json.parseToJsonElement(r.data.decodeToString()) as? JsonArray }.getOrNull()
        if (r.status != 200 || list == null) throw JavaDownloadException.BadResponse("Adoptium (HTTP ${r.status})")
        // The .zip package (the API also lists .msi installers separately).
        for (entry in list) {
            val binary = (entry as? JsonObject)?.get("binary") as? JsonObject ?: continue
            val pkg = binary["package"] as? JsonObject ?: continue
            val link = (pkg["link"] as? JsonPrimitive)?.content ?: continue
            if (!link.endsWith(".zip")) continue
            val sum = (pkg["checksum"] as? JsonPrimitive)?.content ?: continue
            val release = ((entry["release_name"] as? JsonPrimitive)?.content) ?: continue
            return JavaPackage(major, release, link, sum.lowercase(), (pkg["size"] as? JsonPrimitive)?.longOrNull)
        }
        throw JavaDownloadException.NotFound(major)
    }

    companion object {
        /** The Java feature versions the launcher installs (GameRuntime.BUNDLED_JAVA). */
        val MAJORS = listOf(8, 17, 21, 25)
    }
}

/**
 * Downloads, verifies and unpacks a [JavaPackage] into `runtimes\<name>\`, laid out so
 * [RuntimeCatalog] finds it (`release` and `bin\` at the top).
 */
class JavaInstaller(
    val runtimesDir: File,
    private val transport: HttpTransport = OkHttpTransport(),
    private val log: Logger = Logger.shared
) {
    suspend fun install(pkg: JavaPackage): File {
        val dest = File(runtimesDir, pkg.directoryName)
        log.info("java", "Downloading Temurin ${pkg.release}")
        val response = transport.download(pkg.url)
        val archive = response.file
        try {
            if (response.statusCode !in 200..299) throw DownloadException.HttpStatus(response.statusCode, pkg.url)
            val actual = FileHash.sha256(archive)
            if (actual != pkg.sha256) throw JavaDownloadException.Checksum(pkg.sha256, actual)

            runtimesDir.mkdirs()
            val staging = File(runtimesDir, ".unpack-${UUID.randomUUID()}")
            try {
                unzip(archive, staging)
                val home = findHome(staging) ?: throw JavaDownloadException.Extract("no `release` file with `bin\\java.exe` inside")
                if (dest.exists() && !dest.deleteRecursively()) throw IOException("Can't replace $dest (is Minecraft running on it?)")
                Files.move(home.toPath(), dest.toPath(), StandardCopyOption.ATOMIC_MOVE)
            } finally {
                staging.deleteRecursively()
            }
            // Which package this came from, for updates and Settings → Diagnostics.
            File(dest, "VOXELIUM-SOURCE.txt").writeText("Temurin ${pkg.release}\n${pkg.url}\nsha256 ${pkg.sha256}\n")
            log.info("java", "Installed Java ${pkg.major} at $dest")
            return dest
        } finally {
            archive.delete()
        }
    }

    companion object {
        /** Unpacks [archive] into [dir], refusing entries that would land outside it. */
        internal fun unzip(archive: File, dir: File) {
            val base = dir.canonicalFile
            try {
                ZipFile(archive).use { zip ->
                    for (entry in zip.entries()) {
                        val out = File(base, entry.name).canonicalFile
                        if (!out.path.startsWith(base.path + File.separator)) throw JavaDownloadException.Extract("bad entry ${entry.name}")
                        if (entry.isDirectory) { out.mkdirs(); continue }
                        out.parentFile.mkdirs()
                        zip.getInputStream(entry).use { input -> out.outputStream().use { input.copyTo(it) } }
                    }
                }
            } catch (e: java.util.zip.ZipException) {
                throw JavaDownloadException.Extract(e.message ?: "not a zip file")
            }
        }

        /** The shallowest folder holding a `release` file and `bin\java.exe` (or `bin/java`). */
        internal fun findHome(dir: File): File? = dir.walkTopDown()
            .filter { it.name == "release" && it.isFile }
            .map { it.parentFile }
            .filter { home -> listOf("bin/java.exe", "bin/javaw.exe", "bin/java").any { File(home, it).isFile } }
            .minByOrNull { it.path.count { c -> c == File.separatorChar } }
    }
}
