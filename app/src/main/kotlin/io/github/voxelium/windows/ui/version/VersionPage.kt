/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/Version/VersionView.swift): one installed version's
 * mods, resource packs, shader packs, worlds and settings, pushed over Play like the Mac's
 * NavigationStack. Browse (Modrinth, CurseForge) is pushed over it in turn.
 *
 * Windows differences: no Renderer section (Windows has one renderer, the graphics driver's own
 * OpenGL), and "Show in File Explorer" in place of "Show in Finder".
 */

package io.github.voxelium.windows.ui.version

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.voxelium.core.content.ContentKind
import io.github.voxelium.core.launch.JvmArguments
import io.github.voxelium.core.launch.LaunchIdentity
import io.github.voxelium.core.launch.LaunchPlan
import io.github.voxelium.core.launch.LaunchPlanner
import io.github.voxelium.core.launch.VersionDeleteException
import io.github.voxelium.core.launch.VersionDeleter
import io.github.voxelium.core.launch.VersionResolver
import io.github.voxelium.windows.model.InstalledVersion
import io.github.voxelium.windows.model.LauncherModel
import io.github.voxelium.windows.ui.LocalApp
import io.github.voxelium.windows.ui.browse.BrowseSource
import io.github.voxelium.windows.ui.browse.BrowseTarget
import io.github.voxelium.windows.ui.browse.CurseForgeBrowsePage
import io.github.voxelium.windows.ui.browse.ModrinthBrowsePage
import io.github.voxelium.windows.ui.design.AlertButton
import io.github.voxelium.windows.ui.design.ChipRow
import io.github.voxelium.windows.ui.design.LoaderBadge
import io.github.voxelium.windows.ui.design.Motion
import io.github.voxelium.windows.ui.design.OutlineButton
import io.github.voxelium.windows.ui.design.PageColumn
import io.github.voxelium.windows.ui.design.SettingRow
import io.github.voxelium.windows.ui.design.VX
import io.github.voxelium.windows.ui.design.VXAlert
import io.github.voxelium.windows.ui.design.VXTextField
import io.github.voxelium.windows.ui.design.VXType
import io.github.voxelium.windows.ui.design.motionEnabled
import io.github.voxelium.windows.ui.design.pageItem
import io.github.voxelium.windows.ui.design.vxHover
import io.github.voxelium.windows.ui.design.vxPressable
import io.github.voxelium.windows.ui.install.InstallRowStatus
import io.github.voxelium.windows.ui.play.LaunchFlowDialogs
import io.github.voxelium.windows.ui.settings.LabeledRow
import io.github.voxelium.windows.ui.settings.SettingsSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The back button above a pushed page (the Mac's toolbar back chevron). */
@Composable
fun BackButton(title: String, onBack: () -> Unit) {
    val c = VX.colors
    Row(
        Modifier.vxPressable(onBack).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = c.primary, modifier = Modifier.size(16.dp))
        Text(title, style = VXType.bodyBold, color = c.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A tab of the version page. */
sealed class VersionTab {
    data class Content(val kind: ContentKind) : VersionTab()
    data object Worlds : VersionTab()
    data object Settings : VersionTab()

    val title: String
        get() = when (this) {
            is Content -> kind.title
            Worlds -> "Worlds"
            Settings -> "Settings"
        }
}

private fun tabsOf(version: InstalledVersion): List<VersionTab> =
    (if (version.isModded) ContentKind.entries else listOf(ContentKind.RESOURCE_PACKS)).map { VersionTab.Content(it) } +
        listOf(VersionTab.Worlds, VersionTab.Settings)

/** For checking the UI in development: VXW_UI_VERSION_TAB=worlds|settings|mods|… and VXW_UI_BROWSE=modrinth|curseforge. */
private fun startTab(tabs: List<VersionTab>): VersionTab {
    val wanted = System.getenv("VXW_UI_VERSION_TAB") ?: return tabs[0]
    return tabs.firstOrNull { (it as? VersionTab.Content)?.kind?.id == wanted || it.title.lowercase() == wanted } ?: tabs[0]
}

private fun startBrowse(tab: VersionTab): BrowseTarget? {
    val kind = (tab as? VersionTab.Content)?.kind ?: return null
    return when (System.getenv("VXW_UI_BROWSE")) {
        "modrinth" -> BrowseTarget(BrowseSource.Modrinth, kind)
        "curseforge" -> BrowseTarget(BrowseSource.CurseForge, kind)
        else -> null
    }
}

/** A page pushed over another: slides in a third of the way with a fade, like the Mac's NavigationStack. */
fun <S> AnimatedContentTransitionScope<S>.pushTransition(forward: Boolean, motion: Boolean): ContentTransform =
    if (!motion) fadeIn(Motion.reduced()) togetherWith fadeOut(Motion.reduced())
    else (slideInHorizontally(Motion.page()) { if (forward) it / 3 else -it / 3 } + fadeIn(Motion.page())) togetherWith
        (slideOutHorizontally(Motion.page()) { if (forward) -it / 3 else it / 3 } + fadeOut(Motion.page()))

@Composable
fun VersionPage(version: InstalledVersion, onBack: () -> Unit) {
    val app = LocalApp.current
    val tabs = remember(version.id) { tabsOf(version) }
    var tab by remember(version.id) { mutableStateOf(startTab(tabs)) }
    var browse by remember(version.id) { mutableStateOf(startBrowse(tab)) }
    val motion = motionEnabled
    AnimatedContent(
        targetState = browse,
        transitionSpec = { pushTransition(targetState != null, motion) },
        label = "version-stack",
    ) { b ->
        when (b?.source) {
            null -> VersionMain(version, tabs, tab, onTab = { tab = it }, onBack = onBack, onBrowse = { browse = it })
            BrowseSource.Modrinth -> ModrinthBrowsePage(version, b.kind, onBack = { browse = null })
            BrowseSource.CurseForge -> CurseForgeBrowsePage(version, b.kind, onBack = { browse = null })
        }
    }
    LaunchFlowDialogs(app.flow)
}

@Composable
private fun VersionMain(
    version: InstalledVersion,
    tabs: List<VersionTab>,
    tab: VersionTab,
    onTab: (VersionTab) -> Unit,
    onBack: () -> Unit,
    onBrowse: (BrowseTarget) -> Unit,
) {
    // Which side the new pane pushes in from: the new tab's side of the old one.
    var forward by remember { mutableStateOf(true) }
    val motion = motionEnabled
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().padding(horizontal = VX.pageMargin).padding(top = 12.dp), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = VX.contentMaxWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                BackButton("Play", onBack)
                Header(version)
                ChipRow(tabs, tab, { it.title }) { t ->
                    if (t != tab) {
                        forward = tabs.indexOf(t) > tabs.indexOf(tab)
                        onTab(t)
                    }
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    if (!motion) fadeIn(Motion.reduced()) togetherWith fadeOut(Motion.reduced())
                    else slideInHorizontally(Motion.page()) { if (forward) it else -it } togetherWith
                        slideOutHorizontally(Motion.page()) { if (forward) -it else it }
                },
                label = "version-tab",
            ) { t ->
                when (t) {
                    is VersionTab.Content -> ContentPane(version, t.kind, onBrowse = { onBrowse(BrowseTarget(it, t.kind)) })
                    VersionTab.Worlds -> WorldsPane(version)
                    VersionTab.Settings -> VersionSettingsPane(version, onDeleted = onBack)
                }
            }
        }
    }
}

@Composable
private fun Header(version: InstalledVersion) {
    val c = VX.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(version.title, style = VXType.title, color = c.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                LoaderBadge(version.loader, version.isModpack)
            }
            if (version.isModded) Text(version.subtitle, style = VXType.caption, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        PlayPill(version)
    }
}

/** The header's Play capsule (disabled while a game runs, as on the Mac). */
@Composable
private fun PlayPill(version: InstalledVersion) {
    val app = LocalApp.current
    val c = VX.colors
    val enabled = !app.game.gameActive
    Row(
        Modifier.heightIn(min = 44.dp).alpha(if (enabled) 1f else 0.5f)
            .vxHover(CircleShape).clip(CircleShape).background(c.primary)
            .vxPressable({ app.flow.play(version.id) }, enabled = enabled)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Filled.PlayArrow, null, tint = c.onPrimary, modifier = Modifier.size(18.dp))
        Text("Play", style = VXType.button, color = c.onPrimary)
    }
}

// MARK: Settings tab

/** A version's own actions: check its files, Java arguments, the launch plan, delete. */
@Composable
fun VersionSettingsPane(version: InstalledVersion, onDeleted: () -> Unit) {
    val app = LocalApp.current
    val model = app.launcher
    val c = VX.colors
    val scope = rememberCoroutineScope()
    val entry = model.manifest?.versions?.firstOrNull { it.id == version.id }
    var confirmDelete by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }
    var plan by remember(version.id) { mutableStateOf<LaunchPlan?>(null) }
    var planError by remember(version.id) { mutableStateOf<String?>(null) }
    val gameDir = model.gameDirectory(version.id)

    PageColumn(spacing = 8.dp, top = 12.dp) {
        if (!version.isModded && entry != null) {
            pageItem {
                val busy = model.installState[entry.id].let { it is LauncherModel.InstallState.Preparing || it is LauncherModel.InstallState.Downloading }
                SettingRow("Verify / repair files", "Checks every file and downloads what is missing or damaged.") {
                    OutlineButton("Verify", height = 36.dp, enabled = !busy) { model.install(entry) }
                }
            }
            pageItem { Column(Modifier.padding(horizontal = 4.dp)) { InstallRowStatus(entry.id) } }
        }
        pageItem { JavaArgumentsSection(version) }
        pageItem {
            SettingRow("Launch plan", "Shows how Minecraft would start, without starting it.") {
                OutlineButton("Prepare", height = 36.dp) {
                    scope.launch {
                        planError = null
                        val result = withContext(Dispatchers.IO) { runCatching { preparePlan(model, version.id) } }
                        result.onSuccess {
                            plan = it
                            model.log.info("launch", "Launch plan for ${version.id}: ${it.mainClass}, Java ${it.requiredJavaMajor ?: "?"}, ${it.classpath.size} classpath entries, ${it.missingFiles.size} missing")
                        }.onFailure {
                            plan = null
                            planError = it.message ?: it.toString()
                            model.log.error("launch", "Launch plan for ${version.id} failed: $it")
                        }
                    }
                }
            }
        }
        plan?.let { p ->
            pageItem {
                SettingsSection(null) {
                    LabeledRow("Main class", p.mainClass)
                    LabeledRow("Java", p.requiredJavaMajor?.toString() ?: "?")
                    LabeledRow("Classpath entries", "${p.classpath.size}")
                    LabeledRow("Missing files", "${p.missingFiles.size}")
                }
            }
        }
        planError?.let { e -> pageItem { Text(e, style = VXType.caption, color = c.error, modifier = Modifier.padding(horizontal = 4.dp)) } }
        if (gameDir != null) {
            pageItem {
                SettingsSection(
                    "Game folder",
                    footer = if (version.isModded) "This version has its own game folder: mods, config and worlds stay apart from other versions."
                    else "Vanilla versions share one game folder.",
                ) {
                    SelectionContainer {
                        Text(gameDir.path, style = VXType.caption.copy(fontFamily = FontFamily.Monospace), color = c.onSurfaceVariant)
                    }
                }
            }
        }
        pageItem(extraBelow = 8.dp) {
            SettingRow("Delete version", if (version.isModded) "Removes this version and its game folder." else "Removes this version; shared worlds stay.") {
                OutlineButton("Delete", tint = c.error, height = 36.dp, enabled = !app.game.gameActive) {
                    val blockers = model.versionsBuildingOn(version.id)
                    if (blockers.isEmpty()) confirmDelete = true
                    else deleteError = VersionDeleteException.NeededBy(version.id, blockers).message
                }
            }
        }
    }

    if (confirmDelete) {
        VXAlert(
            "Delete ${version.title}?",
            deleteMessage(model, version),
            listOf(
                AlertButton("Delete", destructive = true) {
                    confirmDelete = false
                    scope.launch {
                        val error = model.deleteVersion(version.id)
                        if (error == null) onDeleted() else deleteError = error
                    }
                },
                AlertButton("Cancel", cancel = true) { confirmDelete = false },
            ),
            onDismiss = { confirmDelete = false },
        )
    }
    deleteError?.let { e ->
        VXAlert("Not deleted", e, listOf(AlertButton("OK", primary = true, cancel = true) { deleteError = null }), onDismiss = { deleteError = null })
    }
}

/** The plan with a stand-in player (no sign-in needed to look at it). */
private fun preparePlan(model: LauncherModel, id: String): LaunchPlan {
    val paths = model.paths ?: error("The data folder is not ready.")
    val resolved = VersionResolver(paths).resolve(id)
    return LaunchPlanner(paths).plan(
        resolved.info,
        LaunchIdentity("Player", "0".repeat(32), "<token>", "msa"),
        extraJvmArguments = JvmArguments.forLaunch(model.settings.jvmArgumentsText(id)),
        gameDirectory = model.gameDirectory(id),
    )
}

private fun deleteMessage(model: LauncherModel, version: InstalledVersion): String {
    if (!version.isModded) {
        return "Removes Minecraft ${version.id}. Worlds, resource packs and settings of vanilla versions are shared and stay."
    }
    val worlds = model.paths?.let { VersionDeleter(it).worldCount(version.id) } ?: 0
    val worldText = if (worlds == 0) "its worlds" else "its $worlds world${if (worlds == 1) "" else "s"}"
    return "This also deletes $worldText, mods, shader packs and settings in its game folder. To keep a world, save it as a .zip from Worlds first. This can't be undone."
}

/** A version's own Java arguments: typed, checked as you type, saved when they're valid. */
@Composable
private fun JavaArgumentsSection(version: InstalledVersion) {
    val model = LocalApp.current.launcher
    val c = VX.colors
    var text by remember(version.id) { mutableStateOf(model.settings.jvmArgumentsText(version.id)) }
    fun problem(t: String): String? = runCatching { JvmArguments.parse(t) }.exceptionOrNull()?.let { it.message ?: it.toString() }
    val problem = problem(text)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Java arguments", style = VXType.label, color = c.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp, top = 6.dp))
        VXTextField(
            text,
            { new ->
                text = new
                // Saved only when valid, so a half-typed quote never reaches the game.
                if (problem(new) == null && new != model.settings.jvmArgumentsText(version.id)) {
                    model.updateSettings { it.withJvmArguments(version.id, new) }
                }
            },
            "For example -XX:+UseZGC",
            isError = problem != null,
            description = "Java arguments",
            monospaced = true,
            singleLine = false,
        )
        AnimatedVisibility(problem != null, enter = fadeIn(Motion.content()) + slideInVertically(Motion.content()) { -it / 2 }, exit = fadeOut(Motion.content())) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Filled.Warning, null, tint = c.error, modifier = Modifier.size(12.dp))
                Text(problem ?: "", style = VXType.caption, color = c.error)
            }
        }
        Text(
            "For this version only, from its next start. They come after Voxelium's own, so -Xmx here replaces the memory in Settings → Game. Leave empty for none.",
            style = VXType.caption, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}
