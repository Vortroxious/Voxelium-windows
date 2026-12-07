/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/Version/WorldsView.swift): the worlds of one
 * installed version, a tab of the version page (its own game folder for modded versions, the
 * shared one for vanilla): import a world folder or .zip, save one as a .zip, delete.
 *
 * Windows difference: the Mac's share sheet becomes "Save as .zip…" (a Save dialog).
 */

package io.github.voxelium.windows.ui.version

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderZip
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.voxelium.core.content.WorldItem
import io.github.voxelium.core.content.WorldManager
import io.github.voxelium.windows.model.InstalledVersion
import io.github.voxelium.windows.platform.Desktop
import io.github.voxelium.windows.platform.FilePicker
import io.github.voxelium.windows.ui.LocalApp
import io.github.voxelium.windows.ui.design.AlertButton
import io.github.voxelium.windows.ui.design.ContextMenuBox
import io.github.voxelium.windows.ui.design.Format
import io.github.voxelium.windows.ui.design.PageColumn
import io.github.voxelium.windows.ui.design.RowCard
import io.github.voxelium.windows.ui.design.SectionLabel
import io.github.voxelium.windows.ui.design.VX
import io.github.voxelium.windows.ui.design.VXAlert
import io.github.voxelium.windows.ui.design.VXMenuItem
import io.github.voxelium.windows.ui.design.VXType
import io.github.voxelium.windows.ui.design.pageItem
import io.github.voxelium.windows.ui.design.vxAppear
import io.github.voxelium.windows.ui.design.vxHover
import io.github.voxelium.windows.ui.design.vxPressable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@Composable
fun WorldsPane(version: InstalledVersion) {
    val app = LocalApp.current
    val model = app.launcher
    val c = VX.colors
    val scope = rememberCoroutineScope()
    val manager = remember(version.id) { model.gameDirectory(version.id)?.let { WorldManager(it) } }

    var worlds by remember { mutableStateOf<List<WorldItem>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<PaneMessage?>(null) }
    var pendingDelete by remember { mutableStateOf<WorldItem?>(null) }

    fun reload() {
        scope.launch {
            worlds = withContext(Dispatchers.IO) { manager?.list() ?: emptyList() }
            loaded = true
        }
    }

    fun importWorlds() {
        val m = manager ?: return
        val picked = FilePicker.openFilesOrFolders("Import a world", "World folders and .zip files", listOf("zip"))
        if (picked.isEmpty()) return
        working = "Importing…"
        message = null
        scope.launch {
            val added = mutableListOf<String>()
            val failed = mutableListOf<String>()
            withContext(Dispatchers.IO) {
                for (file in picked) {
                    try {
                        val world = if (file.isDirectory) m.importFolder(file) else m.importZip(file)
                        added.add(world.name)
                        model.log.info("worlds", "Imported ${file.name} as saves/${world.name} into ${version.id}")
                    } catch (e: Exception) {
                        failed.add(e.message ?: e.toString())
                        model.log.error("worlds", "Import of ${file.name} into ${version.id} failed: $e")
                    }
                }
            }
            working = null
            message = if (failed.isNotEmpty()) PaneMessage((if (added.isEmpty()) "" else "Imported ${added.joinToString()}. ") + failed.joinToString(" "), true)
            else PaneMessage("Imported ${added.joinToString()}.", false)
            reload()
        }
    }

    fun delete(world: WorldItem) {
        try {
            manager?.delete(world)
            message = PaneMessage("Deleted ${world.name}.", false)
            model.log.info("worlds", "Deleted saves/${world.name} from ${version.id}")
        } catch (e: Exception) {
            message = PaneMessage("Could not delete ${world.name}: ${e.message}", true)
            model.log.error("worlds", "Delete of saves/${world.name} from ${version.id} failed: $e")
        }
        pendingDelete = null
        reload()
    }

    // The Mac zips the world and opens the share sheet; here the player picks where the .zip goes.
    fun saveAsZip(world: WorldItem) {
        val dest = FilePicker.saveFile("Save ${world.name} as .zip", "${world.name}.zip") ?: return
        val target = if (dest.extension.lowercase() == "zip") dest else File(dest.path + ".zip")
        working = "Zipping ${world.name}…"
        message = null
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { zip(world.folder, target) } }
            working = null
            result.onSuccess {
                model.log.info("worlds", "Saved saves/${world.name} from ${version.id} as ${target.name}")
                message = PaneMessage("Saved ${world.name} as ${target.name}.", false)
                Desktop.reveal(target)
            }.onFailure { e ->
                target.delete()
                message = PaneMessage("Could not zip ${world.name}: ${e.message}", true)
                model.log.error("worlds", "Zipping saves/${world.name} from ${version.id} failed: $e")
            }
        }
    }

    LaunchedEffect(version.id, model.revision) { reload() }
    LaunchedEffect(message) {
        message?.let { if (!it.isError) { app.toasts.show(it.text); message = null } }
    }

    PageColumn(spacing = 8.dp, top = 12.dp) {
        pageItem {
            val shape = RoundedCornerShape(VX.Radius.small + 2.dp)
            val enabled = working == null
            Row(
                Modifier.fillMaxWidth().heightIn(min = 50.dp).alpha(if (enabled) 1f else 0.5f).vxHover(shape)
                    .background(c.surfaceHigh, shape).vxPressable({ importWorlds() }, enabled = enabled),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Download, null, tint = c.onSurface, modifier = Modifier.size(16.dp))
                Text("Import a world", style = VXType.bodyBold, color = c.onSurface)
            }
        }
        working?.let { w ->
            pageItem(key = "working") {
                RowCard {
                    CircularProgressIndicator(color = c.onSurfaceVariant, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                    Text(w, style = VXType.bodyLarge, color = c.onSurface)
                }
            }
        }
        message?.takeIf { it.isError }?.let { m -> pageItem(key = "message") { MessageCard(m) } }
        pageItem(key = "header") { SectionLabel("Worlds · ${worlds.size}", Modifier.padding(start = 4.dp, top = 6.dp)) }
        if (loaded && worlds.isEmpty()) {
            pageItem(key = "empty") {
                RowCard {
                    Text("No worlds yet. Import a world folder or .zip from your PC, or create one in Minecraft.", style = VXType.bodyLarge, color = c.onSurfaceVariant)
                }
            }
        }
        itemsIndexed(worlds, key = { _, w -> w.id }) { i, world ->
            Box(Modifier.widthIn(max = VX.contentMaxWidth).fillMaxWidth().animateItem().vxAppear(i, "${version.id}/worlds")) {
                ContextMenuBox(items = { close ->
                    VXMenuItem("Save as .zip…") { close(); saveAsZip(world) }
                    VXMenuItem("Show in File Explorer") { close(); Desktop.reveal(world.folder) }
                    VXMenuItem("Delete…", destructive = true) { close(); pendingDelete = world }
                }) {
                    RowCard {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(world.name, style = VXType.headline, color = c.onSurface)
                            Text(
                                listOfNotNull(world.lastPlayed?.let { "Played ${Format.dateTime(it)}" }, Format.fileSize(world.size)).joinToString(" · "),
                                style = VXType.caption, color = c.onSurfaceVariant,
                            )
                        }
                        Box(
                            Modifier.size(30.dp).vxHover(CircleShape).vxPressable({ saveAsZip(world) }, scale = 0.9f, enabled = working == null)
                                .semantics { contentDescription = "Save ${world.name} as .zip" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.FolderZip, null, tint = c.primary, modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }
        }
        pageItem(key = "footer", extraBelow = 8.dp) {
            Footer(
                "You can also drop world folders into Voxelium's data folder → ${savesPath(version)} in File Explorer. " +
                    "Copy worlds only while Minecraft is closed. Right-click a world to save it as a .zip or delete it.",
            )
        }
    }

    pendingDelete?.let { world ->
        VXAlert(
            "Delete ${world.name}?",
            "The world is deleted from this version's saves folder. Save it as a .zip first if you want a copy.",
            listOf(
                AlertButton("Delete world", destructive = true) { delete(world) },
                AlertButton("Cancel", cancel = true) { pendingDelete = null },
            ),
            onDismiss = { pendingDelete = null },
        )
    }
}

private fun savesPath(version: InstalledVersion) =
    if (version.isModded) "minecraft → versions → ${version.id} → saves" else "minecraft → saves"

/** Zips [folder] with its own name as the top folder (what other launchers and Voxelium import). */
private fun zip(folder: File, dest: File) {
    dest.parentFile?.mkdirs()
    val base = folder.parentFile
    ZipOutputStream(dest.outputStream().buffered()).use { out ->
        folder.walkTopDown().forEach { f ->
            val name = f.relativeTo(base).invariantSeparatorsPath + if (f.isDirectory) "/" else ""
            // session.lock is held open by a running game; Minecraft recreates it.
            if (f.name == "session.lock") return@forEach
            out.putNextEntry(ZipEntry(name).also { it.time = f.lastModified() })
            if (f.isFile) f.inputStream().use { it.copyTo(out) }
            out.closeEntry()
        }
    }
}
