/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Ported from Voxelium for Mac, Sources/LauncherCore/Content/ScreenshotFinder.swift.
 */

package io.github.voxelium.core.content

import java.io.File

/**
 * Finds the player's own picture of a game folder for the Play page's backdrop: the newest
 * screenshot (F2 in the game, `screenshots\*.png`), else the icon of the world played last
 * (`saves\<world>\icon.png`, which Minecraft writes when a world is left). Only reads files the
 * game wrote on this PC.
 */
class ScreenshotFinder(val gameDirectory: File) {
    enum class Kind { SCREENSHOT, WORLD_ICON }

    data class Found(val file: File, val kind: Kind, val modified: Long)

    /** The newest screenshot in this game folder. */
    fun latestScreenshot(): Found? =
        newest(files(File(gameDirectory, "screenshots")).filter { it.extension.lowercase() == "png" }, Kind.SCREENSHOT)

    /** The icon of the world in this folder that was written last. */
    fun latestWorldIcon(): Found? =
        newest(files(File(gameDirectory, "saves")).map { File(it, "icon.png") }.filter { it.isFile }, Kind.WORLD_ICON)

    companion object {
        /** The backdrop for the first folder, else the newest across the others: a screenshot wins over a world icon wherever it is. */
        fun backdrop(preferring: File?, others: List<File>): Found? {
            val first = preferring?.let { ScreenshotFinder(it) }
            val firstKey = preferring?.absoluteFile?.normalize()
            val rest = others.map { it.absoluteFile.normalize() }.filter { it != firstKey }.distinct().map { ScreenshotFinder(it) }
            first?.latestScreenshot()?.let { return it }
            rest.mapNotNull { it.latestScreenshot() }.maxByOrNull { it.modified }?.let { return it }
            first?.latestWorldIcon()?.let { return it }
            return rest.mapNotNull { it.latestWorldIcon() }.maxByOrNull { it.modified }
        }

        private fun files(dir: File): List<File> = dir.listFiles()?.filter { !it.name.startsWith(".") && !it.isHidden } ?: emptyList()

        private fun newest(files: List<File>, kind: Kind): Found? =
            files.filter { it.isFile }.map { Found(it, kind, it.lastModified()) }.maxByOrNull { it.modified }
    }
}
