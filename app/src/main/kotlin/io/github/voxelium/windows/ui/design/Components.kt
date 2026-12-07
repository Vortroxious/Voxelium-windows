/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/Design/Components.swift): Voxelium's building
 * blocks, with the same sizes, colours, hover and press feedback.
 */

package io.github.voxelium.windows.ui.design

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// MARK: Hover and press

/** A plain button that shrinks a little while pressed (it fades instead when motion is off). */
@Composable
fun Modifier.vxPressable(
    onClick: () -> Unit,
    scale: Float = 0.97f,
    enabled: Boolean = true,
    interaction: MutableInteractionSource = remember { MutableInteractionSource() },
): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val motion = motionEnabled
    val s by animateFloatAsState(if (pressed && motion) scale else 1f, Motion.hover())
    return this
        .graphicsLayer { scaleX = s; scaleY = s; alpha = if (pressed && !motion) 0.75f else 1f }
        .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
        .pointerHoverIcon(PointerIcon.Hand)
}

/** Hover feedback in the shape of the view: an accent edge and, when `lift`, a 2 dp lift with a soft shadow. */
@Composable
fun Modifier.vxHover(
    shape: Shape = RoundedCornerShape(VX.Radius.medium),
    lift: Boolean = false,
    interaction: MutableInteractionSource = remember { MutableInteractionSource() },
): Modifier {
    val hovering by interaction.collectIsHoveredAsState()
    val motion = motionEnabled
    val c = VX.colors
    val edge by animateColorAsState(if (hovering) c.primary.copy(alpha = 0.55f) else c.primary.copy(alpha = 0f), motion(Motion.hover<Color>()))
    val rise by animateDpAsState(if (hovering && lift && motion) (-2).dp else 0.dp, motion(Motion.hover<Dp>()))
    val shadow by animateDpAsState(if (hovering && lift && motion) 10.dp else 0.dp, motion(Motion.hover<Dp>()))
    return this
        .hoverable(interaction)
        .graphicsLayer { translationY = rise.toPx() }
        .shadow(shadow, shape, ambientColor = Color.Black.copy(alpha = 0.22f), spotColor = Color.Black.copy(alpha = 0.22f))
        .border(1.dp, edge, shape)
}

// MARK: Text pieces

/** A page's large title with optional trailing controls. */
@Composable
fun PageHeader(title: String, subtitle: String? = null, trailing: @Composable RowScope.() -> Unit = {}) {
    val c = VX.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = VXType.largeTitle, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = VXType.caption, color = c.onSurfaceVariant)
        }
        trailing()
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, style = VXType.label, color = VX.colors.onSurfaceVariant, modifier = modifier)
}

/** The coloured loader tag ("FABRIC"). */
@Composable
fun LoaderBadge(loader: String?, isModpack: Boolean = false) {
    val (bg, fg) = VX.colors.loaderColors(loader, isModpack)
    Text(
        (if (isModpack) "Modpack" else loader ?: "Vanilla").uppercase(),
        style = VXType.badge, color = fg,
        modifier = Modifier.background(bg, RoundedCornerShape(VX.Radius.extraSmall)).padding(horizontal = 6.dp, vertical = 3.dp),
    )
}

/** A small filled chip ("24 mods"). */
@Composable
fun InfoChip(text: String) {
    val c = VX.colors
    Text(
        text, style = VXType.caption, color = c.onSecondaryContainer,
        modifier = Modifier.background(c.secondaryContainer, RoundedCornerShape(VX.Radius.small)).padding(horizontal = 9.dp, vertical = 4.dp),
    )
}

// MARK: Rows and cards

/** A rounded row container; highlighted when selected, lighter on hover. */
@Composable
fun RowCard(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    interaction: MutableInteractionSource = remember { MutableInteractionSource() },
    content: @Composable RowScope.() -> Unit,
) {
    val c = VX.colors
    val hovering by interaction.collectIsHoveredAsState()
    val shape = RoundedCornerShape(VX.Radius.medium)
    val bg by animateColorAsState(if (selected) c.primaryContainer else if (hovering) c.surfaceHigh else c.surface, Motion.hover())
    val stroke by animateColorAsState(c.primary.copy(alpha = if (selected) 0.6f else if (hovering) 0.4f else 0f), Motion.hover())
    Row(
        modifier
            .fillMaxWidth()
            .hoverable(interaction)
            .background(bg, shape)
            .border(1.dp, stroke, shape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** The round Play button on version rows. */
@Composable
fun RoundPlayButton(label: String, onClick: () -> Unit) {
    val c = VX.colors
    Box(
        Modifier.size(44.dp).vxHover(CircleShape).clip(CircleShape).background(c.secondaryContainer)
            .vxPressable(onClick, scale = 0.92f),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.PlayArrow, contentDescription = label, tint = c.primary, modifier = Modifier.size(22.dp))
    }
}

/** A filter or tab chip. A row of them slides one selected capsule (see `ChipRow`). */
@Composable
fun ToggleChip(title: String, selected: Boolean, drawSelection: Boolean = true, onClick: () -> Unit) {
    val c = VX.colors
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier.heightIn(min = 36.dp).vxHover(CircleShape, interaction = interaction)
            .border(1.dp, c.outline, CircleShape)
            .then(if (selected && drawSelection) Modifier.background(c.primaryContainer, CircleShape).border(1.dp, c.primary, CircleShape) else Modifier)
            .vxPressable(onClick, interaction = interaction)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(title, style = if (selected) VXType.label else VXType.chip, color = if (selected) c.onPrimaryContainer else c.onSurfaceVariant)
    }
}

// MARK: Buttons

/** The big accent action button (52 dp capsule). */
@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, height: Dp = 52.dp, enabled: Boolean = true, leading: ImageVector? = null, onClick: () -> Unit) {
    val c = VX.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovering by interaction.collectIsHoveredAsState()
    val motion = motionEnabled
    val s by animateFloatAsState(if (pressed && motion) 0.98f else 1f, Motion.hover())
    val glow by animateFloatAsState(if (hovering && enabled) 0.1f else 0f, Motion.hover())
    Box(
        modifier.fillMaxWidth().heightIn(min = height).scale(s).alpha(if (enabled) 1f else 0.5f)
            .hoverable(interaction)
            .background(c.primary.copy(alpha = if (pressed) 0.8f else 1f), CircleShape)
            .background(Color.White.copy(alpha = glow), CircleShape)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (leading != null) Icon(leading, null, tint = c.onPrimary, modifier = Modifier.size(18.dp))
            Text(text, style = VXType.button, color = c.onPrimary)
        }
    }
}

/** An outlined secondary button (46 dp capsule). */
@Composable
fun OutlineButton(text: String, modifier: Modifier = Modifier, tint: Color = VX.colors.onSurface, height: Dp = 46.dp, leading: ImageVector? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val c = VX.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val hovering by interaction.collectIsHoveredAsState()
    val motion = motionEnabled
    val s by animateFloatAsState(if (pressed && motion) 0.98f else 1f, Motion.hover())
    val bg by animateColorAsState(if (pressed) c.surfaceHighest else if (hovering) c.surfaceHigh else c.surfaceHigh.copy(alpha = 0f), Motion.hover())
    val edge by animateColorAsState(if (hovering) c.primary.copy(alpha = 0.5f) else c.outline, Motion.hover())
    Box(
        modifier.heightIn(min = height).scale(s).alpha(if (enabled) 1f else 0.5f).hoverable(interaction)
            .background(bg, CircleShape).border(1.dp, edge, CircleShape)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (leading != null) Icon(leading, null, tint = tint, modifier = Modifier.size(15.dp))
            Text(text, style = VXType.bodyBold, color = tint)
        }
    }
}

// MARK: Banners

enum class BannerKind { Info, Warning, Error, Progress }

/** A coloured notice above a page's content (updates, problems). */
@Composable
fun Banner(kind: BannerKind, title: String, message: String? = null, actions: @Composable () -> Unit = {}) {
    val c = VX.colors
    val bg = when (kind) {
        BannerKind.Warning -> c.tertiaryContainer
        BannerKind.Error -> c.errorContainer
        else -> c.surface
    }
    val fg = if (kind == BannerKind.Warning) c.onTertiaryContainer else c.onSurface
    Row(
        Modifier.fillMaxWidth().background(bg, RoundedCornerShape(VX.Radius.medium)).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.width(22.dp), contentAlignment = Alignment.Center) {
            when (kind) {
                BannerKind.Progress -> CircularProgressIndicator(color = fg, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                BannerKind.Info -> Icon(Icons.Filled.Info, null, tint = fg, modifier = Modifier.size(18.dp))
                BannerKind.Warning -> Icon(Icons.Filled.Warning, null, tint = c.tertiary, modifier = Modifier.size(18.dp))
                BannerKind.Error -> Icon(Icons.Filled.Error, null, tint = c.error, modifier = Modifier.size(18.dp))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = VXType.bodyStrong, color = fg)
            if (message != null) Text(message, style = VXType.caption, color = fg.copy(alpha = 0.85f))
            actions()
        }
    }
}

// MARK: Settings rows

/** One setting on a card: title, optional explanation, and its control. */
@Composable
fun SettingRow(title: String, summary: String? = null, modifier: Modifier = Modifier, control: @Composable () -> Unit = {}) {
    val c = VX.colors
    Row(
        modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp)
            .background(c.surface, RoundedCornerShape(VX.Radius.medium))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = VXType.headline, color = c.onSurface)
            if (summary != null) Text(summary, style = VXType.caption, color = c.onSurfaceVariant)
        }
        control()
    }
}

/** One option of a list, with a check when chosen. */
@Composable
fun PickRow(title: String, summary: String? = null, selected: Boolean, onClick: () -> Unit) {
    val c = VX.colors
    val interaction = remember { MutableInteractionSource() }
    RowCard(Modifier.vxPressable(onClick, interaction = interaction), selected = selected, interaction = interaction) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = VXType.headline, color = c.onSurface)
            if (summary != null) {
                Text(summary, style = VXType.caption, color = if (selected) c.onPrimaryContainer else c.onSurfaceVariant, maxLines = 2)
            }
        }
        if (selected) Icon(Icons.Filled.Check, null, tint = c.primary, modifier = Modifier.size(18.dp))
    }
}

// MARK: Brand

/** The Voxelium mark: the cube on its accent tile. */
@Composable
fun VoxeliumMark(size: Dp = 36.dp) {
    val c = VX.colors
    Box(
        Modifier.size(size).background(c.primary, RoundedCornerShape(size * 0.28f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Outlined.ViewInAr, contentDescription = null, tint = c.onPrimary, modifier = Modifier.size(size * 0.62f))
    }
}

/** Fills the remaining space in a Row or Column. */
@Composable
fun RowScope.Fill() = Spacer(Modifier.weight(1f))
