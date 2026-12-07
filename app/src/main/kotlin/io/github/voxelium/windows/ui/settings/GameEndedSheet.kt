/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (GameEndedSheet in Settings/LogsView.swift): shown when a game that
 * ran ends with an error. The Mac's Share button is "Show the logs in File Explorer" here.
 */

package io.github.voxelium.windows.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.voxelium.windows.model.LogFiles
import io.github.voxelium.windows.platform.Desktop
import io.github.voxelium.windows.ui.LocalApp
import io.github.voxelium.windows.ui.design.Motion
import io.github.voxelium.windows.ui.design.PrimaryButton
import io.github.voxelium.windows.ui.design.SectionLabel
import io.github.voxelium.windows.ui.design.VX
import io.github.voxelium.windows.ui.design.VXSheet
import io.github.voxelium.windows.ui.design.VXType
import io.github.voxelium.windows.ui.design.motion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun GameEndedSheet(message: String, onDismiss: () -> Unit) {
    val paths = LocalApp.current.launcher.paths
    val c = VX.colors
    var tail by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { tail = withContext(Dispatchers.IO) { LogFiles.gameLogTail(paths) } }
    VXSheet(onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(48.dp).background(c.errorContainer, RoundedCornerShape(VX.Radius.medium)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Warning, null, tint = c.error, modifier = Modifier.size(24.dp))
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Minecraft stopped", style = VXType.title, color = c.onSurface)
                    Text("It ended with an error. The end of its log is below.", style = VXType.caption, color = c.onSurfaceVariant)
                }
            }
            SectionLabel("What happened", Modifier.padding(top = 4.dp))
            SelectionContainer {
                Text(message, style = VXType.body, color = c.onSurface,
                    modifier = Modifier.fillMaxWidth().background(c.surface, RoundedCornerShape(VX.Radius.medium)).padding(14.dp))
            }
            AnimatedVisibility(tail != null, enter = fadeIn(Motion.content()) + slideInVertically(motion(Motion.content())) { it / 8 }) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionLabel("End of Minecraft's log", Modifier.padding(top = 4.dp))
                    SelectionContainer {
                        Text(
                            tail ?: "", style = VXType.caption.copy(fontFamily = FontFamily.Monospace), color = c.onSurface, softWrap = false,
                            modifier = Modifier.fillMaxWidth().background(c.surfaceLowest, RoundedCornerShape(VX.Radius.medium))
                                .border(1.dp, c.outline, RoundedCornerShape(VX.Radius.medium))
                                .horizontalScroll(rememberScrollState()).padding(12.dp),
                        )
                    }
                }
            }
            val files = LogFiles.existing(paths)
            if (files.isNotEmpty()) {
                PrimaryButton("Show the logs in File Explorer", height = 48.dp, modifier = Modifier.padding(top = 4.dp)) { Desktop.reveal(files.last()) }
            }
            Text(
                "When you ask for help, share these two files: launcher.log (Voxelium) and the newest game-….log (Minecraft).",
                style = VXType.caption, color = c.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
        }
    }
}
