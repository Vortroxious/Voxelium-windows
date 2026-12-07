/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/Install/InstallView.swift): Mojang's version list
 * (releases or snapshots, searchable). A version opens the install sheet, where its mod loader
 * is chosen. Modpacks open from the header.
 */

package io.github.voxelium.windows.ui.install

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.voxelium.core.manifest.VersionManifest
import io.github.voxelium.core.manifest.VersionType
import io.github.voxelium.windows.model.LauncherModel
import io.github.voxelium.windows.ui.LocalApp
import io.github.voxelium.windows.ui.browse.ModpackBrowseSheet
import io.github.voxelium.windows.ui.design.Banner
import io.github.voxelium.windows.ui.design.BannerKind
import io.github.voxelium.windows.ui.design.ChipRow
import io.github.voxelium.windows.ui.design.Motion
import io.github.voxelium.windows.ui.design.OutlineButton
import io.github.voxelium.windows.ui.design.PageColumn
import io.github.voxelium.windows.ui.design.PageHeader
import io.github.voxelium.windows.ui.design.RowCard
import io.github.voxelium.windows.ui.design.VX
import io.github.voxelium.windows.ui.design.VXTextField
import io.github.voxelium.windows.ui.design.VXType
import io.github.voxelium.windows.ui.design.VersionRowSkeleton
import io.github.voxelium.windows.ui.design.pageItem
import io.github.voxelium.windows.ui.design.vxAppear
import io.github.voxelium.windows.ui.design.vxPressable
import io.github.voxelium.windows.ui.design.vxShake
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal val longDate: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withZone(ZoneId.systemDefault())
internal val mediumDate: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault())

@Composable
fun InstallPage() {
    val model = LocalApp.current.launcher
    var query by rememberSaveable { mutableStateOf("") }
    var snapshots by rememberSaveable { mutableStateOf(false) }
    var target by remember { mutableStateOf<VersionManifest.Entry?>(null) }
    var showModpacks by remember { mutableStateOf(System.getenv("VXW_UI_MODPACKS") != null) }  // VXW_UI_MODPACKS: for checking the UI in development
    val list = model.manifest?.versions(setOf(if (snapshots) VersionType.SNAPSHOT else VersionType.RELEASE)) ?: emptyList()
    val q = query.trim()
    val versions = if (q.isEmpty()) list else list.filter { it.id.contains(q, ignoreCase = true) }
    val key = if (snapshots) "install-snapshots" else "install-releases"

    PageColumn(spacing = 6.dp) {
        pageItem(extraBelow = 6.dp) {
            PageHeader("Install") {
                OutlineButton("Modpacks", height = 40.dp, leading = Icons.Filled.Inventory2) { showModpacks = true }
            }
        }
        pageItem(extraBelow = 6.dp) {
            VXTextField(
                query, { query = it }, "Search versions", description = "Search versions",
                leading = { Icon(Icons.Filled.Search, null, tint = VX.colors.onSurfaceVariant, modifier = Modifier.size(16.dp)) },
                trailing = if (query.isEmpty()) null else ({
                    Icon(Icons.Filled.Cancel, "Clear search", tint = VX.colors.onSurfaceVariant, modifier = Modifier.size(16.dp).vxPressable({ query = "" }))
                }),
                surface = true,
            )
        }
        pageItem(extraBelow = 6.dp) {
            ChipRow(listOf(false, true), snapshots, { if (it) "Snapshots" else "Releases" }) { snapshots = it }
        }
        pageItem(extraBelow = 6.dp) { Problem(model) }
        if (model.manifest == null && model.manifestProblem == null) {
            items(9) { i -> Box(Modifier.widthIn(max = VX.contentMaxWidth).fillMaxWidth()) { VersionRowSkeleton(i) } }
        }
        itemsIndexed(versions, key = { _, e -> e.id }) { i, entry ->
            Box(Modifier.widthIn(max = VX.contentMaxWidth).fillMaxWidth().vxAppear(i, key)) {
                InstallRow(entry) { target = entry }
            }
        }
    }
    target?.let { InstallVersionSheet(it) { target = null } }
    if (showModpacks) ModpackBrowseSheet { showModpacks = false; model.refreshInstalled() }
}

@Composable
private fun Problem(model: LauncherModel) {
    val scope = rememberCoroutineScope()
    val retry: @Composable () -> Unit = {
        Text("Try again", style = VXType.label, color = VX.colors.onSurface, modifier = Modifier.vxPressable({ scope.launch { model.loadManifest() } }))
    }
    when (val p = model.manifestProblem) {
        LauncherModel.ManifestProblem.Offline ->
            Banner(BannerKind.Warning, "No internet connection", "Turn on the internet to see Minecraft's versions.", retry)
        LauncherModel.ManifestProblem.Unavailable ->
            Banner(BannerKind.Error, "Couldn't load the version list", "Minecraft's servers didn't answer. Try again in a moment; details are in Settings → Logs.", retry)
        is LauncherModel.ManifestProblem.Startup -> Banner(BannerKind.Error, "Voxelium could not start", p.detail)
        null -> {}
    }
}

/** One Minecraft version in the list, with its install progress. */
@Composable
private fun InstallRow(entry: VersionManifest.Entry, onClick: () -> Unit) {
    val model = LocalApp.current.launcher
    val c = VX.colors
    val here = model.installedVersions.filter { it.base == entry.id }
    val interaction = remember { MutableInteractionSource() }
    RowCard(Modifier.vxPressable(onClick, interaction = interaction), selected = here.isNotEmpty(), interaction = interaction) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(entry.id, style = VXType.headline, color = c.onSurface)
            if (here.isEmpty()) Text(longDate.format(entry.releaseTime), style = VXType.caption, color = c.onSurfaceVariant)
            else Text(
                "Installed · " + here.joinToString(", ") { if (it.isModpack) it.id else it.loader ?: "Vanilla" },
                style = VXType.caption, color = c.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            InstallRowStatus(entry.id)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = if (here.isEmpty()) c.onSurfaceVariant else c.secondary, modifier = Modifier.size(18.dp))
    }
}

/** A version's install progress: preparing, a bar with counts, then a verified or failed note. */
@Composable
fun InstallRowStatus(id: String) {
    val model = LocalApp.current.launcher
    val c = VX.colors
    val state = model.installState[id]
    AnimatedVisibility(state is LauncherModel.InstallState.Preparing, enter = fadeIn(Motion.content()), exit = fadeOut(Motion.content())) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CircularProgressIndicator(color = c.onSurfaceVariant, strokeWidth = 1.5.dp, modifier = Modifier.size(11.dp))
            Text("Preparing…", style = VXType.caption, color = c.onSurfaceVariant)
        }
    }
    if (state is LauncherModel.InstallState.Downloading) {
        val fraction = state.completed.toFloat() / state.total.coerceAtLeast(1)
        val p by animateFloatAsState(fraction, Motion.progress())
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Box(Modifier.fillMaxWidth().height(4.dp).background(c.surfaceHighest, CircleShape)) {
                Box(Modifier.fillMaxWidth(p).height(4.dp).background(c.primary, CircleShape))
            }
            Row {
                Text("${state.stage}: ${state.completed}/${state.total} · ${(fraction * 100).toInt()}%", style = VXType.caption.copy(fontFeatureSettings = "tnum"), color = c.onSurfaceVariant)
                if (state.failed > 0) Text(" · ${state.failed} failed", style = VXType.caption, color = c.error)
            }
        }
    }
    AnimatedVisibility(state is LauncherModel.InstallState.Finished, enter = scaleIn(Motion.content(), 0.9f) + fadeIn(Motion.content()), exit = fadeOut(Motion.content())) {
        val f = state as? LauncherModel.InstallState.Finished
        if (f != null) {
            Row(Modifier.vxShake(f.failed), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                val ok = f.failed == 0
                Icon(if (ok) Icons.Filled.CheckCircle else Icons.Filled.Warning, null, tint = if (ok) c.primary else c.error, modifier = Modifier.size(12.dp))
                Text(if (ok) "All ${f.ok} files verified" else "${f.failed} files failed — see Settings → Logs", style = VXType.caption, color = if (ok) c.primary else c.error)
            }
        }
    }
    if (state is LauncherModel.InstallState.Failed) {
        Text(state.message, style = VXType.caption, color = c.error, modifier = Modifier.vxShake(state.message).padding(top = 1.dp))
    }
}
