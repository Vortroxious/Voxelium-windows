/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/Install/InstallVersionSheet.swift): which mod
 * loader to install a Minecraft version with: Vanilla, Fabric, Quilt, Forge or NeoForge.
 */

package io.github.voxelium.windows.ui.install

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import io.github.voxelium.core.launch.LoaderVersion
import io.github.voxelium.core.launch.ModLoader
import io.github.voxelium.core.launch.ModLoaderMeta
import io.github.voxelium.core.manifest.VersionManifest
import io.github.voxelium.core.manifest.VersionType
import io.github.voxelium.windows.model.LauncherModel
import io.github.voxelium.windows.ui.LocalApp
import io.github.voxelium.windows.ui.design.Banner
import io.github.voxelium.windows.ui.design.BannerKind
import io.github.voxelium.windows.ui.design.ChoiceMenu
import io.github.voxelium.windows.ui.design.Motion
import io.github.voxelium.windows.ui.design.PrimaryButton
import io.github.voxelium.windows.ui.design.SectionLabel
import io.github.voxelium.windows.ui.design.SettingRow
import io.github.voxelium.windows.ui.design.VX
import io.github.voxelium.windows.ui.design.VXSheet
import io.github.voxelium.windows.ui.design.VXType
import io.github.voxelium.windows.ui.design.vxHover
import io.github.voxelium.windows.ui.design.vxPressable

@Composable
fun InstallVersionSheet(entry: VersionManifest.Entry, initialLoader: ModLoader = ModLoader.VANILLA, onDismiss: () -> Unit) {
    val model = LocalApp.current.launcher
    val c = VX.colors
    var loader by remember { mutableStateOf(if (initialLoader.isAvailable(entry.id)) initialLoader else ModLoader.VANILLA) }
    var builds by remember { mutableStateOf<List<LoaderVersion>>(emptyList()) }
    var build by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showAll by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    val needsBuild = loader != ModLoader.VANILLA
    val canInstall = loader.isAvailable(entry.id) && (!needsBuild || build.isNotEmpty())
    val vanillaInstalled = entry.id in model.installed

    LaunchedEffect(loader, attempt) {
        if (!needsBuild) return@LaunchedEffect
        loading = true; error = null; builds = emptyList(); build = ""
        try {
            val list = model.loaderBuilds(loader, entry.id)
            builds = list
            build = ModLoaderMeta.recommended(list)?.version ?: ""
        } catch (e: Exception) {
            error = e.message ?: e.toString()
        } finally {
            loading = false
        }
    }

    VXSheet(onDismiss, width = 520.dp, closeTitle = "Cancel") {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Minecraft ${entry.id}", style = VXType.title, color = c.onSurface)
                Text("${if (entry.type == VersionType.RELEASE) "Release" else "Snapshot"} · ${mediumDate.format(entry.releaseTime)}", style = VXType.caption, color = c.onSurfaceVariant)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Mod loader")
                ModLoader.entries.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { l -> Box(Modifier.weight(1f)) { LoaderTile(l, entry.id, l == loader) { loader = l } } }
                        if (pair.size == 1) Box(Modifier.weight(1f))
                    }
                }
            }
            if (needsBuild) {
                when {
                    loading -> Banner(BannerKind.Progress, "Loading ${loader.displayName} builds…")
                    error != null -> Banner(BannerKind.Error, "Couldn't load ${loader.displayName} builds", error) {
                        Text("Try again", style = VXType.label, color = c.onSurface, modifier = Modifier.vxPressable({ attempt++ }))
                    }
                    else -> SettingRow("${loader.displayName} build") {
                        val shown = if (showAll) builds else builds.take(12)
                        val recommended = ModLoaderMeta.recommended(builds)?.version
                        val options = shown.map { it.version } + if (builds.size > 12 && !showAll) listOf(SHOW_ALL) else emptyList()
                        ChoiceMenu(
                            build.ifEmpty { "Choose" }, options,
                            label = { v ->
                                if (v == SHOW_ALL) "Show all ${builds.size} builds"
                                else builds.firstOrNull { it.version == v }?.let { b -> b.version + (if (b.stable) "" else " (beta)") + (if (b.version == recommended) " · recommended" else "") } ?: v
                            },
                            onSelect = { v -> if (v == SHOW_ALL) showAll = true else build = v },
                            description = "Build",
                        )
                    }
                }
            }
            Text(note(loader, vanillaInstalled), style = VXType.caption, color = c.onSurfaceVariant)
            val title = if (loader == ModLoader.VANILLA) (if (vanillaInstalled) "Verify / repair ${entry.id}" else "Install ${entry.id}") else "Install ${loader.displayName} ${entry.id}"
            PrimaryButton(title, enabled = canInstall) {
                val (l, b) = loader to build
                onDismiss()
                if (l == ModLoader.VANILLA) model.install(entry) else model.installLoader(l, b, entry.id)
            }
        }
    }
}

private const val SHOW_ALL = "\u0000show-all"

private fun note(loader: ModLoader, vanillaInstalled: Boolean): String =
    if (loader == ModLoader.VANILLA) {
        if (vanillaInstalled) "Installed. Installing again checks every file and downloads what is missing or damaged."
        else "Plain Minecraft, sharing one game folder with the other vanilla versions."
    } else "Modded versions get their own game folder (mods, config, saves), so they don't mix with vanilla." +
        if (loader.usesForgeInstaller) " The first launch also finishes setting up ${loader.displayName}, which takes a minute or two." else ""

private fun blurb(l: ModLoader) = when (l) {
    ModLoader.VANILLA -> "No mods"
    ModLoader.FABRIC -> "Most mods"
    ModLoader.QUILT -> "Runs Fabric mods"
    ModLoader.FORGE -> "Classic"
    ModLoader.NEOFORGE -> "Create, tech"
}

@Composable
private fun LoaderTile(l: ModLoader, minecraft: String, selected: Boolean, onClick: () -> Unit) {
    val c = VX.colors
    val available = l.isAvailable(minecraft)
    val shape = RoundedCornerShape(VX.Radius.medium)
    val bg by animateColorAsState(if (selected) c.primaryContainer else c.surfaceHigh, Motion.hover())
    val interaction = remember { MutableInteractionSource() }
    Column(
        Modifier.fillMaxWidth().heightIn(min = 62.dp).alpha(if (available) 1f else 0.55f)
            .vxHover(shape, interaction = interaction)
            .background(bg, shape)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.primary else c.outline, shape)
            .vxPressable(onClick, enabled = available, interaction = interaction)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(l.displayName, style = VXType.headline, color = if (available) c.onSurface else c.onSurfaceVariant)
        Text(if (available) blurb(l) else "From ${l.oldestMinecraft ?: "?"}", style = VXType.caption,
            color = if (selected) c.onPrimaryContainer else c.onSurfaceVariant, maxLines = 1)
    }
}

