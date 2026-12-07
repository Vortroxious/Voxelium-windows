/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * The Mac's alerts (icon, bold title, message, stacked buttons) and sheets, drawn inside the
 * window in Voxelium's colours.
 */

package io.github.voxelium.windows.ui.design

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** One button of an alert. The first `primary` one is drawn in the accent; Esc picks the `cancel` one. */
data class AlertButton(val title: String, val primary: Boolean = false, val cancel: Boolean = false, val destructive: Boolean = false, val action: () -> Unit)

/** A Mac-style alert: the Voxelium mark, a bold title, the message and the buttons stacked. */
@Composable
fun VXAlert(title: String, message: String?, buttons: List<AlertButton>, onDismiss: () -> Unit) {
    val c = VX.colors
    val cancel = buttons.firstOrNull { it.cancel }
    Dialog(onDismissRequest = { (cancel?.action ?: onDismiss)() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        PopIn {
            Column(
                Modifier.width(300.dp)
                    .shadow(24.dp, RoundedCornerShape(VX.Radius.medium), ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f))
                    .background(c.surfaceHigh, RoundedCornerShape(VX.Radius.medium))
                    .border(1.dp, c.outline, RoundedCornerShape(VX.Radius.medium))
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                VoxeliumMark(52.dp)
                Text(title, style = VXType.headline, color = c.onSurface, textAlign = TextAlign.Center)
                if (message != null) {
                    Text(message, style = VXType.caption, color = c.onSurface, textAlign = TextAlign.Center,
                        modifier = Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState()))
                }
                Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Stacked as on macOS: the default first, Cancel last.
                    buttons.sortedBy { if (it.primary) 0 else if (it.cancel) 2 else 1 }.forEach { b -> AlertButtonView(b) }
                }
            }
        }
    }
}

@Composable
private fun AlertButtonView(b: AlertButton) {
    val c = VX.colors
    if (b.primary) PrimaryButton(b.title, height = 30.dp, onClick = b.action)
    else OutlineButton(b.title, Modifier.fillMaxWidth(), tint = if (b.destructive) c.error else c.onSurface, height = 30.dp, onClick = b.action)
}

/** A sheet: a card over the window with a title row and a Close button (Esc closes it). */
@Composable
fun VXSheet(onDismiss: () -> Unit, width: Dp = 560.dp, closeTitle: String = "Close", content: @Composable ColumnScope.() -> Unit) {
    val c = VX.colors
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        PopIn(fromTop = true) {
            Column(
                Modifier.widthIn(max = width).fillMaxWidth(0.92f).heightIn(max = 640.dp)
                    .shadow(28.dp, RoundedCornerShape(VX.Radius.large), ambientColor = Color.Black.copy(alpha = 0.4f), spotColor = Color.Black.copy(alpha = 0.4f))
                    .background(c.background, RoundedCornerShape(VX.Radius.large))
                    .border(1.dp, c.outline, RoundedCornerShape(VX.Radius.large))
                    .onPreviewKeyEvent { e -> if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) { onDismiss(); true } else false },
            ) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 12.dp), horizontalArrangement = Arrangement.End) {
                    OutlineButton(closeTitle, height = 30.dp, onClick = onDismiss)
                }
                Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = VX.pageMargin, vertical = 12.dp), content = content)
            }
        }
    }
}

/** Scales and fades a dialog in (or slides a sheet down a little), like the Mac's. */
@Composable
private fun PopIn(fromTop: Boolean = false, content: @Composable () -> Unit) {
    val motion = motionEnabled
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) { p.animateTo(1f, if (motion) Motion.toast() else Motion.reduced()) }
    Box(
        Modifier.graphicsLayer {
            alpha = p.value.coerceIn(0f, 1f)
            if (motion) {
                if (fromTop) translationY = (1f - p.value) * -24.dp.toPx()
                else { scaleX = 0.92f + 0.08f * p.value; scaleY = scaleX }
            }
        },
    ) { content() }
}
