/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/Browse/ModrinthBrowseView.swift): browse Modrinth for
 * one kind of content, filtered to an installed version's Minecraft version and loader, and
 * install with required dependencies.
 */

package io.github.voxelium.windows.ui.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.ArrowCircleDown
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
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
import io.github.voxelium.core.content.ContentKind
import io.github.voxelium.core.content.ContentManager
import io.github.voxelium.core.content.ModrinthApi
import io.github.voxelium.core.content.ModrinthInstallPlan
import io.github.voxelium.core.content.ModrinthInstaller
import io.github.voxelium.windows.model.InstalledVersion
import io.github.voxelium.windows.model.LauncherModel
import io.github.voxelium.windows.ui.LocalApp
import io.github.voxelium.windows.ui.design.ChoiceMenu
import io.github.voxelium.windows.ui.design.ChoiceSetting
import io.github.voxelium.windows.ui.design.Format
import io.github.voxelium.windows.ui.design.OutlineButton
import io.github.voxelium.windows.ui.design.PageColumn
import io.github.voxelium.windows.ui.design.PageHeader
import io.github.voxelium.windows.ui.design.PagedAppear
import io.github.voxelium.windows.ui.design.PrimaryButton
import io.github.voxelium.windows.ui.design.RowCard
import io.github.voxelium.windows.ui.design.SearchHitSkeleton
import io.github.voxelium.windows.ui.design.SectionLabel
import io.github.voxelium.windows.ui.design.VX
import io.github.voxelium.windows.ui.design.VXSheet
import io.github.voxelium.windows.ui.design.VXType
import io.github.voxelium.windows.ui.design.pageItem
import io.github.voxelium.windows.ui.design.vxAppear
import io.github.voxelium.windows.ui.settings.LabeledRow
import io.github.voxelium.windows.ui.settings.SettingsSection
import io.github.voxelium.windows.ui.version.BackButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val IRIS_ID = "YL57xq9U"
/** Iris for Forge (up to 1.20.1); Iris itself has Fabric, Quilt and NeoForge builds. */
private const val OCULUS_ID = "GchcoXML"

fun sortTitle(s: ModrinthApi.Sort) = s.id.replaceFirstChar { it.uppercase() }

@Composable
fun ModrinthBrowsePage(version: InstalledVersion, kind: ContentKind, onBack: () -> Unit) {
    val app = LocalApp.current
    val model = app.launcher
    val c = VX.colors
    val scope = rememberCoroutineScope()
    val gameLoader = version.loader?.lowercase()
    val manager = remember(version.id) { model.gameDirectory(version.id)?.let { ContentManager(it) } }
    val api = remember { ModrinthApi() }
    val paging = remember { PagedAppear() }
    val shaderLoader = if (gameLoader == "forge") Triple(OCULUS_ID, "oculus", "Oculus") else Triple(IRIS_ID, "iris", "Iris Shaders")
    val shaderLoaderButton = when (gameLoader) {
        "forge" -> "Get Oculus (with Embeddium)"
        "neoforge" -> "Get Iris"
        else -> "Get Iris (with Sodium)"
    }

    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(ModrinthApi.Sort.RELEVANCE) }
    var hits by remember { mutableStateOf<List<ModrinthApi.SearchHit>>(emptyList()) }
    var total by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var installed by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selected by remember { mutableStateOf<ModrinthApi.SearchHit?>(null) }
    var shaderLoaderInstalled by remember { mutableStateOf(true) }
    var job by remember { mutableStateOf<Job?>(null) }

    fun search(reset: Boolean) {
        job?.cancel()
        job = scope.launch {
            loading = true
            error = null
            try {
                val page = withContext(Dispatchers.IO) {
                    api.search(query.trim(), kind, version.base, gameLoader, sort, if (reset) 0 else hits.size)
                }
                if (reset) paging.reset() else paging.append(hits.size)
                hits = if (reset) page.hits else hits + page.hits.filter { h -> hits.none { it.projectId == h.projectId } }
                total = page.totalHits
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                error = if (model.manifestProblem == LauncherModel.ManifestProblem.Offline || LauncherModel.looksOffline(e)) OFFLINE_TEXT
                else "Couldn't reach Modrinth. Please try again in a moment."
                model.log.error("content", "Modrinth search failed: $e")
            } finally {
                loading = false
            }
        }
    }

    suspend fun refreshInstalled() {
        val m = manager ?: return
        val installer = ModrinthInstaller(api)
        withContext(Dispatchers.IO) {
            val ids = runCatching { installer.installedProjects(m, kind).keys }.getOrDefault(emptySet()).toMutableSet()
            if (kind == ContentKind.SHADER_PACKS) {
                val mods = runCatching { installer.installedProjects(m, ContentKind.MODS).keys }.getOrDefault(emptySet())
                shaderLoaderInstalled = shaderLoader.first in mods
                ids += mods
            }
            installed = ids
        }
    }

    LaunchedEffect(Unit) { refreshInstalled() }
    LaunchedEffect(sort) { search(reset = true) }

    PageColumn(spacing = 6.dp, top = 12.dp) {
        pageItem { BackButton(version.title, onBack) }
        pageItem(extraBelow = 4.dp) { PageHeader(kind.title) }
        pageItem(extraBelow = 4.dp) { SearchField(query, { query = it }, "Search Modrinth") { search(reset = true) } }
        if (kind == ContentKind.SHADER_PACKS && version.isModded && !shaderLoaderInstalled) {
            pageItem(key = "shader-loader") {
                RowCard {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconLine(Icons.Outlined.Info, "Shader packs need the ${shaderLoader.third} mod.", c.onSurface)
                        // Modrinth lists Embeddium as Oculus's required dependency and Sodium as Iris's
                        // on Fabric/Quilt; Iris for NeoForge lists none (2026-10-21).
                        OutlineButton(shaderLoaderButton, height = 34.dp) {
                            selected = ModrinthApi.SearchHit(
                                projectId = shaderLoader.first, slug = shaderLoader.second, title = shaderLoader.third,
                                description = "Shader pack loader", projectType = "mod",
                            )
                        }
                    }
                }
            }
        }
        pageItem(key = "sort") { ChoiceSetting("Sort", null, sort, ModrinthApi.Sort.entries, ::sortTitle) { sort = it } }
        error?.let { e ->
            pageItem(key = "error") {
                RowCard {
                    Text(e, style = VXType.bodyLarge, color = c.error, modifier = Modifier.weight(1f))
                    OutlineButton("Try again", height = 32.dp) { search(reset = true) }
                }
            }
        }
        pageItem(key = "header") {
            SectionLabel(
                if (total > 0) "$total on Modrinth for ${version.base}${gameLoader?.let { " · ${it.replaceFirstChar(Char::uppercase)}" } ?: ""}" else "Modrinth",
                Modifier.padding(start = 4.dp, top = 6.dp),
            )
        }
        itemsIndexed(hits, key = { _, h -> h.projectId }) { i, hit ->
            Box(Modifier.widthIn(max = VX.contentMaxWidth).fillMaxWidth().vxAppear(i, paging)) {
                HitCard({ selected = hit }) {
                    HitRow(hit.title, hit.description, hit.author, hit.downloads, hit.iconUrl, hit.projectId in installed)
                }
            }
        }
        if (hits.size < total) {
            pageItem(key = "more") { LoadMore(loading) { search(reset = false) } }
        } else if (loading && hits.isEmpty()) {
            items(8) { i -> Box(Modifier.widthIn(max = VX.contentMaxWidth).fillMaxWidth().padding(horizontal = 14.dp)) { SearchHitSkeleton(i) } }
        }
    }

    selected?.let { hit ->
        ModrinthProjectSheet(
            version, if (hit.projectId == shaderLoader.first) ContentKind.MODS else kind, hit, installed,
            onInstalled = { scope.launch { refreshInstalled() }; model.changed() },
            onDismiss = { selected = null },
        )
    }
}

/** One project: pick a compatible version, see what it brings in, install. */
@Composable
fun ModrinthProjectSheet(
    version: InstalledVersion,
    kind: ContentKind,
    hit: ModrinthApi.SearchHit,
    installed: Set<String>,
    onInstalled: () -> Unit,
    onDismiss: () -> Unit,
) {
    val app = LocalApp.current
    val model = app.launcher
    val c = VX.colors
    val scope = rememberCoroutineScope()
    val installer = remember { ModrinthInstaller() }
    val gameLoader = version.loader?.lowercase()

    var versions by remember { mutableStateOf<List<ModrinthApi.Version>>(emptyList()) }
    var chosen by remember { mutableStateOf<ModrinthApi.Version?>(null) }
    var plan by remember { mutableStateOf<ModrinthInstallPlan?>(null) }
    var loading by remember { mutableStateOf(true) }
    var installing by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var result by remember { mutableStateOf<Pair<String, Boolean>?>(null) }

    LaunchedEffect(Unit) {
        val loaders = ModrinthApi.loaders(kind, gameLoader)
        versions = withContext(Dispatchers.IO) { runCatching { installer.api.versions(hit.projectId, loaders, version.base) }.getOrDefault(emptyList()) }
        chosen = ModrinthApi.preferred(versions)
        loading = false
    }
    LaunchedEffect(chosen?.id) {
        plan = null
        val v = chosen ?: return@LaunchedEffect
        plan = withContext(Dispatchers.IO) {
            runCatching { installer.plan(v, hit.title, kind, version.base, gameLoader, installed - hit.projectId) }.getOrNull()
        }
    }

    fun install() {
        val p = plan ?: return
        val dir = model.gameDirectory(version.id) ?: return
        installing = true
        result = null
        scope.launch {
            val manager = ContentManager(dir)
            try {
                val report = withContext(Dispatchers.IO) {
                    // Replace an older copy of the same project (found by hash).
                    val current = runCatching { installer.installedProjects(manager, kind) }.getOrDefault(emptyMap())
                    installer.install(p, kind, manager, current) { progress = it.completed to it.total }
                }
                if (report.succeeded) {
                    result = "Installed ${p.items.joinToString { it.title }}." to true
                    model.log.info("content", "Modrinth: installed ${p.items.joinToString { "${it.title} ${it.version.versionNumber}" }} into ${version.id}")
                    onInstalled()
                } else {
                    val n = report.failures.size
                    result = "$n download${if (n == 1) "" else "s"} failed. Nothing was replaced." to false
                    report.failures.forEach { (item, err) -> model.log.error("content", "Modrinth download ${item.destination.name}: $err") }
                }
            } catch (e: Exception) {
                result = (e.message ?: e.toString()) to false
            } finally {
                installing = false
            }
        }
    }

    VXSheet(onDismiss = { if (!installing) onDismiss() }, closeTitle = if (result?.second == true) "Done" else "Cancel") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FadingIcon(hit.iconUrl, 52.dp)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(hit.title, style = VXType.title, color = c.onSurface)
                    hit.author?.let { Text("by $it", style = VXType.caption, color = c.onSurfaceVariant) }
                }
            }
            Text(hit.description, style = VXType.bodyLarge, color = c.onSurface)
            if (hit.projectId in installed) {
                IconLine(Icons.Outlined.CheckCircle, "Installed. Installing again replaces it with the version below.", c.primary)
            }
            SectionLabel("Version for ${version.base}", Modifier.padding(top = 6.dp))
            when {
                loading && versions.isEmpty() -> Working("Loading versions…")
                versions.isEmpty() -> Text(
                    "No version of ${hit.title} for Minecraft ${version.base}${gameLoader?.let { " with ${it.replaceFirstChar(Char::uppercase)}" } ?: ""}.",
                    style = VXType.bodyLarge, color = c.onSurfaceVariant,
                )
                else -> chosen?.let { ch ->
                    ChoiceMenu(ch, versions.take(30), { v -> v.versionNumber + if (v.versionType == "release") "" else " (${v.versionType})" }, { chosen = it }, "Version")
                }
            }
            val p = plan
            if (p != null) {
                SettingsSection("Will install") {
                    p.items.forEach { item ->
                        LabeledRow(item.title + if (item.isDependency) " (required)" else "", item.version.primaryFile?.let { Format.fileSize(it.size) } ?: "")
                    }
                    if (p.alreadyInstalled.isNotEmpty()) {
                        val n = p.alreadyInstalled.size
                        Text("$n required mod${if (n == 1) " is" else "s are"} already installed.", style = VXType.caption, color = c.onSurfaceVariant)
                    }
                    p.unavailable.forEach { IconLine(Icons.Outlined.WarningAmber, "Required $it has no compatible version.", c.tertiary) }
                    p.conflicts.forEach { IconLine(Icons.Outlined.WarningAmber, "Conflicts with installed $it.", c.tertiary) }
                }
            } else if (chosen != null) {
                Working("Checking dependencies…")
            }
            result?.let { (text, ok) ->
                IconLine(if (ok) Icons.Filled.CheckCircle else Icons.Outlined.Block, text, if (ok) c.primary else c.error)
            }
            if (installing) {
                Working(progress?.let { "Downloading ${it.first}/${it.second}…" } ?: "Downloading…")
            } else {
                PrimaryButton(
                    plan?.let { if (it.items.size > 1) "Install ${hit.title} + ${it.items.size - 1} required" else "Install ${hit.title}" } ?: "Install",
                    height = 46.dp,
                    leading = Icons.Outlined.ArrowCircleDown,
                    enabled = plan != null && result?.second != true,
                ) { install() }
            }
        }
    }
}
