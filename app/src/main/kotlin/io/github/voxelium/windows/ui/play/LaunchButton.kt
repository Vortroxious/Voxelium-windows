/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/Play/LaunchButton.swift): the Play buttons change
 * in place while a game starts and runs.
 */

package io.github.voxelium.windows.ui.play

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.voxelium.windows.model.GameModel
import io.github.voxelium.windows.model.InstalledVersion
import io.github.voxelium.windows.model.LaunchFlow
import io.github.voxelium.windows.ui.design.Motion
import io.github.voxelium.windows.ui.design.VX
import io.github.voxelium.windows.ui.design.VXType
import io.github.voxelium.windows.ui.design.motion
import io.github.voxelium.windows.ui.design.motionEnabled
import io.github.voxelium.windows.ui.design.shimmering
import io.github.voxelium.windows.ui.design.vxHover
import io.github.voxelium.windows.ui.design.vxPressable

/** What a version's Play button shows. */
sealed class LaunchPhase {
    /** Ready to play (or another version is busy, then the button is disabled). */
    data object Ready : LaunchPhase()
    /** Starting: a short name for the step, and how far it is when that can be counted. */
    data class Starting(val step: String, val progress: Double?) : LaunchPhase()
    /** The game runs: the button stops it. */
    data object Running : LaunchPhase()

    companion object {
        fun of(version: String, game: GameModel): LaunchPhase {
            if (game.activeVersion != version) return Ready
            return when (val s = game.state) {
                is GameModel.State.Starting -> Starting(short(s.message), game.startProgress)
                is GameModel.State.Running -> Running
                else -> Ready
            }
        }

        /** The step in two or three words; the banner above keeps the whole sentence. */
        fun short(message: String): String {
            val m = message.lowercase()
            return when {
                "sign-in" in m || "sign in" in m -> "Signing in…"
                "java" in m -> "Getting Java…"
                "mod loader" in m -> "Setting up…"
                m.startsWith("starting") -> "Starting…"
                "download" in m -> "Downloading…"
                else -> "Preparing…"
            }
        }
    }
}

/**
 * The big Play button on the last-played card. While the game starts it shows the step (filling
 * from the left when the step can be counted, with a shimmer when it can't); while it runs it
 * becomes Stop.
 */
@Composable
fun LaunchButton(version: InstalledVersion, game: GameModel, flow: LaunchFlow) {
    val c = VX.colors
    val motion = motionEnabled
    val phase = LaunchPhase.of(version.id, game)
    val enabled = when (phase) {
        LaunchPhase.Ready -> !game.gameActive
        is LaunchPhase.Starting -> false
        LaunchPhase.Running -> true
    }
    val interaction = remember { MutableInteractionSource() }
    val hovering by interaction.collectIsHoveredAsState()
    val fg by animateColorAsState(if (phase == LaunchPhase.Running) c.onSurface else c.onPrimary, motion(Motion.content()))
    val glow by animateFloatAsState(if (hovering && enabled) 0.08f else 0f, Motion.hover())
    val pulse = if (motion && phase is LaunchPhase.Starting) {
        rememberInfiniteTransition(label = "pulse").animateFloat(1f, 0.45f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "a").value
    } else 1f
    val iconIn = scaleIn(motion(Motion.content()), 0.6f) + fadeIn(Motion.content())
    val description = when (phase) {
        LaunchPhase.Ready -> "Play ${version.title}"
        is LaunchPhase.Starting -> "${version.title}: ${phase.step}" + (phase.progress?.let { " ${(it * 100).toInt()} percent" } ?: "")
        LaunchPhase.Running -> "Stop Minecraft"
    }
    Box(
        Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .alpha(if (enabled || phase is LaunchPhase.Starting) 1f else 0.5f)
            .hoverable(interaction)
            .vxPressable({ if (phase == LaunchPhase.Running) game.stop() else flow.play(version.id) }, scale = 0.98f, enabled = enabled, interaction = interaction)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        LaunchBackground(phase, Modifier.matchParentSize())
        Box(Modifier.matchParentSize().clip(CircleShape).background(Color.White.copy(alpha = glow)))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AnimatedContent(
                targetState = when (phase) { LaunchPhase.Ready -> 0; is LaunchPhase.Starting -> 1; LaunchPhase.Running -> 2 },
                transitionSpec = { iconIn togetherWith fadeOut(Motion.content()) },
            ) { icon ->
                Icon(
                    when (icon) { 0 -> Icons.Filled.PlayArrow; 1 -> Icons.Filled.HourglassTop; else -> Icons.Filled.Stop },
                    null, tint = fg, modifier = Modifier.size(18.dp).graphicsLayer { alpha = pulse },
                )
            }
            Text(
                when (phase) { LaunchPhase.Ready -> "Play"; is LaunchPhase.Starting -> phase.step; LaunchPhase.Running -> "Stop Minecraft" },
                style = VXType.button, color = fg,
            )
            if (phase is LaunchPhase.Starting && phase.progress != null) {
                Text("${(phase.progress * 100).toInt()}%", style = VXType.button.copy(fontFeatureSettings = "tnum"), color = fg.copy(alpha = 0.8f))
            }
        }
    }
}

@Composable
private fun LaunchBackground(phase: LaunchPhase, modifier: Modifier) {
    val c = VX.colors
    when (phase) {
        LaunchPhase.Ready -> Box(modifier.background(c.primary, CircleShape))
        LaunchPhase.Running -> Box(modifier.background(c.surfaceHigh, CircleShape).border(1.dp, c.outline, CircleShape))
        is LaunchPhase.Starting -> {
            val progress = phase.progress
            if (progress != null) {
                val p by animateFloatAsState(progress.toFloat(), Motion.progress())
                // The counted part fills from the left over a dimmer track.
                Box(modifier.clip(CircleShape).background(c.primary.copy(alpha = 0.45f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(p.coerceIn(0.08f, 1f)).background(c.primary, CircleShape))
                }
            } else {
                Box(modifier.clip(CircleShape).background(c.primary.copy(alpha = 0.8f)).shimmering())
            }
        }
    }
}

/**
 * The round Play button of an installed version's row: a play icon, a small spinner while that
 * version starts, and a stop icon while it runs.
 */
@Composable
fun RowLaunchButton(version: InstalledVersion, game: GameModel, flow: LaunchFlow) {
    val c = VX.colors
    val motion = motionEnabled
    val phase = LaunchPhase.of(version.id, game)
    val interaction = remember { MutableInteractionSource() }
    val hovering by interaction.collectIsHoveredAsState()
    val grow by animateFloatAsState(if (hovering && motion) 1.06f else 1f, Motion.hover())
    val enabled = if (phase == LaunchPhase.Ready) !game.gameActive else phase == LaunchPhase.Running
    val fill by animateColorAsState(if (phase == LaunchPhase.Running) c.surfaceHighest else c.secondaryContainer, Motion.content())
    Box(
        Modifier.size(44.dp)
            .alpha(if (phase == LaunchPhase.Ready && game.gameActive) 0.45f else 1f)
            .graphicsLayer { scaleX = grow; scaleY = grow }
            .vxHover(CircleShape, interaction = interaction)
            .clip(CircleShape).background(fill)
            .vxPressable({ if (phase == LaunchPhase.Running) game.stop() else flow.play(version.id) }, scale = 0.9f, enabled = enabled, interaction = interaction)
            .semantics { contentDescription = if (phase == LaunchPhase.Running) "Stop Minecraft" else "Play ${version.title}" },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(phase::class, transitionSpec = { fadeIn(Motion.content()) togetherWith fadeOut(Motion.content()) }) { kind ->
            when (kind) {
                LaunchPhase.Starting::class -> CircularProgressIndicator(color = c.primary, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                else -> Icon(if (kind == LaunchPhase.Running::class) Icons.Filled.Stop else Icons.Filled.PlayArrow, null, tint = c.primary, modifier = Modifier.size(22.dp))
            }
        }
    }
}

