/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Ported from Voxelium for Mac, Sources/LauncherCore/Runtime/RuntimeCatalog.swift.
 */

package io.github.voxelium.core.runtime

import java.io.File

/** A Java runtime found on disk, described by its `release` file. */
data class JavaRuntime(
    val name: String,
    val home: File,
    val javaVersion: String,
    val majorVersion: Int,
    val osName: String?,
    val osArch: String?
) {
    /**
     * The program that starts Minecraft: `bin\javaw.exe` on Windows (no console window), else
     * `bin\java.exe`, else `bin/java` (a runtime on another OS, in tests).
     */
    val executable: File
        get() = listOf("bin/javaw.exe", "bin/java.exe", "bin/java").map { File(home, it) }.firstOrNull { it.isFile }
            ?: File(home, "bin/javaw.exe")
}

/** Discovers runtimes under `runtimes\`: one folder per runtime with a `release` file. */
class RuntimeCatalog(val directory: File) {
    fun discover(): List<JavaRuntime> {
        val names = directory.list()?.sorted() ?: return emptyList()
        return names.mapNotNull { name ->
            if (name.startsWith(".")) return@mapNotNull null
            val home = File(directory, name)
            val text = runCatching { File(home, "release").readText() }.getOrNull() ?: return@mapNotNull null
            val props = parseRelease(text)
            val version = props["JAVA_VERSION"] ?: return@mapNotNull null
            val major = majorVersion(version) ?: return@mapNotNull null
            JavaRuntime(name, home, version, major, props["OS_NAME"], props["OS_ARCH"])
        }
    }

    /** The runtime of exactly [major], else the smallest newer one. */
    fun best(major: Int, runtimes: List<JavaRuntime> = discover()): JavaRuntime? =
        runtimes.firstOrNull { it.majorVersion == major } ?: runtimes.filter { it.majorVersion > major }.minByOrNull { it.majorVersion }

    companion object {
        /** Parses `KEY="value"` lines from a JDK `release` file. */
        fun parseRelease(text: String): Map<String, String> {
            val out = mutableMapOf<String, String>()
            for (line in text.lines()) {
                val eq = line.indexOf('=')
                if (eq < 0) continue
                var value = line.substring(eq + 1).trim()
                if (value.length >= 2 && value.startsWith("\"") && value.endsWith("\"")) value = value.substring(1, value.length - 1)
                out[line.substring(0, eq).trim()] = value
            }
            return out
        }

        /** "1.8.0_402" → 8, "17.0.10" → 17, "21" → 21. */
        fun majorVersion(v: String): Int? {
            val parts = v.split(".")
            val first = parts.firstOrNull()?.toIntOrNull() ?: return null
            return if (first == 1 && parts.size > 1) parts[1].toIntOrNull() else first
        }
    }
}
