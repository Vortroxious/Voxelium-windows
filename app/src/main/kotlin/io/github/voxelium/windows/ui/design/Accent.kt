/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/Design/Accent.swift): the same 25 accents and the
 * same mixing, so a colour looks the same on every Voxelium.
 */

package io.github.voxelium.windows.ui.design

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import kotlin.math.pow

/** One accent colour the player can choose in Settings → Appearance, with a dark and a light shade. */
@Immutable
data class Accent(val id: String, val name: String, val dark: Long, val light: Long) {
    companion object {
        val voxelium = Accent("voxelium", "Voxelium green", 0x3DDC97, 0x0F7B5A)

        /** 25 colours, in rainbow order, then the neutrals. */
        val all: List<Accent> = listOf(
            voxelium,
            Accent("red", "Red", 0xFF6B6B, 0xC62828),
            Accent("crimson", "Crimson", 0xFF5C7A, 0xA4123F),
            Accent("coral", "Coral", 0xFF8A65, 0xC2410C),
            Accent("orange", "Orange", 0xFF9F43, 0xC2570A),
            Accent("amber", "Amber", 0xFFC145, 0x9A6200),
            Accent("gold", "Gold", 0xE6C35C, 0x8D6E00),
            Accent("yellow", "Yellow", 0xFFE14D, 0x7F6A00),
            Accent("lime", "Lime", 0xA6E35A, 0x4F7A00),
            Accent("green", "Green", 0x5BD66B, 0x2E7D32),
            Accent("mint", "Mint", 0x6FE3C1, 0x00796B),
            Accent("teal", "Teal", 0x2EC4C4, 0x00737A),
            Accent("cyan", "Cyan", 0x4DD8F0, 0x00788A),
            Accent("sky", "Sky blue", 0x6CC4FF, 0x0369A1),
            Accent("blue", "Blue", 0x5B9DFF, 0x1E5BD8),
            Accent("navy", "Navy", 0x7C9CFF, 0x1A2A80),
            Accent("indigo", "Indigo", 0x8C8CFF, 0x3F3DB5),
            Accent("purple", "Purple", 0xB48CFF, 0x6A1B9A),
            Accent("violet", "Violet", 0xD08CFF, 0x8E24AA),
            Accent("magenta", "Magenta", 0xFF6FD8, 0xAD1457),
            Accent("pink", "Pink", 0xFF8FB8, 0xC2185B),
            Accent("brown", "Brown", 0xC89B7B, 0x6D4C41),
            Accent("gray", "Gray", 0xB0BAC0, 0x546E7A),
            // White would vanish on light backgrounds and black on dark ones, so each keeps its
            // look where it can and turns to charcoal or graphite where it can't.
            Accent("white", "White", 0xFFFFFF, 0x2B3135),
            Accent("black", "Black", 0x59636A, 0x111416),
        )

        fun named(id: String?): Accent = all.firstOrNull { it.id == id } ?: voxelium
    }
}

/** The accent's colours for every part of the interface, in one appearance. */
@Immutable
data class AccentPalette(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondary: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    val highlight: Color,
    val onHighlight: Color,
    val highlightBorder: Color,
) {
    companion object {
        fun of(accent: Accent, dark: Boolean): AccentPalette {
            fun pick(d: Long, l: Long) = hex(if (dark) d else l)
            if (accent == Accent.voxelium) {
                // The original values, shared with Voxelium for iOS, Mac and Android.
                return AccentPalette(
                    primary = pick(0x3DDC97, 0x0F7B5A),
                    onPrimary = pick(0x04241A, 0xFFFFFF),
                    primaryContainer = pick(0x1F3A31, 0xC9F0DE),
                    onPrimaryContainer = pick(0xCFE9DD, 0x00382A),
                    secondary = pick(0x7CEBBB, 0x2F6B55),
                    secondaryContainer = pick(0x23423A, 0xD7EDE3),
                    onSecondaryContainer = pick(0xCFE9DD, 0x0C2E23),
                    highlight = pick(0x1A2F28, 0xDDF3E9),
                    onHighlight = pick(0xB6C6BF, 0x2F4A40),
                    highlightBorder = pick(0x2A4A3E, 0xB4DDC9),
                )
            }
            val d = hex(accent.dark)
            val l = hex(accent.light)
            val black = Color.Black
            val white = Color.White
            val darkSurface = hex(0x161B1E)
            val darkBackground = hex(0x0E1214)
            val darkText = hex(0xE8EEF0)
            val lightText = hex(0x12181B)
            fun c(darkValue: Color, lightValue: Color) = if (dark) darkValue else lightValue
            return AccentPalette(
                primary = c(d, l),
                onPrimary = c(
                    if (d.relativeLuminance > 0.4) d.mixed(black, 0.84f) else white,
                    if (l.relativeLuminance > 0.5) l.mixed(black, 0.84f) else white,
                ),
                primaryContainer = c(darkSurface.mixed(d, 0.18f), white.mixed(l, 0.22f)),
                onPrimaryContainer = c(darkText.mixed(d, 0.25f), l.mixed(black, 0.55f)),
                secondary = c(d.mixed(white, 0.35f), l.mixed(lightText, 0.3f)),
                secondaryContainer = c(darkSurface.mixed(d, 0.22f), white.mixed(l, 0.16f)),
                onSecondaryContainer = c(darkText.mixed(d, 0.25f), l.mixed(black, 0.65f)),
                highlight = c(darkBackground.mixed(d, 0.13f), white.mixed(l, 0.14f)),
                onHighlight = c(hex(0xB0B8BC).mixed(d, 0.2f), l.mixed(lightText, 0.6f)),
                highlightBorder = c(darkSurface.mixed(d, 0.28f), white.mixed(l, 0.30f)),
            )
        }
    }
}

/** This colour moved `amount` (0–1) of the way to `other`, in sRGB, opaque. */
fun Color.mixed(other: Color, amount: Float): Color = Color(
    red = red + (other.red - red) * amount,
    green = green + (other.green - green) * amount,
    blue = blue + (other.blue - blue) * amount,
    alpha = 1f,
)

/** Relative luminance (0 black – 1 white), the same formula as the Mac app. */
val Color.relativeLuminance: Double
    get() {
        fun lin(c: Float): Double = if (c <= 0.03928f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        return 0.2126 * lin(red) + 0.7152 * lin(green) + 0.0722 * lin(blue)
    }
