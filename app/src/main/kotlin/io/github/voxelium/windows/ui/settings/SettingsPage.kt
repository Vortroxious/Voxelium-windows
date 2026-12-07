/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/Settings): Settings, with Game, Appearance,
 * Renderer, Diagnostics, Logs and About each on its own page.
 */

package io.github.voxelium.windows.ui.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import io.github.voxelium.windows.model.AppInfo
import io.github.voxelium.windows.model.UpdateModel
import io.github.voxelium.windows.ui.LocalApp
import io.github.voxelium.windows.ui.design.Motion
import io.github.voxelium.windows.ui.design.PageColumn
import io.github.voxelium.windows.ui.design.PageHeader
import io.github.voxelium.windows.ui.design.RowCard
import io.github.voxelium.windows.ui.design.VX
import io.github.voxelium.windows.ui.design.VXType
import io.github.voxelium.windows.ui.design.motionEnabled
import io.github.voxelium.windows.ui.design.pageItem
import io.github.voxelium.windows.ui.design.vxPressable
import io.github.voxelium.windows.ui.version.BackButton

enum class SettingsPageId(val title: String) { Game("Game"), Renderer("Renderer"), Diagnostics("Diagnostics"), Logs("Logs"), About("About") }

fun memoryText(mb: Int) = if (mb % 1024 == 0) "${mb / 1024} GB" else "$mb MB"

@Composable
fun SettingsPage() {
    // The page to open on, for checking the UI: VXW_UI_SETTINGS=logs and so on.
    var sub by rememberSaveable {
        mutableStateOf(SettingsPageId.entries.firstOrNull { it.name.equals(System.getenv("VXW_UI_SETTINGS"), true) })
    }
    val motion = motionEnabled
    AnimatedContent(
        targetState = sub,
        transitionSpec = {
            val forward = targetState != null
            if (!motion) fadeIn(Motion.reduced()) togetherWith fadeOut(Motion.reduced())
            else (slideInHorizontally(Motion.page()) { if (forward) it / 3 else -it / 3 } + fadeIn(Motion.page())) togetherWith
                (slideOutHorizontally(Motion.page()) { if (forward) -it / 3 else it / 3 } + fadeOut(Motion.page()))
        },
        label = "settings",
    ) { page ->
        val back = { sub = null }
        when (page) {
            null -> SettingsList { sub = it }
            SettingsPageId.Game -> GameSettingsPage(back)
            SettingsPageId.Renderer -> RendererPage(back)
            SettingsPageId.Diagnostics -> DiagnosticsPage(back)
            SettingsPageId.Logs -> LogsPage(back)
            SettingsPageId.About -> AboutPage(back)
        }
    }
}

@Composable
private fun SettingsList(open: (SettingsPageId) -> Unit) {
    val app = LocalApp.current
    val appearance = app.appearance
    PageColumn(spacing = 8.dp) {
        pageItem(extraBelow = 4.dp) { PageHeader("Settings") }
        pageItem { SettingsLink("Game", "${memoryText(app.launcher.settings.maxMemoryMB)} memory", Icons.Outlined.Tune) { open(SettingsPageId.Game) } }
        pageItem {
            SettingsLink("Appearance", "Accent colour: ${appearance.accent.name} · animations ${if (appearance.animations) "on" else "off"}", Icons.Outlined.Palette) {
                appearance.showPicker = true
            }
        }
        pageItem { SettingsLink("Renderer", "Your graphics driver's OpenGL", Icons.Outlined.Memory) { open(SettingsPageId.Renderer) } }
        pageItem { SettingsLink("Diagnostics", "PC, Java runtimes and the data folder", Icons.Outlined.MonitorHeart) { open(SettingsPageId.Diagnostics) } }
        pageItem { SettingsLink("Logs", "What Voxelium and Minecraft wrote", Icons.AutoMirrored.Outlined.Article) { open(SettingsPageId.Logs) } }
        pageItem {
            val available = (app.updates.status as? UpdateModel.Status.Available)?.release?.version
            SettingsLink("About", if (available != null) "Voxelium $available is available" else "Voxelium ${AppInfo.version}, credits and licences", Icons.Outlined.Info) { open(SettingsPageId.About) }
        }
    }
}

@Composable
private fun SettingsLink(title: String, summary: String, icon: ImageVector, onClick: () -> Unit) {
    val c = VX.colors
    val interaction = remember { MutableInteractionSource() }
    RowCard(Modifier.vxPressable(onClick, interaction = interaction), interaction = interaction) {
        IconTile(icon)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = VXType.headline, color = c.onSurface)
            Text(summary, style = VXType.caption, color = c.onSurfaceVariant, maxLines = 2)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}

@Composable
fun IconTile(icon: ImageVector) {
    val c = VX.colors
    Box(Modifier.size(40.dp).background(c.secondaryContainer, RoundedCornerShape(VX.Radius.small)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = c.onSecondaryContainer, modifier = Modifier.size(20.dp))
    }
}

/** A page pushed from Settings: Back, the title, then its content (the Mac's navigation title). */
@Composable
fun SubPage(title: String, onBack: () -> Unit, back: String = "Settings", trailing: @Composable RowScope.() -> Unit = {}, spacing: androidx.compose.ui.unit.Dp = 8.dp, content: LazyListScope.() -> Unit) {
    PageColumn(spacing = spacing, top = 12.dp) {
        pageItem { BackButton(back, onBack) }
        pageItem(extraBelow = 4.dp) { PageHeader(title, trailing = trailing) }
        content()
    }
}

/** A titled group of rows on one card (the Mac's List sections). */
@Composable
fun SettingsSection(title: String?, footer: String? = null, content: @Composable () -> Unit) {
    val c = VX.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (title != null) Text(title, style = VXType.label, color = c.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, top = 6.dp))
        Column(
            Modifier.fillMaxWidth().background(c.surface, RoundedCornerShape(VX.Radius.medium)).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) { content() }
        if (footer != null) Text(footer, style = VXType.caption, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

/** The Mac's LabeledContent: label left, value right. */
@Composable
fun LabeledRow(label: String, value: String) {
    val c = VX.colors
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, style = VXType.bodyLarge, color = c.onSurface)
        Spacer(Modifier.weight(1f))
        Text(value, style = VXType.bodyLarge, color = c.onSurfaceVariant)
    }
}
