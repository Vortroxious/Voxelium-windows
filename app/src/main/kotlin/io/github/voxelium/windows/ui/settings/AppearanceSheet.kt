/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/Settings/AppearanceView.swift): the accent colour,
 * picked from 25 swatches with a live preview, and the Animations switch.
 */

package io.github.voxelium.windows.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.voxelium.windows.platform.WindowsSystem
import io.github.voxelium.windows.ui.LocalApp
import io.github.voxelium.windows.ui.design.Accent
import io.github.voxelium.windows.ui.design.InfoChip
import io.github.voxelium.windows.ui.design.LoaderBadge
import io.github.voxelium.windows.ui.design.SectionLabel
import io.github.voxelium.windows.ui.design.SwitchSetting
import io.github.voxelium.windows.ui.design.VX
import io.github.voxelium.windows.ui.design.VXSheet
import io.github.voxelium.windows.ui.design.VXType
import io.github.voxelium.windows.ui.design.hex
import io.github.voxelium.windows.ui.design.relativeLuminance
import io.github.voxelium.windows.ui.design.vxHover
import io.github.voxelium.windows.ui.design.vxPressable

@Composable
fun AppearanceSheet(onDismiss: () -> Unit) {
    val appearance = LocalApp.current.appearance
    val c = VX.colors
    val systemAnimations = remember { WindowsSystem.animationEffectsOn() }
    VXSheet(onDismiss, width = 620.dp, closeTitle = "Done") {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Appearance", style = VXType.title, color = c.onSurface)
            Preview(appearance.accent)
            SectionLabel("Accent colour · ${appearance.accent.name}")
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                // The Mac's adaptive grid: columns at least 64 wide, 10 apart.
                val columns = maxOf(1, ((maxWidth + 10.dp) / 74.dp).toInt())
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Accent.all.chunked(columns).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { a -> Box(Modifier.weight(1f)) { Swatch(a, a == appearance.accent) { appearance.choose(a) } } }
                            repeat(columns - row.size) { Box(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            Text("Used for buttons, highlights and the sidebar. Light and dark mode each get a shade that stays easy to read.", style = VXType.caption, color = c.onSurfaceVariant)
            SectionLabel("Motion", Modifier.padding(top = 6.dp))
            SwitchSetting(
                "Animations",
                if (!systemAnimations) "Animation effects are off in Windows Settings, so only fades are used."
                else "Pages, hover, loading and the Play page backdrop move. Off leaves only short fades.",
                appearance.animations,
            ) { appearance.changeAnimations(it) }
        }
    }
}

/** A small Play card in the chosen colour. */
@Composable
private fun Preview(accent: Accent) {
    val c = VX.colors
    val shape = RoundedCornerShape(VX.Radius.extraLarge)
    Column(
        Modifier.fillMaxWidth().background(c.highlight, shape).border(1.dp, c.highlightBorder, shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("LAST PLAYED", style = VXType.badge.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp), color = c.secondary)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Fabric 1.21.11", style = VXType.title, color = c.onSurface)
            LoaderBadge("Fabric")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { InfoChip("12 mods"); InfoChip("3 worlds") }
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.weight(1f).heightIn(min = 48.dp).background(c.primary, CircleShape),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Filled.PlayArrow, null, tint = c.onPrimary, modifier = Modifier.size(18.dp))
                Text(" Play", style = VXType.button, color = c.onPrimary)
            }
            Box(Modifier.size(48.dp).border(1.dp, c.highlightBorder, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.MoreHoriz, null, tint = c.onSecondaryContainer, modifier = Modifier.size(22.dp))
            }
        }
    }
}

/** One colour: a filled circle with its name, checked when chosen. */
@Composable
private fun Swatch(accent: Accent, selected: Boolean, onClick: () -> Unit) {
    val c = VX.colors
    val fill = hex(if (c.dark) accent.dark else accent.light)
    val interaction = remember { MutableInteractionSource() }
    Column(
        Modifier.fillMaxWidth().vxPressable(onClick, interaction = interaction),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(54.dp).then(if (selected) Modifier.border(3.dp, c.onSurface, CircleShape) else Modifier), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(44.dp).vxHover(CircleShape, lift = true, interaction = interaction).background(fill, CircleShape).border(1.dp, c.outline, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) Icon(Icons.Filled.Check, null, tint = if (fill.relativeLuminance > 0.4) Color.Black else Color.White, modifier = Modifier.size(20.dp))
            }
        }
        Text(
            accent.name, style = VXType.caption.copy(fontSize = 10.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal),
            color = if (selected) c.onSurface else c.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 2,
            modifier = Modifier.width(72.dp),
        )
    }
}
