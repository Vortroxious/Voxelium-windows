/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.voxelium.windows.platform

import io.github.voxelium.core.logging.Logger
import java.io.File
import java.net.URI

/** Opening things outside Voxelium: File Explorer, the browser. */
object Desktop {
    private val isWindows = System.getProperty("os.name").startsWith("Windows")
    private val isMac = System.getProperty("os.name").startsWith("Mac")

    /** Opens File Explorer with [file] selected ("Show in File Explorer"); a folder opens itself. */
    fun reveal(file: File) {
        runCatching {
            when {
                isWindows && file.isFile -> ProcessBuilder("explorer.exe", "/select,", file.absolutePath).start()
                isWindows -> ProcessBuilder("explorer.exe", file.absolutePath).start()
                isMac -> ProcessBuilder("open", "-R", file.absolutePath).start()
                else -> java.awt.Desktop.getDesktop().open(if (file.isDirectory) file else file.parentFile)
            }
        }.onFailure { Logger.shared.error("ui", "Could not show $file: $it") }
    }

    /** Opens [url] in the default browser. */
    fun browse(url: String) {
        runCatching { java.awt.Desktop.getDesktop().browse(URI(url)) }
            .onFailure { Logger.shared.error("ui", "Could not open the browser: $it") }
    }
}
