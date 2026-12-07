/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac: Settings/GameSettingsView.swift, the Renderer and Diagnostics pages of
 * SettingsView.swift, LogsView.swift and AboutView.swift.
 */

package io.github.voxelium.windows.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.voxelium.core.logging.LogEntry
import io.github.voxelium.core.logging.LogLevel
import io.github.voxelium.windows.model.AppInfo
import io.github.voxelium.windows.ui.design.SwitchSetting
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Sync
import io.github.voxelium.windows.model.UpdateModel
import io.github.voxelium.windows.model.LogFiles
import io.github.voxelium.windows.platform.Desktop
import io.github.voxelium.windows.platform.MachineInfo
import io.github.voxelium.windows.ui.LocalApp
import io.github.voxelium.windows.ui.design.ChipRow
import io.github.voxelium.windows.ui.design.OutlineButton
import io.github.voxelium.windows.ui.design.PickRow
import io.github.voxelium.windows.ui.design.SliderSetting
import io.github.voxelium.windows.ui.design.VX
import io.github.voxelium.windows.ui.design.VXType
import io.github.voxelium.windows.ui.design.VoxeliumMark
import io.github.voxelium.windows.ui.design.pageItem
import io.github.voxelium.windows.ui.design.vxPressable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// MARK: Game

/** Up to half of this PC's memory, in 512 MB steps. */
private fun memoryRange(): ClosedFloatingPointRange<Float> {
    val half = MachineInfo.memoryBytes / 2 / 1_048_576
    return 1024f..maxOf(2048f, (half / 512 * 512).toFloat())
}

@Composable
fun GameSettingsPage(onBack: () -> Unit) {
    val model = LocalApp.current.launcher
    val range = remember { memoryRange() }
    // Dragging changes the label at once; the setting is saved when the drag ends.
    var value by remember { mutableFloatStateOf(model.settings.maxMemoryMB.toFloat().coerceIn(range)) }
    SubPage("Game", onBack) {
        pageItem {
            SliderSetting(
                "Memory", "Up to half of this PC's memory. 4 GB suits vanilla; shader packs and big modpacks like 6–8 GB.",
                value, range, 512f, label = { memoryText(it.toInt()) },
                onValueChange = { value = it },
                onValueChangeFinished = { model.updateSettings { s -> s.copy(maxMemoryMB = value.toInt()) } },
            )
        }
        pageItem { Text("This applies the next time you start Minecraft.", style = VXType.caption, color = VX.colors.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)) }
    }
}

// MARK: Renderer

/** Windows has one renderer: the graphics driver's own OpenGL. The page says so, where the Mac lets you choose a GL layer. */
@Composable
fun RendererPage(onBack: () -> Unit) {
    SubPage("Renderer", onBack) {
        pageItem {
            PickRow(
                "Native OpenGL (your graphics driver)",
                "Minecraft draws with the OpenGL 4.6 of your NVIDIA, AMD or Intel driver, as in Mojang's launcher. Shader packs with compute shaders work.",
                selected = true,
            ) {}
        }
        pageItem {
            Text(
                "Windows needs no GL layer: Mojang's own LWJGL runs on your graphics driver. Keep the driver up to date for the best shader-pack support.",
                style = VXType.caption, color = VX.colors.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

// MARK: Diagnostics

@Composable
fun DiagnosticsPage(onBack: () -> Unit) {
    val model = LocalApp.current.launcher
    val c = VX.colors
    var graphics by remember { mutableStateOf<List<String>?>(null) }
    var loadingGraphics by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        graphics = withContext(Dispatchers.IO) { MachineInfo.graphics() }
        loadingGraphics = false
    }
    val runtimes = remember(model.revision) { model.runtimes }
    SubPage("Diagnostics", onBack, spacing = 10.dp) {
        pageItem {
            SettingsSection("PC") {
                LabeledRow("System", MachineInfo.system)
                LabeledRow("Processor", MachineInfo.processor)
                LabeledRow("Memory", MachineInfo.formatBytes(MachineInfo.memoryBytes))
                when {
                    loadingGraphics -> LabeledRow("Graphics", "Looking…")
                    graphics.isNullOrEmpty() -> LabeledRow("Graphics", "Shown on Windows")
                    else -> graphics!!.forEachIndexed { i, g -> LabeledRow(if (i == 0) "Graphics" else "", g) }
                }
            }
        }
        pageItem {
            SettingsSection("Downloaded Java runtimes") {
                if (runtimes.isEmpty()) Text("None yet. Play downloads the Java a version needs.", style = VXType.bodyLarge, color = c.onSurfaceVariant)
                runtimes.forEach { LabeledRow(it.name, "Java ${it.javaVersion}") }
            }
        }
        model.paths?.root?.let { root ->
            pageItem {
                SettingsSection("Data folder") {
                    SelectionContainer { Text(root.path, style = VXType.caption.copy(fontFamily = FontFamily.Monospace), color = c.onSurface) }
                    Text("Show in File Explorer", style = VXType.bodyLarge, color = c.primary, modifier = Modifier.vxPressable({ Desktop.reveal(root) }))
                }
            }
        }
    }
}

// MARK: Logs

private enum class LogFilter(val title: String, val minimum: LogLevel) { All("All", LogLevel.DEBUG), Warnings("Warnings", LogLevel.WARNING), Errors("Errors", LogLevel.ERROR) }

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault())

/** Voxelium's log, newest first, with a filter; the log files open in File Explorer (the Mac's Share). */
@Composable
fun LogsPage(onBack: () -> Unit) {
    val model = LocalApp.current.launcher
    val c = VX.colors
    var entries by remember { mutableStateOf(model.log.snapshot) }
    var filter by remember { mutableStateOf(LogFilter.All) }
    val shown = entries.filter { it.level.ordinal >= filter.minimum.ordinal }.asReversed()
    SubPage("Logs", onBack, spacing = 6.dp, trailing = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlineButton("Refresh", height = 36.dp, leading = Icons.Filled.Refresh) { entries = model.log.snapshot }
            val files = LogFiles.existing(model.paths)
            if (files.isNotEmpty()) OutlineButton("Show the log files", height = 36.dp, leading = Icons.Outlined.FolderOpen) { Desktop.reveal(files.first()) }
        }
    }) {
        pageItem(extraBelow = 4.dp) { ChipRow(LogFilter.entries, filter, { it.title }) { filter = it } }
        if (shown.isEmpty()) {
            pageItem {
                SettingsSection(null) {
                    Text(if (filter == LogFilter.All) "Nothing logged yet." else "No ${filter.title.lowercase()}.", style = VXType.bodyLarge, color = c.onSurfaceVariant)
                }
            }
        }
        items(shown.size) { i -> Column(Modifier.widthIn(max = VX.contentMaxWidth).fillMaxWidth()) { LogRow(shown[i]) } }
    }
}

@Composable
private fun LogRow(e: LogEntry) {
    val c = VX.colors
    val color: Color = when (e.level) {
        LogLevel.ERROR -> c.error
        LogLevel.WARNING -> c.tertiary
        LogLevel.INFO -> c.primary
        LogLevel.DEBUG -> c.onSurfaceVariant
    }
    SettingsSection(null) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(e.level.label, style = VXType.badge, color = color)
                Text(e.category, style = VXType.caption.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface)
                Spacer(Modifier.weight(1f))
                Text(timeFormat.format(e.date), style = VXType.caption, color = c.onSurfaceVariant)
            }
            SelectionContainer { Text(e.message, style = VXType.caption.copy(fontFamily = FontFamily.Monospace), color = c.onSurface) }
        }
    }
}

// MARK: About

@Composable
fun AboutPage(onBack: () -> Unit) {
    val c = VX.colors
    var notices by remember { mutableStateOf(false) }
    if (notices) {
        val text = remember {
            AboutPageResources.text("/THIRD_PARTY_NOTICES.txt") ?: "The notices file comes with release builds of Voxelium."
        }
        SubPage("Third-party licences", { notices = false }, back = "About") {
            pageItem {
                SettingsSection(null) {
                    SelectionContainer { Text(text, style = VXType.caption.copy(fontFamily = FontFamily.Monospace), color = c.onSurface) }
                }
            }
        }
        return
    }
    SubPage("About", onBack, spacing = 10.dp) {
        pageItem {
            SettingsSection(null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    VoxeliumMark(52.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Voxelium", style = VXType.title, color = c.onSurface)
                        Text("Version ${AppInfo.version} for Windows", style = VXType.caption, color = c.onSurfaceVariant)
                        Text("Build ${AppInfo.build}", style = VXType.caption, color = c.onSurfaceVariant)
                    }
                }
                Row(Modifier.vxPressable({ Desktop.browse(UpdateModel.REPOSITORY_URL) }), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Code, null, tint = c.primary, modifier = Modifier.size(16.dp))
                    Text("Voxelium on GitHub", style = VXType.bodyLarge, color = c.primary)
                }
            }
        }
        pageItem {
            val updates = LocalApp.current.updates
            SettingsSection("Updates", footer = "Voxelium asks GitHub once a day for the latest Windows release. Nothing about you is sent, and nothing is downloaded or installed by itself.") {
                val checking = updates.status == UpdateModel.Status.Checking
                Row(
                    Modifier.vxPressable({ if (!checking) updates.check() }),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Outlined.Sync, null, tint = if (checking) c.onSurfaceVariant else c.primary, modifier = Modifier.size(16.dp))
                    Text("Check for updates", style = VXType.bodyLarge, color = if (checking) c.onSurfaceVariant else c.primary)
                }
                when (val s = updates.status) {
                    UpdateModel.Status.Idle -> Unit
                    UpdateModel.Status.Checking -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(color = c.onSurfaceVariant, strokeWidth = 1.5.dp, modifier = Modifier.size(12.dp))
                        Text("Checking GitHub…", style = VXType.body, color = c.onSurface)
                    }
                    is UpdateModel.Status.UpToDate -> Text("Voxelium is up to date.", style = VXType.body, color = c.onSurface)
                    is UpdateModel.Status.Available -> Row(
                        Modifier.vxPressable({ Desktop.browse(s.release.htmlUrl) }),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Outlined.Download, null, tint = c.primary, modifier = Modifier.size(16.dp))
                        Text("Voxelium ${s.release.version} is available", style = VXType.bodyLarge, color = c.primary)
                    }
                    is UpdateModel.Status.Failed -> Text("Couldn't check: ${s.reason}", style = VXType.body, color = c.error)
                }
                SwitchSetting("Check for updates automatically", checked = updates.automatic, onCheckedChange = updates::changeAutomatic)
            }
        }
        pageItem {
            SettingsSection(null, footer = "Voxelium is free software: you can share and change it under the GNU General Public License v3.0. The source code is published with each release.") {
                LabeledRow("Licence", "GNU GPL v3.0")
            }
        }
        pageItem {
            SettingsSection("Credits") {
                Credit("ZalithLauncher2", "The Android launcher Voxelium is inspired by (GPL-3.0).")
                Credit("Voxelium for iOS and Mac", "This launcher's core and design come from them (GPL-3.0).")
                Credit("Eclipse Temurin", "The Java runtimes Voxelium downloads for Minecraft.")
                Credit("LWJGL", "Minecraft's own LWJGL and its Windows natives, used as Mojang ships them.")
                Credit("Compose Multiplatform, Kotlin, OkHttp, JNA", "What this app is built with (Apache-2.0).")
                Credit("Inter", "The interface font (SIL Open Font Licence).")
                Credit("Modrinth", "Mods, packs and modpacks are browsed through Modrinth's public API.")
            }
        }
        pageItem {
            SettingsSection(null, footer = "Not affiliated with or endorsed by Mojang Studios, Microsoft, Modrinth or the ZalithLauncher team. Minecraft is a trademark of Mojang Synergies AB; Voxelium does not include Minecraft, which is downloaded from Mojang for your own account.") {
                Text("Third-party licences", style = VXType.bodyLarge, color = c.primary, modifier = Modifier.vxPressable({ notices = true }))
            }
        }
    }
}

private object AboutPageResources {
    fun text(path: String): String? = AboutPageResources::class.java.getResource(path)?.readText()
}

@Composable
private fun Credit(name: String, detail: String) {
    val c = VX.colors
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(name, style = VXType.bodyStrong.copy(fontSize = VXType.bodyLarge.fontSize), color = c.onSurface)
        Text(detail, style = VXType.caption, color = c.onSurfaceVariant)
    }
}
