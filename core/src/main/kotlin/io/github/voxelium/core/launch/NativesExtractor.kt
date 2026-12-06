/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * New for Windows: neither the Mac nor the Android core runs pre-1.19 natives as shipped.
 */

package io.github.voxelium.core.launch

import io.github.voxelium.core.paths.AppPaths
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

/**
 * Unpacks a pre-1.19 version's natives jars (LWJGL 2 / LWJGL 3.1–3.2 `.dll` files) into
 * `versions/<id>/natives`, which `-Djava.library.path` points at, as Mojang's launcher does.
 * 1.19+ versions need nothing here: LWJGL unpacks its own natives from the classpath jars.
 *
 * The folder is only rebuilt when the set of natives jars changes (a `.voxelium-natives` stamp),
 * so a second launch while the game holds the `.dll` files open doesn't fail.
 */
class NativesExtractor(private val paths: AppPaths) {
    /** Unpacks [natives] for [versionId]; returns the natives folder. */
    fun extract(versionId: String, natives: List<GameFilePlanner.LegacyNative>): File {
        val dir = paths.nativesDir(versionId)
        if (natives.isEmpty()) return dir
        val stamp = natives.joinToString("\n") { "${it.file.path} ${it.file.sha1 ?: "-"}" } + "\n"
        val stampFile = File(dir, STAMP)
        if (dir.isDirectory && runCatching { stampFile.readText() }.getOrNull() == stamp) return dir

        dir.deleteRecursively()
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Can't create $dir")
        for (n in natives) {
            val jar = paths.library(n.file.path!!)
            if (!jar.isFile) throw IOException("Missing natives jar ${jar.name}. Install the version again.")
            ZipFile(jar).use { zip ->
                for (entry in zip.entries()) {
                    val name = entry.name
                    if (entry.isDirectory || n.exclude.any { name.startsWith(it) }) continue
                    // Rejects absolute paths and `..` (zip slip).
                    val out = paths.resolve(name, dir)
                    out.parentFile?.mkdirs()
                    zip.getInputStream(entry).use { input -> out.outputStream().use { input.copyTo(it) } }
                }
            }
        }
        stampFile.writeText(stamp)
        return dir
    }

    companion object {
        const val STAMP = ".voxelium-natives"
    }
}
