/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/Browse/CurseForgeBrowseView.swift): browse
 * CurseForge for one kind of content, filtered to an installed version's Minecraft version and
 * loader, and install with required dependencies. Files whose author doesn't allow downloads in
 * other apps get a link to CurseForge instead.
 */

package io.github.voxelium.windows.ui.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.outlined.ArrowCircleDown
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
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
import io.github.voxelium.core.content.CurseForgeApi
import io.github.voxelium.core.content.CurseForgeException
import io.github.voxelium.core.content.CurseForgeIndex
import io.github.voxelium.core.content.CurseForgeInstallPlan
import io.github.voxelium.core.content.CurseForgeInstaller
import io.github.voxelium.windows.model.CurseForgeKey
import io.github.voxelium.windows.model.InstalledVersion
import io.github.voxelium.windows.model.LauncherModel
import io.github.voxelium.windows.platform.Desktop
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
import io.github.voxelium.windows.ui.design.VXMenu
import io.github.voxelium.windows.ui.design.VXMenuItem
import io.github.voxelium.windows.ui.design.VXSheet
import io.github.voxelium.windows.ui.design.VXTextField
import io.github.voxelium.windows.ui.design.VXType
import io.github.voxelium.windows.ui.design.pageItem
import io.github.voxelium.windows.ui.design.vxAppear
import io.github.voxelium.windows.ui.design.vxHover
import io.github.voxelium.windows.ui.design.vxPressable
import io.github.voxelium.windows.ui.settings.LabeledRow
import io.github.voxelium.windows.ui.settings.SettingsSection
import io.github.voxelium.windows.ui.version.BackButton
import io.github.voxelium.windows.ui.version.Footer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun CurseForgeBrowsePage(version: InstalledVersion, kind: ContentKind, onBack: () -> Unit) {
    val app = LocalApp.current
    var key by remember { mutableStateOf(CurseForgeKey.value(app.secrets)) }
    // CurseForge refused Voxelium's own key this session (revoked): fall back to the player's.
    var builtInRejected by remember { mutableStateOf(false) }
    val builtIn = CurseForgeKey.builtIn
    val own = key
    when {
        builtIn != null && !builtInRejected -> {
            val api = remember(builtIn) { CurseForgeApi(builtIn) }
            CurseForgeSearch(version, kind, api, onBack, usingBuiltInKey = true, onKeyRejected = {
                builtInRejected = true
                app.launcher.log.error("content", "CurseForge refused Voxelium's built-in API key; asking for the player's own")
            })
        }
        own != null -> {
            val api = remember(own) { CurseForgeApi(own) }
            CurseForgeSearch(version, kind, api, onBack, onRemoveKey = {
                CurseForgeKey.delete(app.secrets)
                key = null
                app.launcher.log.info("content", "CurseForge API key removed")
            })
        }
        else -> CurseForgeKeyPage(version, kind, onBack, builtInRejected) { key = it }
    }
}

/** Asks for the player's own API key and checks it before saving. */
@Composable
private fun CurseForgeKeyPage(version: InstalledVersion, kind: ContentKind, onBack: () -> Unit, builtInRejected: Boolean, onSaved: (String) -> Unit) {
    val app = LocalApp.current
    val c = VX.colors
    val scope = rememberCoroutineScope()
    var entered by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun save() {
        val k = entered.trim()
        checking = true
        error = null
        scope.launch {
            try {
                // A one-result search: also catches keys CurseForge won't let search.
                withContext(Dispatchers.IO) { CurseForgeApi(k).search("", ContentKind.MODS, "1.21.11", null, pageSize = 1) }
                CurseForgeKey.save(app.secrets, k)
                app.launcher.log.info("content", "CurseForge API key saved")
                onSaved(k)
            } catch (e: CurseForgeException) {
                error = e.message
            } catch (e: Exception) {
                error = if (LauncherModel.looksOffline(e)) OFFLINE_TEXT else "Couldn't reach CurseForge. Please try again in a moment."
            } finally {
                checking = false
            }
        }
    }

    PageColumn(spacing = 8.dp, top = 12.dp) {
        pageItem { BackButton(version.title, onBack) }
        pageItem(extraBelow = 4.dp) { PageHeader(kind.title) }
        pageItem {
            RowCard {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (builtInRejected) "CurseForge isn't accepting Voxelium's API key right now. Until a Voxelium update fixes that, you can browse with your own key, which CurseForge gives out for free."
                        else "CurseForge only lets apps browse it with an API key. This copy of Voxelium has none built in, so it uses your own, which CurseForge gives out for free.",
                        style = VXType.bodyLarge, color = c.onSurface,
                    )
                    OutlineButton("Get a key at console.curseforge.com", height = 34.dp, leading = Icons.Outlined.Key, tint = c.primary) {
                        Desktop.browse("https://console.curseforge.com/")
                    }
                }
            }
        }
        pageItem { Footer("Sign in there, create an API key, copy it, and paste it below. It's kept encrypted on this PC with Windows' data protection.") }
        pageItem { SectionLabel("API key", Modifier.padding(start = 4.dp, top = 6.dp)) }
        pageItem { VXTextField(entered, { entered = it }, "Paste your API key", description = "CurseForge API key", secret = true, isError = error != null) }
        error?.let { e -> pageItem { Text(e, style = VXType.bodyLarge, color = c.error, modifier = Modifier.padding(horizontal = 4.dp)) } }
        pageItem {
            if (checking) Working("Checking the key…")
            else PrimaryButton("Save", height = 46.dp, enabled = entered.isNotBlank()) { save() }
        }
    }
}

@Composable
private fun CurseForgeSearch(
    version: InstalledVersion,
    kind: ContentKind,
    api: CurseForgeApi,
    onBack: () -> Unit,
    /** Voxelium's own key, not the player's: problems with it are worded for the player. */
    usingBuiltInKey: Boolean = false,
    /** CurseForge refused the key, or the player chose their own instead. */
    onKeyRejected: () -> Unit = {},
    onRemoveKey: (() -> Unit)? = null,
) {
    val app = LocalApp.current
    val model = app.launcher
    val c = VX.colors
    val scope = rememberCoroutineScope()
    val gameLoader = version.loader?.lowercase()
    val manager = remember(version.id) { model.gameDirectory(version.id)?.let { ContentManager(it) } }
    val paging = remember { PagedAppear() }

    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(CurseForgeApi.Sort.POPULARITY) }
    var mods by remember { mutableStateOf<List<CurseForgeApi.Mod>>(emptyList()) }
    var total by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var offerOwnKey by remember { mutableStateOf(false) }
    var installed by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var selected by remember { mutableStateOf<CurseForgeApi.Mod?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var menu by remember { mutableStateOf(false) }

    fun search(reset: Boolean) {
        job?.cancel()
        job = scope.launch {
            loading = true
            error = null
            offerOwnKey = false
            try {
                // CurseForge pages by index; it caps index + pageSize at 10,000.
                val page = withContext(Dispatchers.IO) {
                    api.search(query.trim(), kind, version.base, gameLoader, sort, index = if (reset) 0 else mods.size)
                }
                if (reset) paging.reset() else paging.append(mods.size)
                mods = if (reset) page.mods else mods + page.mods.filter { m -> mods.none { it.id == m.id } }
                total = minOf(page.totalCount, 10_000)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: CurseForgeException) {
                model.log.error("content", "CurseForge search failed: $e")
                when {
                    e is CurseForgeException.InvalidKey && usingBuiltInKey -> onKeyRejected()
                    e is CurseForgeException.SearchNotAllowed && usingBuiltInKey -> {
                        error = "CurseForge isn't letting Voxelium search right now. Please try again later, or browse with your own CurseForge API key."
                        offerOwnKey = true
                    }
                    else -> error = e.message
                }
            } catch (e: Exception) {
                error = if (model.manifestProblem == LauncherModel.ManifestProblem.Offline || LauncherModel.looksOffline(e)) OFFLINE_TEXT
                else "Couldn't reach CurseForge. Please try again in a moment."
                model.log.error("content", "CurseForge search failed: $e")
            } finally {
                loading = false
            }
        }
    }

    suspend fun refreshInstalled() {
        val m = manager ?: return
        installed = withContext(Dispatchers.IO) { runCatching { CurseForgeIndex.load(m).installed(m).keys }.getOrDefault(emptySet()) }
    }

    LaunchedEffect(Unit) { refreshInstalled() }
    LaunchedEffect(sort) { search(reset = true) }

    PageColumn(spacing = 6.dp, top = 12.dp) {
        pageItem { BackButton(version.title, onBack) }
        pageItem(extraBelow = 4.dp) {
            PageHeader(kind.title) {
                if (onRemoveKey != null) {
                    Box {
                        Box(
                            Modifier.size(32.dp).vxHover(androidx.compose.foundation.shape.CircleShape).vxPressable({ menu = true }, scale = 0.9f),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Filled.MoreHoriz, "CurseForge", tint = c.onSurface, modifier = Modifier.size(18.dp)) }
                        VXMenu(menu, onDismiss = { menu = false }) {
                            VXMenuItem("Remove API key", destructive = true) { menu = false; onRemoveKey() }
                        }
                    }
                }
            }
        }
        pageItem(extraBelow = 4.dp) { SearchField(query, { query = it }, "Search CurseForge") { search(reset = true) } }
        if (kind == ContentKind.SHADER_PACKS && version.isModded) {
            pageItem(key = "shader-note") {
                RowCard {
                    IconLine(
                        Icons.Outlined.Info,
                        "Shader packs need the ${if (gameLoader == "forge") "Oculus" else "Iris"} mod. If it isn't installed yet, get it from Modrinth.",
                        c.onSurface, Modifier.weight(1f),
                    )
                }
            }
        }
        pageItem(key = "sort") { ChoiceSetting("Sort", null, sort, CurseForgeApi.Sort.entries, { it.title }) { sort = it } }
        error?.let { e ->
            pageItem(key = "error") {
                RowCard {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(e, style = VXType.bodyLarge, color = c.error)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlineButton("Try again", height = 32.dp) { search(reset = true) }
                            if (offerOwnKey) OutlineButton("Use my own API key instead", height = 32.dp) { onKeyRejected() }
                        }
                    }
                }
            }
        }
        pageItem(key = "header") {
            SectionLabel(
                if (total > 0) "$total on CurseForge for ${version.base}${gameLoader?.let { " · ${it.replaceFirstChar(Char::uppercase)}" } ?: ""}" else "CurseForge",
                Modifier.padding(start = 4.dp, top = 6.dp),
            )
        }
        itemsIndexed(mods, key = { _, m -> m.id }) { i, mod ->
            Box(Modifier.widthIn(max = VX.contentMaxWidth).fillMaxWidth().vxAppear(i, paging)) {
                HitCard({ selected = mod }) {
                    HitRow(mod.name, mod.summary, mod.authors?.firstOrNull()?.name, mod.downloadCount.toLong(), mod.logo?.thumbnailUrl, mod.id in installed)
                }
            }
        }
        if (mods.size < total) {
            pageItem(key = "more") { LoadMore(loading) { search(reset = false) } }
        } else if (loading && mods.isEmpty()) {
            items(8) { i -> Box(Modifier.widthIn(max = VX.contentMaxWidth).fillMaxWidth().padding(horizontal = 14.dp)) { SearchHitSkeleton(i) } }
        }
    }

    selected?.let { mod ->
        CurseForgeProjectSheet(version, kind, mod, api, installed, onInstalled = { scope.launch { refreshInstalled() }; model.changed() }, onDismiss = { selected = null })
    }
}

/** One CurseForge project: pick a compatible file, see what it brings in, install. */
@Composable
private fun CurseForgeProjectSheet(
    version: InstalledVersion,
    kind: ContentKind,
    mod: CurseForgeApi.Mod,
    api: CurseForgeApi,
    installed: Set<Int>,
    onInstalled: () -> Unit,
    onDismiss: () -> Unit,
) {
    val app = LocalApp.current
    val model = app.launcher
    val c = VX.colors
    val scope = rememberCoroutineScope()
    val installer = remember(api) { CurseForgeInstaller(api) }
    val gameLoader = version.loader?.lowercase()

    var files by remember { mutableStateOf<List<CurseForgeApi.File>>(emptyList()) }
    var chosen by remember { mutableStateOf<CurseForgeApi.File?>(null) }
    var plan by remember { mutableStateOf<CurseForgeInstallPlan?>(null) }
    var loading by remember { mutableStateOf(true) }
    var installing by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var result by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    // The chosen file itself can only be downloaded on CurseForge's website.
    val chosenBlocked = chosen?.downloadUrl == null && chosen != null

    LaunchedEffect(Unit) {
        try {
            files = withContext(Dispatchers.IO) { api.files(mod.id, kind, version.base, gameLoader) }
        } catch (e: Exception) {
            result = ((e as? CurseForgeException)?.message ?: "Couldn't load the files from CurseForge.") to false
            model.log.error("content", "CurseForge files for ${mod.id} failed: $e")
        }
        chosen = CurseForgeApi.preferred(files)
        loading = false
    }
    LaunchedEffect(chosen?.id) {
        plan = null
        val f = chosen ?: return@LaunchedEffect
        plan = withContext(Dispatchers.IO) { runCatching { installer.plan(f, mod, version.base, gameLoader, installed - mod.id) }.getOrNull() }
    }

    fun install() {
        val p = plan ?: return
        val dir = model.gameDirectory(version.id) ?: return
        installing = true
        result = null
        scope.launch {
            try {
                val report = withContext(Dispatchers.IO) {
                    installer.install(p, kind, ContentManager(dir)) { progress = it.completed to it.total }
                }
                val names = p.downloadable.map { it.mod.name }
                if (report.succeeded) {
                    val skipped = if (p.blocked.isEmpty()) "" else " ${p.blocked.size} more only on CurseForge's website."
                    result = "Installed ${names.joinToString()}.$skipped" to true
                    model.log.info("content", "CurseForge: installed ${p.downloadable.joinToString { "${it.mod.name} ${it.file.displayName}" }} into ${version.id}")
                    onInstalled()
                } else {
                    val n = report.failures.size
                    result = "$n download${if (n == 1) "" else "s"} failed. Nothing was replaced." to false
                    report.failures.forEach { (item, err) -> model.log.error("content", "CurseForge download ${item.destination.name}: $err") }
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
                FadingIcon(mod.logo?.thumbnailUrl, 52.dp)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(mod.name, style = VXType.title, color = c.onSurface)
                    mod.authors?.firstOrNull()?.let { Text("by ${it.name}", style = VXType.caption, color = c.onSurfaceVariant) }
                }
            }
            Text(mod.summary, style = VXType.bodyLarge, color = c.onSurface)
            mod.websiteUrl?.let { url ->
                OutlineButton("Open on CurseForge", height = 32.dp, leading = Icons.Outlined.OpenInBrowser, tint = c.primary) { Desktop.browse(url) }
            }
            if (mod.id in installed) {
                IconLine(Icons.Outlined.CheckCircle, "Installed. Installing again replaces it with the file below.", c.primary)
            }
            SectionLabel("File for ${version.base}", Modifier.padding(top = 6.dp))
            when {
                loading && files.isEmpty() -> Working("Loading files…")
                files.isEmpty() -> Text(
                    "No file of ${mod.name} for Minecraft ${version.base}${if (kind == ContentKind.MODS) gameLoader?.let { " with ${it.replaceFirstChar(Char::uppercase)}" } ?: "" else ""}.",
                    style = VXType.bodyLarge, color = c.onSurfaceVariant,
                )
                else -> chosen?.let { ch ->
                    ChoiceMenu(ch, files.take(30), { f -> f.displayName + if (f.releaseType == 1) "" else " (${f.releaseName})" }, { chosen = it }, "File")
                }
            }
            val p = plan
            if (p != null) {
                SettingsSection("Will install") {
                    p.downloadable.forEach { item ->
                        LabeledRow(item.mod.name + if (item.isDependency) " (required)" else "", Format.fileSize(item.file.fileLength))
                    }
                    if (p.alreadyInstalled.isNotEmpty()) {
                        val n = p.alreadyInstalled.size
                        Text("$n required mod${if (n == 1) " is" else "s are"} already installed.", style = VXType.caption, color = c.onSurfaceVariant)
                    }
                    p.unavailable.forEach { IconLine(Icons.Outlined.WarningAmber, "Required $it has no compatible file.", c.tertiary) }
                    p.conflicts.forEach { IconLine(Icons.Outlined.WarningAmber, "Conflicts with installed $it.", c.tertiary) }
                }
                if (p.blocked.isNotEmpty()) {
                    SettingsSection(
                        "Only on CurseForge's website",
                        footer = "These authors only allow downloads on CurseForge's website. Download the file there, then add it with Import file.",
                    ) {
                        p.blocked.forEach { item ->
                            val url = item.mod.websiteUrl?.let { "${it.trimEnd('/')}/files/${item.file.id}" }
                            if (url != null) {
                                Row(Modifier.vxPressable({ Desktop.browse(url) }), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Outlined.OpenInBrowser, null, tint = c.primary, modifier = Modifier.size(14.dp))
                                    Text("${item.mod.name}: ${item.file.displayName}", style = VXType.bodyLarge, color = c.primary)
                                }
                            } else {
                                Text("${item.mod.name}: ${item.file.displayName}", style = VXType.bodyLarge, color = c.onSurface)
                            }
                        }
                    }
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
                    plan?.let { if (it.downloadable.size > 1) "Install ${mod.name} + ${it.downloadable.size - 1} required" else "Install ${mod.name}" } ?: "Install",
                    height = 46.dp,
                    leading = Icons.Outlined.ArrowCircleDown,
                    enabled = plan != null && !chosenBlocked && result?.second != true,
                ) { install() }
            }
        }
    }
}
