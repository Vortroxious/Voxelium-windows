/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/Version/ContentLibraryView.swift): one kind of
 * content (mods, resource packs or shader packs) of one installed version, a tab of the version
 * page (its own game folder for modded versions, the shared one for vanilla): browse or import,
 * switch on/off, update, remove.
 */

package io.github.voxelium.windows.ui.version

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowCircleDown
import androidx.compose.material.icons.outlined.ArrowCircleDown
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.voxelium.core.content.ContentItem
import io.github.voxelium.core.content.ContentKind
import io.github.voxelium.core.content.ContentManager
import io.github.voxelium.core.content.IrisSettings
import io.github.voxelium.core.content.ModUpdate
import io.github.voxelium.core.content.ModrinthInstaller
import io.github.voxelium.windows.model.InstalledVersion
import io.github.voxelium.windows.model.LauncherModel
import io.github.voxelium.windows.platform.Desktop
import io.github.voxelium.windows.platform.FilePicker
import io.github.voxelium.windows.ui.LocalApp
import io.github.voxelium.windows.ui.browse.BrowseSource
import io.github.voxelium.windows.ui.design.AlertButton
import io.github.voxelium.windows.ui.design.ContextMenuBox
import io.github.voxelium.windows.ui.design.Format
import io.github.voxelium.windows.ui.design.Motion
import io.github.voxelium.windows.ui.design.PageColumn
import io.github.voxelium.windows.ui.design.RowCard
import io.github.voxelium.windows.ui.design.SectionLabel
import io.github.voxelium.windows.ui.design.VX
import io.github.voxelium.windows.ui.design.VXAlert
import io.github.voxelium.windows.ui.design.VXMenuItem
import io.github.voxelium.windows.ui.design.VXSwitch
import io.github.voxelium.windows.ui.design.VXType
import io.github.voxelium.windows.ui.design.pageItem
import io.github.voxelium.windows.ui.design.vxAppear
import io.github.voxelium.windows.ui.design.vxHover
import io.github.voxelium.windows.ui.design.vxPressable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A note on a pane: errors stay until read; successes become a toast. */
data class PaneMessage(val text: String, val isError: Boolean)

@Composable
fun ContentPane(version: InstalledVersion, kind: ContentKind, onBrowse: (BrowseSource) -> Unit) {
    val app = LocalApp.current
    val model = app.launcher
    val c = VX.colors
    val scope = rememberCoroutineScope()
    val manager = remember(version.id) { model.gameDirectory(version.id)?.let { ContentManager(it) } }
    val loaderId = version.loader?.lowercase()

    var items by remember { mutableStateOf<List<ContentItem>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var iris by remember { mutableStateOf<IrisSettings?>(null) }
    var message by remember { mutableStateOf<PaneMessage?>(null) }
    var pendingDelete by remember { mutableStateOf<ContentItem?>(null) }
    // Newer Modrinth versions of installed files, by file path.
    var updates by remember { mutableStateOf<Map<String, ModUpdate>>(emptyMap()) }
    var checkingUpdates by remember { mutableStateOf(false) }
    var updating by remember { mutableStateOf<Set<String>>(emptySet()) }

    fun reload() {
        scope.launch {
            val (list, newIris) = withContext(Dispatchers.IO) {
                (manager?.list(kind) ?: emptyList()) to model.gameDirectory(version.id)?.let { IrisSettings(it) }
            }
            items = list
            iris = newIris
            loaded = true
        }
    }

    // Asks Modrinth which installed files have newer versions (quietly: no message when offline
    // or when nothing came from Modrinth).
    suspend fun checkUpdates() {
        val m = manager ?: return
        if (model.manifestProblem == LauncherModel.ManifestProblem.Offline || checkingUpdates) return
        checkingUpdates = true
        try {
            val found = withContext(Dispatchers.IO) { ModrinthInstaller().checkUpdates(m, kind, version.base, loaderId) }
            updates = found.associateBy { it.file.path }
            if (found.isNotEmpty()) {
                model.log.info("content", "Updates for ${version.id}: " + found.joinToString { "${it.name} ${it.current.versionNumber} → ${it.latest.versionNumber}" })
            }
        } catch (e: Exception) {
            model.log.warning("content", "Update check for ${version.id} failed: $e")
        } finally {
            checkingUpdates = false
        }
    }

    // Installs the newer versions (with any new required mods), replacing the old files once
    // every download is verified.
    fun installUpdates(list: List<ModUpdate>) {
        val m = manager ?: return
        if (list.isEmpty()) return
        scope.launch {
            updating = list.map { it.projectId }.toSet()
            val done = mutableListOf<String>()
            val failed = mutableListOf<String>()
            withContext(Dispatchers.IO) {
                val installer = ModrinthInstaller()
                val installedMods = runCatching { installer.installedProjects(m, ContentKind.MODS).keys }.getOrDefault(emptySet())
                for (update in list) {
                    try {
                        val plan = installer.plan(update.latest, update.name, kind, version.base, loaderId, installedMods - update.projectId)
                        val report = installer.install(plan, kind, m, replacing = mapOf(update.projectId to listOf(update.file)))
                        if (report.succeeded) {
                            done.add(update.name)
                            model.log.info("content", "Updated ${update.name} ${update.current.versionNumber} → ${update.latest.versionNumber} in ${version.id}")
                        } else {
                            failed.add(update.name)
                            report.failures.forEach { (item, err) -> model.log.error("content", "Update download ${item.destination.name}: $err") }
                        }
                    } catch (e: Exception) {
                        failed.add(update.name)
                        model.log.error("content", "Update of ${update.name} failed: $e")
                    }
                }
            }
            updating = emptySet()
            message = if (failed.isEmpty()) {
                PaneMessage("Updated ${done.joinToString()}. Changes apply the next time you start this version.", false)
            } else {
                PaneMessage((if (done.isEmpty()) "" else "Updated ${done.joinToString()}. ") + "Could not update ${failed.joinToString()}; the old version was kept.", true)
            }
            reload()
            updates = emptyMap()
            checkUpdates()
        }
    }

    fun setEnabled(item: ContentItem, on: Boolean) {
        try {
            manager?.setEnabled(item, on)
            message = null
        } catch (e: Exception) {
            message = PaneMessage("Could not ${if (on) "enable" else "disable"} ${item.name}: ${e.message}", true)
        }
        reload()
    }

    fun remove(item: ContentItem) {
        try {
            manager?.remove(item)
            message = PaneMessage("Removed ${item.name}.", false)
            model.log.info("content", "Removed ${kind.folderName}/${item.fileName} from ${version.id}")
        } catch (e: Exception) {
            message = PaneMessage("Could not remove ${item.name}: ${e.message}", true)
        }
        pendingDelete = null
        reload()
    }

    fun setShaders(on: Boolean) {
        val settings = iris ?: return
        try {
            settings.setShadersEnabled(on)
            message = PaneMessage("Shaders ${if (on) "on" else "off"} from the next start.", false)
            model.log.info("content", "Iris shaders ${if (on) "on" else "off"} for ${version.id} (pack: ${settings.shaderPack ?: "none"})")
        } catch (e: Exception) {
            message = PaneMessage("Could not change Iris settings: ${e.message}", true)
        }
        reload()
    }

    fun importFiles() {
        val m = manager ?: return
        val files = FilePicker.openFiles("Add ${kind.title.lowercase()}", if (kind == ContentKind.MODS) listOf("jar", "zip") else listOf("zip"))
        if (files.isEmpty()) return
        scope.launch {
            val added = mutableListOf<String>()
            val failed = mutableListOf<String>()
            withContext(Dispatchers.IO) {
                for (file in files) {
                    try {
                        val item = m.add(file, kind, loaderId)
                        added.add(item.name)
                        model.log.info("content", "Added ${kind.folderName}/${item.fileName} to ${version.id}")
                    } catch (e: Exception) {
                        failed.add(e.message ?: e.toString())
                        model.log.info("content", "Did not add ${file.name} to ${version.id}: $e")
                    }
                }
            }
            message = if (failed.isNotEmpty()) PaneMessage((if (added.isEmpty()) "" else "Added ${added.joinToString()}. ") + failed.joinToString(" "), true)
            else PaneMessage("Added ${added.joinToString()}.", false)
            reload()
        }
    }

    LaunchedEffect(version.id, kind, model.revision) { reload() }
    LaunchedEffect(version.id, kind) { checkUpdates() }
    // Successes become a toast; problems stay on the page until read.
    LaunchedEffect(message) {
        message?.let { if (!it.isError) { app.toasts.show(it.text); message = null } }
    }

    PageColumn(spacing = 8.dp, top = 12.dp) {
        pageItem {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AddTile("Modrinth", Icons.Outlined.Public, Modifier.weight(1f)) { onBrowse(BrowseSource.Modrinth) }
                AddTile("CurseForge", Icons.Outlined.LocalFireDepartment, Modifier.weight(1f)) { onBrowse(BrowseSource.CurseForge) }
                AddTile("Import file", Icons.Outlined.Folder, Modifier.weight(1f)) { importFiles() }
            }
        }
        message?.takeIf { it.isError }?.let { m -> pageItem(key = "message") { MessageCard(m) } }
        val settings = iris
        if (kind == ContentKind.SHADER_PACKS && settings != null && settings.exists) {
            pageItem(key = "iris") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    RowCard {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("Shaders in game", style = VXType.headline, color = c.onSurface)
                            Text(settings.shaderPack?.let { "Iris pack: $it" } ?: "No pack chosen in Iris yet", style = VXType.caption, color = c.onSurfaceVariant)
                        }
                        VXSwitch(settings.shadersEnabled, { setShaders(it) }, label = "Shaders in game")
                    }
                    Footer("If a shader pack leaves the screen black, switch this off and start again. Choose packs in Minecraft's Options → Video Settings → Shader Packs.")
                }
            }
        }
        if (updates.isNotEmpty() || checkingUpdates) {
            pageItem(key = "updates") {
                RowCard {
                    if (checkingUpdates && updates.isEmpty()) {
                        CircularProgressIndicator(color = c.onSurfaceVariant, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                        Text("Checking Modrinth for updates…", style = VXType.bodyLarge, color = c.onSurface)
                    } else {
                        Icon(Icons.Outlined.ArrowCircleDown, null, tint = c.primary, modifier = Modifier.size(16.dp))
                        Text("${updates.size} update${if (updates.size == 1) "" else "s"} available", style = VXType.bodyLarge, color = c.onSurface, modifier = Modifier.weight(1f))
                        if (updates.size > 1) {
                            Text(
                                "Update all", style = VXType.label, color = c.primary,
                                modifier = Modifier.alpha(if (updating.isEmpty()) 1f else 0.5f)
                                    .vxPressable({ installUpdates(updates.values.toList()) }, enabled = updating.isEmpty()),
                            )
                        }
                    }
                }
            }
        }
        pageItem(key = "header") {
            SectionLabel("${kind.title} · ${items.count { it.isEnabled }} of ${items.size} on", Modifier.padding(start = 4.dp, top = 6.dp))
        }
        if (loaded && items.isEmpty()) {
            pageItem(key = "empty") {
                RowCard {
                    Text(
                        "No ${kind.title.lowercase()} yet. Browse Modrinth or CurseForge, or import .${kind.fileExtension} files from your PC.",
                        style = VXType.bodyLarge, color = c.onSurfaceVariant,
                    )
                }
            }
        }
        itemsIndexed(items, key = { _, item -> item.file.path }) { i, item ->
            Box(Modifier.widthIn(max = VX.contentMaxWidth).fillMaxWidth().animateItem().vxAppear(i, "${version.id}/${kind.id}")) {
                ContextMenuBox(items = { close ->
                    VXMenuItem("Show in File Explorer") { close(); Desktop.reveal(item.file) }
                    VXMenuItem("Remove…", destructive = true) { close(); pendingDelete = item }
                }) {
                    ItemRow(
                        item, loaderId, updates[item.file.path], updating,
                        onToggle = { setEnabled(item, it) },
                        onUpdate = { installUpdates(listOf(it)) },
                    )
                }
            }
        }
        pageItem(key = "footer", extraBelow = 8.dp) {
            Footer(footer(kind) + if (items.isEmpty()) "" else " Right-click one to remove it or show it in File Explorer.")
        }
    }

    pendingDelete?.let { item ->
        VXAlert(
            "Remove ${item.name}?",
            "The file is deleted from this version's ${kind.folderName} folder.",
            listOf(
                AlertButton("Remove", destructive = true) { remove(item) },
                AlertButton("Cancel", cancel = true) { pendingDelete = null },
            ),
            onDismiss = { pendingDelete = null },
        )
    }
}

private fun footer(kind: ContentKind): String = when (kind) {
    ContentKind.MODS -> "Changes apply the next time you start this version. Only mods for this version's loader can be added (Quilt also loads Fabric mods)."
    ContentKind.RESOURCE_PACKS -> "Turn packs on in Minecraft's Options → Resource Packs. Switching one off here hides it from the game."
    ContentKind.SHADER_PACKS -> "Shader packs need the Iris mod (Fabric, Quilt, NeoForge) or Oculus (Forge). Your graphics driver runs them directly. Give the game 6–8 GB of memory for shaders (Settings → Game)."
}

/** Modrinth / CurseForge / Import file. */
@Composable
fun AddTile(title: String, icon: ImageVector, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val c = VX.colors
    val shape = RoundedCornerShape(VX.Radius.small + 2.dp)
    Column(
        modifier.heightIn(min = 56.dp).alpha(if (enabled) 1f else 0.5f).vxHover(shape).background(c.surfaceHigh, shape)
            .vxPressable(onClick, enabled = enabled).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, null, tint = c.primary, modifier = Modifier.size(18.dp))
        Text(title, style = VXType.label, color = c.onSurface)
    }
}

/** A problem shown on the page until it's read. */
@Composable
fun MessageCard(m: PaneMessage) {
    RowCard { Text(m.text, style = VXType.bodyLarge, color = if (m.isError) VX.colors.error else VX.colors.primary) }
}

/** A section's footer text. */
@Composable
fun Footer(text: String) {
    Text(text, style = VXType.caption, color = VX.colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
}

@Composable
private fun ItemRow(
    item: ContentItem,
    loaderId: String?,
    update: ModUpdate?,
    updating: Set<String>,
    onToggle: (Boolean) -> Unit,
    onUpdate: (ModUpdate) -> Unit,
) {
    val c = VX.colors
    RowCard {
        // A switched-off item fades back.
        Column(Modifier.weight(1f).alpha(if (item.isEnabled) 1f else 0.6f).animateContentSize(Motion.content()), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(item.name, style = VXType.bodyLarge.copy(fontWeight = FontWeight.Medium), color = if (item.isEnabled) c.onSurface else c.onSurfaceVariant)
            Text(
                listOfNotNull(item.version, Format.fileSize(item.size), if (item.isFolder) "folder" else null).joinToString(" · "),
                style = VXType.caption, color = c.onSurfaceVariant,
            )
            item.description?.takeIf { it.isNotBlank() }?.let { Text(it, style = VXType.caption, color = c.onSurfaceVariant, maxLines = 2) }
            if (update != null) {
                if (update.projectId in updating) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CircularProgressIndicator(color = c.onSurfaceVariant, strokeWidth = 1.5.dp, modifier = Modifier.size(11.dp))
                        Text("Updating…", style = VXType.caption, color = c.onSurfaceVariant)
                    }
                } else {
                    Row(
                        Modifier.alpha(if (updating.isEmpty()) 1f else 0.5f).vxPressable({ onUpdate(update) }, enabled = updating.isEmpty()),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Filled.ArrowCircleDown, null, tint = c.primary, modifier = Modifier.size(13.dp))
                        Text("Update to ${update.latest.versionNumber}", style = VXType.caption, color = c.primary)
                    }
                }
            }
            ContentManager.compatibilityWarning(item, loaderId)?.let { Note(Icons.Outlined.WarningAmber, it, c.tertiary) }
            item.problem?.let { Note(Icons.Outlined.Block, it, c.error) }
        }
        Spacer(Modifier.size(4.dp))
        VXSwitch(item.isEnabled, onToggle, label = item.name)
    }
}

@Composable
private fun Note(icon: ImageVector, text: String, color: androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Icon(icon, null, tint = color, modifier = Modifier.size(12.dp).padding(top = 1.dp))
        Text(text, style = VXType.caption, color = color)
    }
}
