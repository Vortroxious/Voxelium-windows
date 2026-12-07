/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/Design/Components.swift): the settings rows and
 * the sliding chip row. The switch and slider are drawn like the Mac's small controls.
 */

package io.github.voxelium.windows.ui.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** The Mac's small switch: a 38×22 capsule, accent when on, with a white knob. */
@Composable
fun VXSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, label: String? = null, enabled: Boolean = true) {
    val c = VX.colors
    val track by animateColorAsState(if (checked) c.primary else c.surfaceHighest, motion(Motion.hover()))
    val knob by animateDpAsState(if (checked) 18.dp else 2.dp, motion(Motion.layout()))
    Box(
        Modifier.size(38.dp, 22.dp)
            .background(track.copy(alpha = if (enabled) 1f else 0.5f), CircleShape)
            .border(1.dp, if (checked) Color.Transparent else c.outline, CircleShape)
            .clickable(remember { MutableInteractionSource() }, null, enabled = enabled, role = Role.Switch) { onCheckedChange(!checked) }
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { label?.let { contentDescription = it }; stateDescription = if (checked) "On" else "Off" },
    ) {
        Box(
            Modifier.offset(x = knob, y = 2.dp).size(18.dp)
                .shadow(2.dp, CircleShape)
                .background(Color.White, CircleShape),
        )
    }
}

@Composable
fun SwitchSetting(title: String, summary: String? = null, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    SettingRow(title, summary) { VXSwitch(checked, onCheckedChange, label = title) }
}

/** A slider with its value on the right. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SliderSetting(
    title: String,
    summary: String? = null,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    label: (Float) -> String,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val c = VX.colors
    Column(
        Modifier.fillMaxWidth().background(c.surface, RoundedCornerShape(VX.Radius.medium)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = VXType.headline, color = c.onSurface)
                if (summary != null) Text(summary, style = VXType.caption, color = c.onSurfaceVariant)
            }
            Text(label(value), style = VXType.label.copy(fontFeatureSettings = "tnum"), color = c.onSurface)
        }
        Slider(
            value = value,
            onValueChange = { v -> onValueChange(range.start + ((v - range.start) / step).roundToInt() * step) },
            valueRange = range,
            steps = 0, // Snapped above; the Mac's slider shows no tick marks.
            onValueChangeFinished = onValueChangeFinished,
            modifier = Modifier.fillMaxWidth().height(22.dp).semantics { contentDescription = title; stateDescription = label(value) }
                .pointerHoverIcon(PointerIcon.Hand),
            thumb = {
                Box(Modifier.size(20.dp).shadow(2.dp, CircleShape).background(Color.White, CircleShape).border(0.5.dp, c.outline, CircleShape))
            },
            track = { state ->
                val fraction = ((state.value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth().height(4.dp).background(c.surfaceHighest, CircleShape)) {
                    Box(Modifier.fillMaxWidth(fraction).height(4.dp).background(c.primary, CircleShape))
                }
            },
        )
    }
}

/** A choice from a short list, as a menu button with ⌃⌄ like the Mac's pop-up menu. */
@Composable
fun <T> ChoiceSetting(title: String, summary: String? = null, selection: T, options: List<T>, label: (T) -> String, onSelect: (T) -> Unit) {
    SettingRow(title, summary) { ChoiceMenu(selection, options, label, onSelect, title) }
}

@Composable
fun <T> ChoiceMenu(selection: T, options: List<T>, label: (T) -> String, onSelect: (T) -> Unit, description: String? = null) {
    val c = VX.colors
    var open by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    Box {
        Row(
            Modifier.heightIn(min = 36.dp)
                .vxHover(RoundedCornerShape(VX.Radius.small), interaction = interaction)
                .border(1.dp, c.outline, RoundedCornerShape(VX.Radius.small))
                .vxPressable({ open = true }, interaction = interaction)
                .semantics { description?.let { contentDescription = it } }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(label(selection), style = VXType.body, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Filled.UnfoldMore, null, tint = c.onSurface, modifier = Modifier.size(12.dp))
        }
        VXMenu(open, onDismiss = { open = false }) {
            options.forEach { option ->
                VXMenuItem(label(option), checked = option == selection) { open = false; onSelect(option) }
            }
        }
    }
}

/** A right-click or "…" menu in Voxelium's colours. */
@Composable
fun VXMenu(expanded: Boolean, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val c = VX.colors
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = c.surfaceHigh,
        shape = RoundedCornerShape(VX.Radius.small),
        border = androidx.compose.foundation.BorderStroke(1.dp, c.outline),
        shadowElevation = 8.dp,
    ) { content() }
}

@Composable
fun VXMenuItem(text: String, checked: Boolean? = null, destructive: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val c = VX.colors
    DropdownMenuItem(
        text = { Text(text, style = VXType.bodyLarge, color = if (destructive) c.error else c.onSurface) },
        onClick = onClick,
        enabled = enabled,
        leadingIcon = if (checked != null) ({
            Box(Modifier.width(16.dp)) { if (checked) Icon(Icons.Filled.Check, null, tint = c.onSurface, modifier = Modifier.size(14.dp)) }
        }) else null,
        modifier = Modifier.heightIn(min = 28.dp).height(30.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp),
    )
}

/** A one-line text setting. */
@Composable
fun TextSetting(title: String, summary: String? = null, text: String, onTextChange: (String) -> Unit, placeholder: String = "", error: String? = null, monospaced: Boolean = false) {
    val c = VX.colors
    Column(
        Modifier.fillMaxWidth().background(c.surface, RoundedCornerShape(VX.Radius.medium)).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(title, style = VXType.headline, color = c.onSurface)
        if (summary != null) Text(summary, style = VXType.caption, color = c.onSurfaceVariant)
        VXTextField(text, onTextChange, placeholder, isError = error != null, description = title, monospaced = monospaced)
        if (error != null) Text(error, style = VXType.caption, color = c.error)
    }
}

/** The Mac's text field: 44 dp, page colour, a 12 dp rounded edge that turns accent when focused. */
@Composable
fun VXTextField(
    text: String,
    onTextChange: (String) -> Unit,
    placeholder: String = "",
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    description: String? = null,
    monospaced: Boolean = false,
    singleLine: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    /** The Mac's search field: on the surface colour, edged only while focused. */
    surface: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    /** Shows dots instead of the text (an API key). */
    secret: Boolean = false,
) {
    val c = VX.colors
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(VX.Radius.small + 2.dp)
    val rest = if (surface) c.surface.copy(alpha = 0f) else c.outline
    val edge by animateColorAsState(if (isError) c.error else if (focused) c.primary else rest, Motion.hover())
    val style = (if (monospaced) VXType.body.copy(fontFamily = FontFamily.Monospace) else VXType.bodyLarge).copy(color = c.onSurface)
    BasicTextField(
        value = text,
        onValueChange = onTextChange,
        singleLine = singleLine,
        textStyle = style,
        cursorBrush = SolidColor(c.primary),
        keyboardOptions = keyboardOptions,
        visualTransformation = if (secret) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        modifier = modifier.fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .semantics { description?.let { contentDescription = it } },
        decorationBox = { inner ->
            Row(
                Modifier.heightIn(min = 44.dp).background(if (surface) c.surface else c.background, shape).border(1.dp, edge, shape).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                leading?.invoke()
                Box(Modifier.weight(1f)) {
                    if (text.isEmpty()) Text(placeholder, style = style, color = c.onSurfaceVariant.copy(alpha = 0.7f), maxLines = 1)
                    inner()
                }
                trailing?.invoke()
            }
        },
    )
}

/**
 * A row of filter or tab chips that slides one selected capsule between them (the Mac's
 * `matchedGeometryEffect`).
 */
@Composable
fun <T> ChipRow(options: List<T>, selected: T, label: (T) -> String, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    val c = VX.colors
    val density = LocalDensity.current
    val bounds = remember { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val index = options.indexOf(selected)
    val target = bounds[index]
    val x by animateDpAsState(with(density) { (target?.first ?: 0f).toDp() }, motion(Motion.layout()))
    val w by animateDpAsState(with(density) { (target?.second ?: 0f).toDp() }, motion(Motion.layout()))
    Box(modifier) {
        if (target != null) {
            Box(
                Modifier.offset(x = x).width(w).height(36.dp)
                    .background(c.primaryContainer, CircleShape).border(1.dp, c.primary, CircleShape),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEachIndexed { i, option ->
                Box(Modifier.onGloballyPositioned { bounds[i] = it.positionInParent().x to it.size.width.toFloat() }) {
                    ToggleChip(label(option), selected = i == index, drawSelection = false) { onSelect(option) }
                }
            }
        }
    }
}
