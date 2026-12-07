/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * The Mac's .contextMenu: a right-click opens a VXMenu where the pointer is.
 */

package io.github.voxelium.windows.ui.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

/** [content] with a right-click menu; [items] gets a function that closes the menu. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ContextMenuBox(modifier: Modifier = Modifier, items: @Composable (close: () -> Unit) -> Unit, content: @Composable () -> Unit) {
    var open by remember { mutableStateOf(false) }
    var at by remember { mutableStateOf(DpOffset.Zero) }
    val density = LocalDensity.current
    Box(
        modifier.onPointerEvent(PointerEventType.Press) { e ->
            if (e.buttons.isSecondaryPressed) {
                val p = e.changes.first().position
                at = with(density) { DpOffset(p.x.toDp(), p.y.toDp()) }
                open = true
            }
        },
    ) {
        content()
        Box(Modifier.offset(at.x, at.y).size(0.dp)) {
            VXMenu(open, onDismiss = { open = false }) { items { open = false } }
        }
    }
}
