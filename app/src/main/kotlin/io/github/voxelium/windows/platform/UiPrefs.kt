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
    private const val UPDATE_AUTOMATIC = "VoxeliumUpdateCheckAutomatic"
    private const val UPDATE_LAST = "VoxeliumUpdateCheckLast"
    private const val UPDATE_DISMISSED = "VoxeliumUpdateDismissed"

    var accent: String?
        get() = node.get(ACCENT, null)
        set(value) { if (value == null) node.remove(ACCENT) else node.put(ACCENT, value); node.flush() }

    var animations: Boolean
        get() = node.getBoolean(ANIMATIONS, true)
        set(value) { node.putBoolean(ANIMATIONS, value); node.flush() }

    var updateCheckAutomatic: Boolean
        get() = node.getBoolean(UPDATE_AUTOMATIC, true)
        set(value) { node.putBoolean(UPDATE_AUTOMATIC, value); node.flush() }

    /** When the last update check succeeded (milliseconds since 1970). */
    var updateLastCheck: Long
        get() = node.getLong(UPDATE_LAST, 0)
        set(value) { node.putLong(UPDATE_LAST, value); node.flush() }

    /** The release version the player answered "Not now" to. */
    var updateDismissed: String?
        get() = node.get(UPDATE_DISMISSED, null)
        set(value) { if (value == null) node.remove(UPDATE_DISMISSED) else node.put(UPDATE_DISMISSED, value); node.flush() }
}
