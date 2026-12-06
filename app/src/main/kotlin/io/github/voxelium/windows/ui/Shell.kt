/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/VoxeliumApp.swift): the sidebar with its four
 * places, the sliding selection and the bouncing icon, and the page area.
 */

package io.github.voxelium.windows.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.ArrowCircleDown
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.voxelium.windows.ui.design.Motion
import io.github.voxelium.windows.ui.design.VX
import io.github.voxelium.windows.ui.design.VXType
import io.github.voxelium.windows.ui.design.VoxeliumMark
import io.github.voxelium.windows.ui.design.motion
import io.github.voxelium.windows.ui.design.motionEnabled
import io.github.voxelium.windows.ui.design.vxPressable
import io.github.voxelium.windows.ui.play.PlayPage

/** The four places of the sidebar, in the iOS tab bar's order (Controls is iOS-only). */
enum class AppTab(val title: String, val icon: ImageVector) {
    Play("Play", Icons.Filled.PlayArrow),
    Install("Install", Icons.Outlined.ArrowCircleDown),
    Accounts("Accounts", Icons.Outlined.AccountCircle),
    Settings("Settings", Icons.Outlined.Settings),
}

private val ItemHeight = 36.dp
private val ItemSpacing = 4.dp

/** The sidebar and the selected page. */
@Composable
fun Shell(tab: AppTab, onSelect: (AppTab) -> Unit) {
    val c = VX.colors
    Row(Modifier.fillMaxSize().background(c.background)) {
        Sidebar(tab, onSelect)
        Box(Modifier.weight(1f).fillMaxHeight()) {
            AnimatedContent(
                targetState = tab,
                transitionSpec = { fadeIn(Motion.page()) togetherWith fadeOut(Motion.page()) },
                label = "page",
            ) { t ->
                when (t) {
                    AppTab.Play -> PlayPage(onInstall = { onSelect(AppTab.Install) })
                    else -> Placeholder(t)
                }
            }
        }
    }
}

/** The iOS tab bar as a sidebar: one selection shape slides from entry to entry. */
@Composable
private fun Sidebar(tab: AppTab, onSelect: (AppTab) -> Unit) {
    val c = VX.colors
    val index = AppTab.entries.indexOf(tab)
    val selectionY by animateDpAsState((ItemHeight + ItemSpacing) * index, motion(Motion.layout<Dp>()), label = "selection")
    Column(
        Modifier.width(215.dp).fillMaxHeight().background(c.sidebar).padding(10.dp),
    ) {
        Box(Modifier.fillMaxWidth()) {
            Box(
                Modifier.offset(y = selectionY).fillMaxWidth().height(ItemHeight)
                    .background(c.primaryContainer, RoundedCornerShape(VX.Radius.small)),
            )
            Column(verticalArrangement = Arrangement.spacedBy(ItemSpacing)) {
                AppTab.entries.forEach { t -> SidebarItem(t, selected = t == tab) { onSelect(t) } }
            }
        }
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            VoxeliumMark(26.dp)
            Text("Voxelium", style = VXType.headline, color = c.onSurface)
        }
    }
}

/** One sidebar entry: icon and title. The icon bounces each time the entry is chosen. */
@Composable
private fun SidebarItem(tab: AppTab, selected: Boolean, onClick: () -> Unit) {
    val c = VX.colors
    val interaction = remember { MutableInteractionSource() }
    val hovering by interaction.collectIsHoveredAsState()
    val hoverBg by animateColorAsState(
        if (hovering && !selected) c.surfaceHigh else c.surfaceHigh.copy(alpha = 0f), Motion.hover(), label = "hover",
    )
    val bounce = remember { Animatable(1f) }
    var chosen by remember { mutableIntStateOf(0) }
    val motion = motionEnabled
    LaunchedEffect(selected) { if (selected) chosen++ }
    LaunchedEffect(chosen) {
        if (chosen > 1 && motion) {
            bounce.snapTo(1f)
            bounce.animateTo(1.25f, spring(dampingRatio = 0.6f, stiffness = 1400f))
            bounce.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 900f))
        }
    }
    Row(
        Modifier.fillMaxWidth().height(ItemHeight)
            .hoverable(interaction)
            .background(hoverBg, RoundedCornerShape(VX.Radius.small))
            .vxPressable(onClick, interaction = interaction)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            tab.icon, contentDescription = null,
            tint = if (selected) c.primary else c.onSurfaceVariant,
            modifier = Modifier.size(20.dp).graphicsLayer { scaleX = bounce.value; scaleY = bounce.value },
        )
        Text(tab.title, style = VXType.headline, color = if (selected) c.onPrimaryContainer else c.onSurface)
    }
}

/** Pages that come in the next steps. */
@Composable
private fun Placeholder(tab: AppTab) {
    val c = VX.colors
    Column(Modifier.fillMaxSize().padding(VX.pageMargin), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(tab.title, style = VXType.largeTitle, color = c.onSurface)
        Text("This page is being built.", style = VXType.body, color = c.onSurfaceVariant)
    }
}
