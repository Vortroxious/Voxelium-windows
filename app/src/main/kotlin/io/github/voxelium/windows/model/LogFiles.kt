/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (LogFiles in Settings/LogsView.swift). Windows keeps one log per game
 * start (logs\game-<version>-<time>.log) instead of one jvm.log.
 */

package io.github.voxelium.windows.model

import io.github.voxelium.core.paths.AppPaths
import java.io.File

object LogFiles {
    fun launcherLog(paths: AppPaths?): File? = paths?.let { File(it.logsDir, "launcher.log") }?.takeIf { it.isFile }

    /** The newest game log. */
    fun latestGameLog(paths: AppPaths?): File? =
        paths?.logsDir?.listFiles { f -> f.isFile && f.name.startsWith("game-") && f.name.endsWith(".log") }?.maxByOrNull { it.lastModified() }

    /** The files to share when asking for help: Voxelium's log and the last game's. */
    fun existing(paths: AppPaths?): List<File> = listOfNotNull(launcherLog(paths), latestGameLog(paths))

    /** The last [lines] lines of the newest game log. */
    fun gameLogTail(paths: AppPaths?, lines: Int = 60): String? {
        val file = latestGameLog(paths) ?: return null
        val all = runCatching { file.readLines(Charsets.UTF_8) }.getOrNull() ?: return null
        return all.takeLast(lines).joinToString("\n").ifBlank { null }
    }
}
