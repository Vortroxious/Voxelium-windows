/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.voxelium.core.paths

import java.io.File

/**
 * Where Voxelium keeps its files: `%LOCALAPPDATA%\Voxelium` on Windows (minecraft\, runtimes\,
 * logs\, config\ below it, as on the Mac). Local rather than roaming AppData, because the game
 * files are gigabytes and belong to this PC.
 *
 * `VOXELIUM_HOME` overrides it (tests, a second copy). On another OS (working on the UI on a
 * Mac) it is `~/.voxelium-windows-dev`, so the real Mac app's files are never touched.
 */
object DataRoot {
    fun default(
        env: Map<String, String> = System.getenv(),
        osName: String = System.getProperty("os.name") ?: "",
        home: String = System.getProperty("user.home") ?: "."
    ): File {
        env["VOXELIUM_HOME"]?.takeIf { it.isNotBlank() }?.let { return File(it) }
        if (osName.lowercase().startsWith("windows")) {
            val local = env["LOCALAPPDATA"]?.takeIf { it.isNotBlank() } ?: File(home, "AppData\\Local").path
            return File(local, "Voxelium")
        }
        return File(home, ".voxelium-windows-dev")
    }
}
