/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/Play/PlayView.swift). For now only the empty
 * state; the Last played card, versions and backdrop follow.
 */

package io.github.voxelium.windows.ui.play

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import io.github.voxelium.windows.ui.design.PageHeader
import io.github.voxelium.windows.ui.design.PrimaryButton
import io.github.voxelium.windows.ui.design.VX
import io.github.voxelium.windows.ui.design.VXType
import io.github.voxelium.windows.ui.design.vxHover

@Composable
fun PlayPage(onInstall: () -> Unit) {
    val c = VX.colors
    Box(Modifier.fillMaxSize()) {
        // The backdrop with no screenshot yet: accent → secondary container → background.
        Box(
            Modifier.fillMaxWidth().height(440.dp).background(
                Brush.verticalGradient(
                    0f to c.primary.copy(alpha = 0.28f),
                    0.55f to c.secondaryContainer.copy(alpha = 0.35f),
                    1f to c.background,
                ),
            ),
        )
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = VX.pageMargin, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = VX.contentMaxWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                PageHeader("Play") { AccountPill(title = "Sign in", subtitle = "Needed to play") }
                EmptyState(onInstall)
                Text(
                    "Not affiliated with Mojang or Microsoft. Minecraft's files are downloaded from Mojang to your device.",
                    style = VXType.caption, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 18.dp),
                )
            }
        }
    }
}

@Composable
private fun AccountPill(title: String, subtitle: String) {
    val c = VX.colors
    Row(
        Modifier.vxHover(CircleShape).background(c.surface.copy(alpha = 0.85f), CircleShape).border(1.dp, c.outline, CircleShape)
            .padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(30.dp).background(c.secondaryContainer, RoundedCornerShape(VX.Radius.small)), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Person, null, tint = c.onSecondaryContainer, modifier = Modifier.size(16.dp))
        }
        Column {
            Text(title, style = VXType.headline, color = c.onSurface)
            Text(subtitle, style = VXType.caption, color = c.onSurfaceVariant)
        }
    }
}

@Composable
private fun EmptyState(onInstall: () -> Unit) {
    val c = VX.colors
    Column(
        Modifier.fillMaxWidth().background(c.surface.copy(alpha = 0.9f), RoundedCornerShape(VX.Radius.extraLarge)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Outlined.ViewInAr, null, tint = c.primary, modifier = Modifier.size(34.dp))
        Text("Nothing installed yet", style = VXType.title, color = c.onSurface)
        Text("Pick a Minecraft version and a mod loader to get started.", style = VXType.body, color = c.onSurfaceVariant)
        PrimaryButton("Install Minecraft", modifier = Modifier.padding(top = 4.dp), onClick = onInstall)
    }
}
