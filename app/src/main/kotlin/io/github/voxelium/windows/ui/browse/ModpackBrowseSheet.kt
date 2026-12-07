/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/Browse/ModpackBrowseView.swift): Modrinth modpacks
 * that run on Fabric, Quilt, Forge or NeoForge, plus "Import .mrpack". A pack installs as its
 * own version with its own game folder. The Mac stacks a detail sheet on the list sheet; here the
 * detail replaces the list inside the one sheet, with a Back button.
 */

package io.github.voxelium.windows.ui.browse

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.ArrowCircleDown
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.voxelium.core.content.ModpackException
import io.github.voxelium.core.content.ModpackIndex
import io.github.voxelium.core.content.ModpackInstaller
import io.github.voxelium.core.content.ModrinthApi
import io.github.voxelium.windows.model.LauncherModel
import io.github.voxelium.windows.model.LauncherModel.ModpackState
import io.github.voxelium.windows.platform.FilePicker
import io.github.voxelium.windows.ui.LocalApp
import io.github.voxelium.windows.ui.design.ChoiceMenu
import io.github.voxelium.windows.ui.design.ChoiceSetting
import io.github.voxelium.windows.ui.design.Fill
import io.github.voxelium.windows.ui.design.Format
import io.github.voxelium.windows.ui.design.Motion
import io.github.voxelium.windows.ui.design.OutlineButton
import io.github.voxelium.windows.ui.design.PagedAppear
import io.github.voxelium.windows.ui.design.PrimaryButton
import io.github.voxelium.windows.ui.design.RowCard
import io.github.voxelium.windows.ui.design.SearchHitSkeleton
import io.github.voxelium.windows.ui.design.SectionLabel
import io.github.voxelium.windows.ui.design.VX
import io.github.voxelium.windows.ui.design.VXSheet
import io.github.voxelium.windows.ui.design.VXType
import io.github.voxelium.windows.ui.design.VersionRowSkeleton
import io.github.voxelium.windows.ui.design.vxAppear
import io.github.voxelium.windows.ui.design.vxShake
import io.github.voxelium.windows.ui.settings.LabeledRow
import io.github.voxelium.windows.ui.settings.SettingsSection
import io.github.voxelium.windows.ui.version.BackButton
import io.github.voxelium.windows.ui.version.Footer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private sealed class PackView {
    data object List : PackView()
    data class Detail(val hit: ModrinthApi.SearchHit) : PackView()
    data class Import(val file: File) : PackView()
}

@Composable
fun ModpackBrowseSheet(onDismiss: () -> Unit) {
    val app = LocalApp.current
    val model = app.launcher
    val c = VX.colors
    val scope = rememberCoroutineScope()
    val api = remember { ModrinthApi() }
    val paging = remember { PagedAppear() }

    var view by remember { mutableStateOf<PackView>(PackView.List) }
    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(ModrinthApi.Sort.RELEVANCE) }
    var hits by remember { mutableStateOf<List<ModrinthApi.SearchHit>>(emptyList()) }
    var total by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    val working = model.modpackState is ModpackState.Working

    fun search(reset: Boolean) {
        job?.cancel()
        job = scope.launch {
            loading = true
            error = null
            try {
                val page = withContext(Dispatchers.IO) { api.searchModpacks(query.trim(), sort = sort, offset = if (reset) 0 else hits.size) }
                if (reset) paging.reset() else paging.append(hits.size)
                hits = if (reset) page.hits else hits + page.hits.filter { h -> hits.none { it.projectId == h.projectId } }
                total = page.totalHits
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                error = if (model.manifestProblem == LauncherModel.ManifestProblem.Offline || LauncherModel.looksOffline(e)) OFFLINE_TEXT
                else "Couldn't reach Modrinth. Please try again in a moment."
                model.log.error("modpack", "Modrinth modpack search failed: $e")
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(sort) { search(reset = true) }
    // For checking the UI in development: VXW_UI_MODPACK=<project id or slug> opens its page.
    LaunchedEffect(Unit) {
        System.getenv("VXW_UI_MODPACK")?.let { id ->
            runCatching { withContext(Dispatchers.IO) { api.project(id) } }.getOrNull()?.let { p ->
                view = PackView.Detail(ModrinthApi.SearchHit(projectId = p.id, slug = p.slug, title = p.title, description = "", iconUrl = p.iconUrl, projectType = p.projectType))
            }
        }
    }

    VXSheet(
        onDismiss = { if (!working) onDismiss() },
        width = 620.dp,
        closeTitle = if (model.modpackState is ModpackState.Finished) "Done" else "Close",
    ) {
        AnimatedContent(view, transitionSpec = { fadeIn(Motion.content()) togetherWith fadeOut(Motion.content()) }, label = "modpacks") { v ->
            when (v) {
                PackView.List -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Modpacks", style = VXType.largeTitle, color = c.onSurface)
                        Fill()
                        OutlineButton("Import .mrpack", height = 36.dp, leading = Icons.Outlined.Download) {
                            FilePicker.openFiles("Import a modpack", listOf("mrpack", "zip"), multiple = false).firstOrNull()?.let {
                                model.resetModpackState()
                                view = PackView.Import(it)
                            }
                        }
                    }
                    Column(Modifier.padding(top = 6.dp, bottom = 4.dp)) { SearchField(query, { query = it }, "Search modpacks") { search(reset = true) } }
                    ChoiceSetting("Sort", null, sort, ModrinthApi.Sort.entries, ::sortTitle) { sort = it }
                    Footer("Modpacks bring many mods at once. Big packs need more memory: set it in Settings → Game.")
                    error?.let { e ->
                        RowCard {
                            Text(e, style = VXType.bodyLarge, color = c.error, modifier = Modifier.weight(1f))
                            OutlineButton("Try again", height = 32.dp) { search(reset = true) }
                        }
                    }
                    SectionLabel(if (total > 0) "$total modpacks on Modrinth" else "Modrinth modpacks", Modifier.padding(start = 4.dp, top = 6.dp))
                    hits.forEachIndexed { i, hit ->
                        Column(Modifier.vxAppear(i, paging)) {
                            HitCard({ model.resetModpackState(); view = PackView.Detail(hit) }) {
                                HitRow(hit.title, hit.description, hit.author, hit.downloads, hit.iconUrl, installed = false)
                            }
                        }
                    }
                    if (hits.size < total) LoadMore(loading) { search(reset = false) }
                    else if (loading && hits.isEmpty()) repeat(6) { i -> Column(Modifier.padding(horizontal = 14.dp)) { SearchHitSkeleton(i) } }
                }
                is PackView.Detail -> ModpackDetail(v.hit, onBack = { if (!working) view = PackView.List })
                is PackView.Import -> ModpackImport(v.file, onBack = { if (!working) view = PackView.List })
            }
        }
    }
}

/** One Modrinth modpack: pick a version, install it. */
@Composable
private fun ModpackDetail(hit: ModrinthApi.SearchHit, onBack: () -> Unit) {
    val model = LocalApp.current.launcher
    val c = VX.colors
    var versions by remember { mutableStateOf<List<ModrinthApi.Version>>(emptyList()) }
    var chosen by remember { mutableStateOf<ModrinthApi.Version?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(hit.projectId) {
        try {
            versions = withContext(Dispatchers.IO) { ModrinthApi().modpackVersions(hit.projectId) }
            chosen = ModrinthApi.preferred(versions)
        } catch (e: Exception) {
            error = if (model.manifestProblem == LauncherModel.ManifestProblem.Offline || LauncherModel.looksOffline(e)) OFFLINE_TEXT
            else "Couldn't load this modpack's versions. Please try again in a moment."
            model.log.error("modpack", "Versions of ${hit.slug} failed: $e")
        } finally {
            loading = false
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BackButton("Modpacks", onBack)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FadingIcon(hit.iconUrl, 52.dp)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(hit.title, style = VXType.title, color = c.onSurface)
                hit.author?.let { Text("by $it", style = VXType.caption, color = c.onSurfaceVariant) }
            }
        }
        if (hit.description.isNotBlank()) Text(hit.description, style = VXType.bodyLarge, color = c.onSurface)
        SectionLabel("Version", Modifier.padding(top = 6.dp))
        val e = error
        when {
            loading && versions.isEmpty() -> repeat(2) { VersionRowSkeleton(it) }
            e != null -> Text(e, style = VXType.bodyLarge, color = c.error)
            versions.isEmpty() -> Text("No version of this modpack for a loader Voxelium runs.", style = VXType.bodyLarge, color = c.onSurfaceVariant)
            else -> chosen?.let { ch ->
                ChoiceMenu(ch, versions.take(40), { v -> "${v.versionNumber} · ${v.gameVersions.joinToString()}" }, { chosen = it }, "Version")
                SettingsSection(null) {
                    LabeledRow("Minecraft", ch.gameVersions.joinToString())
                    LabeledRow("Loader", ch.loaders.joinToString { l -> l.replaceFirstChar(Char::uppercase) })
                    ch.primaryFile?.let { LabeledRow("Download", Format.fileSize(it.size) + " + mods") }
                }
            }
        }
        ModpackInstallSection(hit.title, canInstall = chosen != null) { chosen?.let { model.installModpack(it) } }
    }
}

/** A .mrpack picked in File Explorer: show what it is, then install it. */
@Composable
private fun ModpackImport(file: File, onBack: () -> Unit) {
    val model = LocalApp.current.launcher
    val c = VX.colors
    val scope = rememberCoroutineScope()
    var index by remember { mutableStateOf<ModpackIndex?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(file) {
        val read = withContext(Dispatchers.IO) { runCatching { ModpackInstaller.read(file).let { (i, zip) -> zip.close(); i } } }
        read.onSuccess { index = it }.onFailure {
            problem = (it as? ModpackException)?.message ?: "This file could not be read as a modpack."
            model.log.error("modpack", "${file.name} could not be read: $it")
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BackButton("Modpacks", onBack)
        Text(file.nameWithoutExtension, style = VXType.title, color = c.onSurface)
        val i = index
        val p = problem
        if (i != null) {
            SettingsSection(null) {
                LabeledRow("Modpack", i.name)
                LabeledRow("Version", i.versionId)
                LabeledRow("Minecraft", i.minecraft ?: "?")
                LabeledRow("Loader", i.loader?.let { "${it.loader.displayName} ${it.version}" } ?: "None")
                LabeledRow("Mods", "${i.clientModCount}")
                if (i.clientModCount > ModpackIndex.LARGE_MOD_COUNT) {
                    IconLine(Icons.Outlined.WarningAmber, "This pack has ${i.clientModCount} mods. Packs this large need 8 GB of memory or more (Settings → Game).", c.tertiary)
                }
                i.summary?.takeIf { it.isNotBlank() }?.let { Text(it, style = VXType.bodyLarge, color = c.onSurface) }
            }
            ModpackInstallSection(i.name, canInstall = true) { scope.launch { model.installModpackFile(file) } }
        } else if (p != null) {
            IconLine(Icons.Outlined.WarningAmber, p, c.error)
        } else {
            Working("Reading the modpack…")
        }
    }
}

/** The install button, progress and result, shared by Modrinth and imported packs. */
@Composable
private fun ModpackInstallSection(title: String, canInstall: Boolean, install: () -> Unit) {
    val model = LocalApp.current.launcher
    val c = VX.colors
    val state = model.modpackState
    AnimatedContent(state::class, transitionSpec = { fadeIn(Motion.content()) togetherWith fadeOut(Motion.content()) }, label = "modpack-state") { _ ->
        Column(Modifier.padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (val s = model.modpackState) {
                is ModpackState.Working -> {
                    Text(s.stage, style = VXType.bodyLarge, color = c.onSurface)
                    if (s.total > 1) {
                        val p by animateFloatAsState(s.completed.toFloat() / s.total, Motion.progress())
                        ProgressBar(p)
                        Text("${s.completed} of ${s.total}", style = VXType.caption.copy(fontFeatureSettings = "tnum"), color = c.onSurfaceVariant)
                    } else {
                        Working("Working…")
                    }
                }
                is ModpackState.Finished -> {
                    IconLine(Icons.Filled.CheckCircle, "Installed as ${s.id}. Find it under Installed on the Play page.", c.primary)
                    if (s.mods > ModpackIndex.LARGE_MOD_COUNT) {
                        IconLine(Icons.Outlined.WarningAmber, "It has ${s.mods} mods. Packs this large need 8 GB of memory or more (Settings → Game).", c.tertiary)
                    }
                }
                is ModpackState.Failed -> {
                    IconLine(Icons.Outlined.WarningAmber, s.message, c.error, Modifier.vxShake(s.message))
                    PrimaryButton("Install $title", height = 46.dp, leading = Icons.Outlined.ArrowCircleDown, enabled = canInstall, onClick = install)
                }
                ModpackState.Idle -> PrimaryButton("Install $title", height = 46.dp, leading = Icons.Outlined.ArrowCircleDown, enabled = canInstall, onClick = install)
            }
        }
    }
}
