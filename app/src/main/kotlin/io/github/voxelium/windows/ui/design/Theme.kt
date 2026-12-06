/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/Design/VoxeliumTheme.swift), itself from
 * Voxelium for iOS. The same colours, corners and margins.
 */

package io.github.voxelium.windows.ui.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** A colour from a 0xRRGGBB value. */
fun hex(rgb: Long): Color = Color(0xFF000000 or rgb)

/** Voxelium's colours for one appearance (dark or light), with the chosen accent mixed in. */
@Immutable
data class VXColors(
    val dark: Boolean,
    val accent: AccentPalette,
    val tertiary: Color,
    val tertiaryContainer: Color,
    val onTertiaryContainer: Color,
    val background: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val surfaceLowest: Color,
    val surfaceLow: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val surfaceHighest: Color,
    val outline: Color,
    val outlineVariant: Color,
    val error: Color,
    val errorContainer: Color,
    /** The Mac sidebar's material, as a solid colour (Windows has no vibrancy here). */
    val sidebar: Color,
    /** The Mac window's title bar. */
    val titleBar: Color,
) {
    val primary get() = accent.primary
    val onPrimary get() = accent.onPrimary
    val primaryContainer get() = accent.primaryContainer
    val onPrimaryContainer get() = accent.onPrimaryContainer
    val secondary get() = accent.secondary
    val secondaryContainer get() = accent.secondaryContainer
    val onSecondaryContainer get() = accent.onSecondaryContainer
    val highlight get() = accent.highlight
    val onHighlight get() = accent.onHighlight
    val highlightBorder get() = accent.highlightBorder

    /** A loader badge's background and text colours. */
    fun loaderColors(loader: String?, isModpack: Boolean): Pair<Color, Color> {
        fun pick(d: Long, l: Long) = hex(if (dark) d else l)
        if (isModpack) return pick(0x23423A, 0xD7EDE3) to pick(0xCFE9DD, 0x0C2E23)
        return when (loader?.lowercase()) {
            "fabric" -> pick(0x2D2A45, 0xE6E2FF) to pick(0xC9C2FF, 0x3B3189)
            "quilt" -> pick(0x3A3524, 0xF6EBC4) to pick(0xF2DFA6, 0x5A4500)
            "forge" -> pick(0x3A2B26, 0xF8E0D4) to pick(0xF5C3A9, 0x6B2E12)
            "neoforge" -> pick(0x45302A, 0xFFDCD0) to pick(0xFFC9B8, 0x7A2A10)
            null -> pick(0x22343F, 0xD6ECF8) to pick(0xB5DDF5, 0x0E4A6B)
            else -> pick(0x23423A, 0xD7EDE3) to pick(0xCFE9DD, 0x0C2E23)
        }
    }

    companion object {
        fun of(dark: Boolean, accent: Accent): VXColors {
            fun pick(d: Long, l: Long) = hex(if (dark) d else l)
            return VXColors(
                dark = dark,
                accent = AccentPalette.of(accent, dark),
                tertiary = pick(0xF2B84B, 0x8A5A00),
                tertiaryContainer = pick(0x3A3524, 0xFFE1A8),
                onTertiaryContainer = pick(0xF2DFA6, 0x3A2A00),
                background = pick(0x0E1214, 0xF4F7F6),
                onSurface = pick(0xE8EEF0, 0x12181B),
                onSurfaceVariant = pick(0x9AA8AE, 0x4E5B60),
                surfaceLowest = pick(0x0B0F11, 0xFFFFFF),
                surfaceLow = pick(0x12171A, 0xF0F4F3),
                surface = pick(0x161B1E, 0xEAF0EE),
                surfaceHigh = pick(0x1B2124, 0xE4EBE9),
                surfaceHighest = pick(0x222A2E, 0xDDE5E3),
                outline = pick(0x2C353A, 0xC3CDD0),
                outlineVariant = pick(0x222A2E, 0xDCE3E1),
                error = pick(0xFF9C9C, 0xB3261E),
                errorContainer = pick(0x5A2E2E, 0xF9DEDC),
                sidebar = pick(0x3A3E41, 0xE6E9EA),
                titleBar = pick(0x24282A, 0xEDEFF0),
            )
        }
    }
}

/** Corner radii, page margin and the widest a page's content gets. */
object VX {
    object Radius {
        val extraSmall = 6.dp
        val small = 10.dp
        val medium = 14.dp
        val large = 18.dp
        val extraLarge = 22.dp
    }

    /** Side margin of every page. */
    val pageMargin = 32.dp

    /** Pages centre their content at this width. */
    val contentMaxWidth = 720.dp

    /** The current colours. */
    val colors: VXColors
        @Composable @ReadOnlyComposable get() = LocalVXColors.current
}

val LocalVXColors = staticCompositionLocalOf { VXColors.of(dark = true, accent = Accent.voxelium) }

@Composable
fun VoxeliumTheme(colors: VXColors, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalVXColors provides colors, content = content)
}
