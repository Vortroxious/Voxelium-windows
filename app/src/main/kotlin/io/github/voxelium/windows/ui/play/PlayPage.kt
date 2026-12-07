/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/Play/PlayView.swift and LaunchFlow.swift): Play,
 * the home page. The last played version with a big Play button, every other installed version
 * below it, and who you play as.
 */

package io.github.voxelium.windows.ui.play

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.voxelium.core.content.ContentKind
import io.github.voxelium.core.content.ContentManager
import io.github.voxelium.core.content.ScreenshotFinder
import io.github.voxelium.core.content.ShaderLaunchAdvice
import io.github.voxelium.core.content.WorldManager
import io.github.voxelium.windows.model.AppInfo
import io.github.voxelium.windows.model.GameModel
import io.github.voxelium.windows.model.InstalledVersion
import io.github.voxelium.windows.model.LaunchFlow
import io.github.voxelium.windows.model.LauncherModel
import io.github.voxelium.windows.platform.Desktop
import io.github.voxelium.windows.ui.LocalApp
import io.github.voxelium.windows.ui.design.AlertButton
import io.github.voxelium.windows.ui.design.Banner
import io.github.voxelium.windows.ui.design.BannerKind
import io.github.voxelium.windows.ui.design.InfoChip
import io.github.voxelium.windows.ui.design.LoaderBadge
import io.github.voxelium.windows.ui.design.Motion
import io.github.voxelium.windows.ui.design.PageHeader
import io.github.voxelium.windows.ui.design.PrimaryButton
import io.github.voxelium.windows.ui.design.RowCard
import io.github.voxelium.windows.ui.design.SectionLabel
import io.github.voxelium.windows.ui.design.VX
import io.github.voxelium.windows.ui.design.VXAlert
import io.github.voxelium.windows.ui.design.VXType
import io.github.voxelium.windows.ui.design.motion
import io.github.voxelium.windows.ui.design.motionEnabled
import io.github.voxelium.windows.ui.design.vxAppear
import io.github.voxelium.windows.ui.design.vxHover
import io.github.voxelium.windows.ui.design.vxPressable
import io.github.voxelium.windows.ui.design.vxShake
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class VersionCounts(val mods: Int?, val worlds: Int)

private fun plural(n: Int, word: String) = "$n $word${if (n == 1) "" else "s"}"

@Composable
fun PlayPage(onInstall: () -> Unit, onAccounts: () -> Unit, onOpen: (InstalledVersion) -> Unit) {
    val app = LocalApp.current
    val model = app.launcher
    val game = app.game
    val c = VX.colors
    val motion = motionEnabled
    @Suppress("UNUSED_VARIABLE") val revision = model.revision
    val installed = model.installedVersions
    val last = installed.firstOrNull { it.id == model.settings.selectedVersion } ?: installed.firstOrNull()
    var counts by remember { mutableStateOf<Map<String, VersionCounts>>(emptyMap()) }
    var backdrop by remember { mutableStateOf<ScreenshotFinder.Found?>(null) }
    // Goes up with each failed start, to shake the banner that says so.
    var failures by remember { mutableIntStateOf(0) }
    val ids = installed.map { it.id }

    LaunchedEffect(ids, model.revision) { counts = withContext(Dispatchers.IO) { count(installed, model) } }
    // The backdrop: looked for again when the versions change and after each game.
    LaunchedEffect(ids, last?.id, game.gameActive) {
        val first = last?.let { model.gameDirectory(it.id) }
        val others = installed.mapNotNull { model.gameDirectory(it.id) }
        backdrop = withContext(Dispatchers.IO) { ScreenshotFinder.backdrop(first, others) }
    }
    LaunchedEffect(game.state) { if (game.state.let { it is GameModel.State.Finished && !it.ok }) failures++ }

    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Box(Modifier.fillMaxWidth()) {
                // Scrolls a little slower than the page (parallax), when motion is on.
                HeroBackdrop(
                    backdrop, paused = game.gameActive,
                    modifier = Modifier.fillMaxWidth().height(440.dp).graphicsLayer { if (motion) translationY = scroll.value * 0.4f },
                )
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = VX.pageMargin).padding(top = 20.dp, bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(Modifier.widthIn(max = VX.contentMaxWidth).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        PageHeader("Play") { AccountPill(onAccounts) }
                        Banners(failures)
                        if (last != null) {
                            LastPlayedCard(last, counts[last.id], model.settings.maxMemoryMB, onOpen)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                SectionLabel("Installed · ${installed.size}")
                                Spacer(Modifier.weight(1f))
                                Box(Modifier.heightIn(min = 44.dp).vxPressable(onInstall), contentAlignment = Alignment.Center) {
                                    Text("+ Install", style = VXType.bodyBold, color = c.primary)
                                }
                            }
                            installed.filter { it.id != last.id }.forEachIndexed { i, v ->
                                Box(Modifier.vxAppear(i, "play")) { InstalledVersionRow(v, counts[v.id], onOpen) }
                            }
                        } else if (model.paths != null) {
                            EmptyState(onInstall)
                        }
                        Text(
                            "Not affiliated with Mojang or Microsoft. Minecraft's files are downloaded from Mojang to your device.",
                            style = VXType.caption, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }
    }
    LaunchFlowDialogs(app.flow)
}

/** Who you play as; opens Accounts. */
@Composable
private fun AccountPill(onAccounts: () -> Unit) {
    val c = VX.colors
    val account = LocalApp.current.accounts.account
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier.heightIn(min = 44.dp)
            .vxHover(CircleShape, interaction = interaction)
            .background(c.surface, CircleShape).border(1.dp, c.outline, CircleShape)
            .vxPressable(onAccounts, interaction = interaction)
            .semantics { contentDescription = account?.let { "Playing as ${it.username}. Accounts" } ?: "Sign in with Microsoft. Accounts" }
            .padding(start = 5.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(30.dp).background(c.secondaryContainer, RoundedCornerShape(VX.Radius.extraSmall + 2.dp)), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Person, null, tint = c.onSecondaryContainer, modifier = Modifier.size(16.dp))
        }
        Column {
            Text(account?.username ?: "Sign in", style = VXType.label, color = c.onSurface, maxLines = 1)
            Text(if (account == null) "Needed to play" else "Microsoft", style = VXType.caption.copy(fontSize = 9.sp), color = c.onSurfaceVariant)
        }
    }
}

/** The notices above the card. Each slides in from the top and fades; a failed start shakes once. */
@Composable
private fun Banners(failures: Int) {
    val app = LocalApp.current
    val c = VX.colors
    val state = app.game.state
    val enter = slideInVertically(motion(Motion.content())) { -it / 2 } + expandVertically(motion(Motion.content())) + fadeIn(Motion.content())
    val exit = slideOutVertically(motion(Motion.content())) { -it / 2 } + shrinkVertically(motion(Motion.content())) + fadeOut(Motion.content())
    val release = app.updates.banner
    var lastRelease by remember { mutableStateOf(release) }
    if (release != null) lastRelease = release
    AnimatedVisibility(release != null, enter = enter, exit = exit) {
        val r = release ?: lastRelease ?: return@AnimatedVisibility
        Banner(BannerKind.Info, "Voxelium ${r.version} is available", "You have ${AppInfo.version}. Download the new version; your versions and worlds stay.") {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Open the release", style = VXType.label.copy(fontWeight = FontWeight.Bold), color = c.primary, modifier = Modifier.vxPressable({ Desktop.browse(r.htmlUrl) }))
                Text("Not now", style = VXType.label, color = c.onSurface, modifier = Modifier.vxPressable({ app.updates.dismiss(r) }))
            }
        }
    }
    val progress = (state as? GameModel.State.Starting)?.message ?: (state as? GameModel.State.Running)?.message
    // Keeps the last text while the banner slides out.
    var lastProgress by remember { mutableStateOf("") }
    if (progress != null) lastProgress = progress
    AnimatedVisibility(progress != null, enter = enter, exit = exit) { Banner(BannerKind.Progress, progress ?: lastProgress) }
    val failed = (state as? GameModel.State.Finished)?.takeIf { !it.ok }?.message
    var lastFailed by remember { mutableStateOf("") }
    if (failed != null) lastFailed = failed
    AnimatedVisibility(failed != null, enter = enter, exit = exit) {
        Box(Modifier.vxShake(failures)) { Banner(BannerKind.Error, "Minecraft did not start", failed ?: lastFailed) }
    }
    (app.launcher.manifestProblem as? LauncherModel.ManifestProblem.Startup)?.let {
        Banner(BannerKind.Error, "Voxelium could not start", it.detail)
    }
}

@Composable
private fun EmptyState(onInstall: () -> Unit) {
    val c = VX.colors
    val motion = motionEnabled
    val bounce = remember { Animatable(if (motion) 0.6f else 1f) }
    LaunchedEffect(Unit) { if (motion) bounce.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 500f)) }
    Column(
        Modifier.fillMaxWidth().background(c.surface, RoundedCornerShape(VX.Radius.extraLarge)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Outlined.ViewInAr, null, tint = c.primary, modifier = Modifier.size(34.dp).graphicsLayer { scaleX = bounce.value; scaleY = bounce.value })
        Text("Nothing installed yet", style = VXType.title, color = c.onSurface)
        Text("Pick a Minecraft version and a mod loader to get started.", style = VXType.body, color = c.onSurfaceVariant)
        PrimaryButton("Install Minecraft", modifier = Modifier.padding(top = 4.dp), height = 48.dp, onClick = onInstall)
    }
}

/** The big card for the last played version. */
@Composable
private fun LastPlayedCard(version: InstalledVersion, counts: VersionCounts?, memoryMB: Int, onOpen: (InstalledVersion) -> Unit) {
    val app = LocalApp.current
    val c = VX.colors
    val shape = RoundedCornerShape(VX.Radius.extraLarge)
    Column(
        Modifier.fillMaxWidth()
            .vxHover(shape, lift = true)
            // Slightly see-through over the backdrop.
            .background(c.highlight.copy(alpha = 0.92f), shape)
            .border(1.dp, c.highlightBorder, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("LAST PLAYED", style = VXType.badge.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp), color = c.secondary)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(version.title, style = VXType.title, color = c.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            LoaderBadge(version.loader, version.isModpack)
        }
        if (version.isModded) Text(version.subtitle, style = VXType.caption.copy(fontSize = 10.sp), color = c.onHighlight, maxLines = 1)
        Row(Modifier.padding(top = 4.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            counts?.mods?.let { InfoChip(plural(it, "mod")) }
            counts?.worlds?.let { InfoChip(plural(it, "world")) }
            InfoChip(if (memoryMB % 1024 == 0) "${memoryMB / 1024} GB memory" else "$memoryMB MB memory")
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { LaunchButton(version, app.game, app.flow) }
            Box(
                Modifier.size(52.dp).border(1.dp, c.highlightBorder, CircleShape).vxPressable({ onOpen(version) })
                    .semantics { contentDescription = "Mods, worlds and settings of ${version.title}" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.MoreHoriz, null, tint = c.onSecondaryContainer, modifier = Modifier.size(24.dp))
            }
        }
    }
}

/** One installed version under the card. */
@Composable
private fun InstalledVersionRow(version: InstalledVersion, counts: VersionCounts?, onOpen: (InstalledVersion) -> Unit) {
    val app = LocalApp.current
    val c = VX.colors
    val interaction = remember { MutableInteractionSource() }
    RowCard(interaction = interaction) {
        Row(
            Modifier.weight(1f).vxPressable({ onOpen(version) }, interaction = interaction),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LoaderBadge(version.loader, version.isModpack)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(version.title, style = VXType.headline, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(detail(version, counts), style = VXType.caption, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        RowLaunchButton(version, app.game, app.flow)
    }
}

private fun detail(version: InstalledVersion, counts: VersionCounts?): String {
    val parts = mutableListOf<String>()
    if (version.isModpack) parts += "Modpack · ${version.loaderLine}" else if (!version.isModded) parts += "Vanilla"
    counts?.mods?.let { parts += plural(it, "mod") }
    counts?.worlds?.takeIf { it > 0 }?.let { parts += plural(it, "world") }
    return parts.joinToString(" · ")
}

/** Mods and worlds per version, read from their game folders. */
private fun count(versions: List<InstalledVersion>, model: LauncherModel): Map<String, VersionCounts> =
    versions.mapNotNull { v ->
        val dir = model.gameDirectory(v.id) ?: return@mapNotNull null
        val mods = if (v.isModded) runCatching { ContentManager(dir).list(ContentKind.MODS).size }.getOrNull() else null
        v.id to VersionCounts(mods, runCatching { WorldManager(dir).list().size }.getOrDefault(0))
    }.toMap()

/** The mod warning and the shader render-distance question before a launch. */
@Composable
fun LaunchFlowDialogs(flow: LaunchFlow) {
    flow.modProblems?.let { problems ->
        VXAlert(
            "These mods won't load together", LaunchFlow.modMessage(problems),
            listOf(AlertButton("Play anyway", primary = true) { flow.playDespiteMods() }, AlertButton("Cancel", cancel = true) { flow.cancel() }),
            onDismiss = { flow.cancel() },
        )
    }
    flow.advice?.let { advice ->
        val suggested = ShaderLaunchAdvice.SUGGESTED_RENDER_DISTANCE
        val comfortable = ShaderLaunchAdvice.COMFORTABLE_RENDER_DISTANCE
        VXAlert(
            "Render distance ${advice.renderDistance} with shaders",
            "With the shader pack ${advice.shaderPack} on, render distances above $comfortable can use more memory than the game is given (Settings → Game), and the game closes. $suggested–$comfortable works well.",
            listOf(
                AlertButton("Lower to $suggested and play", primary = true) { flow.lowerAndPlay() },
                AlertButton("Play anyway") { flow.playAnyway() },
                AlertButton("Cancel", cancel = true) { flow.cancel() },
            ),
            onDismiss = { flow.cancel() },
        )
    }
}
