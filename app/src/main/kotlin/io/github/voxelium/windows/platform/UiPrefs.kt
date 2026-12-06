/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.voxelium.windows.platform

import java.util.prefs.Preferences

/**
 * Small interface choices that the Mac keeps in UserDefaults (the accent colour, the
 * Animations switch). Java's Preferences keeps them under HKCU on Windows, and in a plist on
 * macOS during development. Game settings stay in config/settings.json, as on the Mac.
 */
object UiPrefs {
    private val node: Preferences = Preferences.userRoot().node("io/github/voxelium/windows")

    private const val ACCENT = "VoxeliumAccent"
    private const val ANIMATIONS = "VoxeliumAnimations"

    var accent: String?
        get() = node.get(ACCENT, null)
        set(value) { if (value == null) node.remove(ACCENT) else node.put(ACCENT, value); node.flush() }

    var animations: Boolean
        get() = node.getBoolean(ANIMATIONS, true)
        set(value) { node.putBoolean(ANIMATIONS, value); node.flush() }
}
