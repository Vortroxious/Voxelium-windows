/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac: Design/Toast.swift (toasts), Design/Skeleton.swift (loading rows with
 * a shimmer) and the stagger and shake of Design/Motion.swift.
 */

package io.github.voxelium.windows.ui.design

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.voxelium.windows.model.ToastCenter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// MARK: Toasts

/** Where toasts appear: at the bottom of the window's content, 18 dp up. */
@Composable
fun BoxScope.ToastHost(toasts: ToastCenter) {
    val motion = motionEnabled
    val exit = fadeOut(motion(Motion.content<Float>()))
    AnimatedContent(
        targetState = toasts.current,
        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp),
        contentKey = { it?.id },
        transitionSpec = {
            val enter = if (motion) slideInVertically(Motion.toast()) { it } + scaleIn(Motion.toast(), initialScale = 0.92f) + fadeIn(Motion.content())
            else fadeIn(Motion.reduced())
            (enter togetherWith exit)
        },
    ) { toast ->
        if (toast != null) ToastView(toast) { toasts.dismiss(toast) }
    }
}

@Composable
private fun ToastView(toast: ToastCenter.Toast, dismiss: () -> Unit) {
    val c = VX.colors
    val interaction = remember { MutableInteractionSource() }
    val hovering by interaction.collectIsHoveredAsState()
    val hover by rememberUpdatedState(hovering)
    var remaining by remember(toast.id) { mutableFloatStateOf(1f) }
    LaunchedEffect(toast.id) {
        val step = 50L
        val total = ToastCenter.DURATION_MILLIS.toFloat()
        while (remaining > 0f) {
            delay(step)
            if (!hover) remaining = (remaining - step / total).coerceAtLeast(0f)
        }
        dismiss()
    }
    Box(
        Modifier.widthIn(max = 460.dp)
            .shadow(12.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = 0.25f))
            .background(c.surfaceHigh.copy(alpha = 0.97f), CircleShape)
            .border(1.dp, c.outline, CircleShape)
            .hoverable(interaction),
    ) {
        Row(
            Modifier.padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Filled.CheckCircle, null, tint = c.primary, modifier = Modifier.size(18.dp))
            Text(toast.text, style = VXType.bodyStrong, color = c.onSurface, maxLines = 2, modifier = Modifier.weight(1f, fill = false))
            Box(Modifier.size(22.dp).vxPressable(dismiss), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Close, "Close", tint = c.onSurfaceVariant, modifier = Modifier.size(13.dp))
            }
        }
        // The time left: a thin bar along the bottom edge, still while the pointer is on it.
        Box(Modifier.matchParentSize().padding(horizontal = 18.dp).padding(bottom = 1.dp), contentAlignment = Alignment.BottomStart) {
            Box(Modifier.fillMaxWidth(remaining).height(2.dp).background(c.primary.copy(alpha = 0.7f), CircleShape))
        }
    }
}

// MARK: Skeletons

/** A grey placeholder block. */
@Composable
fun SkeletonBlock(width: Dp? = null, height: Dp = 12.dp, corner: Dp = 4.dp) {
    val c = VX.colors
    Box(
        (if (width != null) Modifier.width(width) else Modifier.fillMaxWidth()).height(height)
            .background(c.onSurfaceVariant.copy(alpha = 0.18f), RoundedCornerShape(corner)),
    )
}

/** Sweeps a highlight across the placeholders (still when motion is off), over 1.3 s. */
fun Modifier.shimmering(): Modifier = composed {
    if (!motionEnabled) return@composed this
    val phase by rememberInfiniteTransition(label = "shimmer").animateFloat(
        -1f, 1f, infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart), label = "phase",
    )
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val band = size.width * 0.6f
            val x = phase * size.width * 1.6f
            drawRect(
                Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.35f), Color.Transparent), startX = x, endX = x + band),
                topLeft = Offset(x, 0f), size = androidx.compose.ui.geometry.Size(band, size.height),
                blendMode = BlendMode.SrcAtop,
            )
        }
}

/** Stands in for a version row: name, release date, Install button. */
@Composable
fun VersionRowSkeleton(index: Int) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).shimmering(), verticalAlignment = Alignment.CenterVertically) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SkeletonBlock(listOf(64, 52, 72, 58)[index % 4].dp, 16.dp)
            SkeletonBlock(96.dp, 10.dp)
        }
        Spacer(Modifier.weight(1f))
        SkeletonBlock(68.dp, 30.dp, VX.Radius.extraSmall + 2.dp)
    }
}

/** Stands in for a search result: icon, title, two lines of description, stats. */
@Composable
fun SearchHitSkeleton(index: Int) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp).shimmering(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SkeletonBlock(44.dp, 44.dp, VX.Radius.small)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SkeletonBlock(listOf(140, 110, 170, 125)[index % 4].dp, 15.dp)
            SkeletonBlock(null, 10.dp)
            SkeletonBlock(listOf(180, 150, 200, 120)[index % 4].dp, 10.dp)
            SkeletonBlock(110.dp, 9.dp)
        }
    }
}

// MARK: Stagger and shake

/** When each load (by key) first showed a row, so rows that scroll in later skip the stagger. */
private object AppearClock {
    private val started = HashMap<Any, Long>()
    /** Rows that appear this long after their load's first row show at once. */
    private const val WINDOW_MILLIS = 600L

    fun isFirstLoad(key: Any): Boolean {
        val now = System.currentTimeMillis()
        if (started.size > 200) started.clear()
        val start = started[key] ?: run { started[key] = now; return true }
        return now - start < WINDOW_MILLIS
    }
}

/**
 * Rows first appear one after another, 40 ms apart, rising 6 dp. [key] names the load: a new
 * key (new search, new folder) plays it again; rows that scroll into view later just appear.
 */
fun Modifier.vxAppear(index: Int, key: Any): Modifier = composed {
    val motion = motionEnabled
    val progress = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(key) {
        if (!motion) { progress.snapTo(1f); return@LaunchedEffect }
        if (AppearClock.isFirstLoad(key)) {
            progress.snapTo(0f)
            delay(Motion.staggerMillis(index).toLong())
            progress.animateTo(1f, Motion.content())
        } else progress.snapTo(1f)
    }
    graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 6.dp.toPx()
    }
}

/** One shake each time [trigger] changes (−6, 6, −3, 3, 0 dp, 70 ms each): a failure. With motion off it flashes red instead. */
fun Modifier.vxShake(trigger: Any?): Modifier = composed {
    val motion = motionEnabled
    val c = VX.colors
    val x = remember { Animatable(0f) }
    val flash = remember { Animatable(0f) }
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(trigger) {
        if (first[0]) { first[0] = false; return@LaunchedEffect }
        if (motion) {
            for (v in listOf(-6f, 6f, -3f, 3f, 0f)) x.animateTo(v, tween(70, easing = LinearEasing))
        } else {
            flash.snapTo(0.25f)
            launch { flash.animateTo(0f, tween(500)) }
        }
    }
    graphicsLayer { translationX = x.value.dp.toPx() }
        .drawWithContent {
            drawContent()
            if (flash.value > 0f) drawRoundRect(c.error.copy(alpha = flash.value), cornerRadius = androidx.compose.ui.geometry.CornerRadius(VX.Radius.medium.toPx()))
        }
}

/** Where each page of search results started, so "Load more" staggers in from its first new row. */
class PagedAppear {
    private var search = java.util.UUID.randomUUID().toString()
    private val starts = mutableListOf(0)

    /** A new search: everything staggers in again. */
    fun reset() { search = java.util.UUID.randomUUID().toString(); starts.clear(); starts.add(0) }

    /** A page added after [count] rows. */
    fun append(count: Int) { if (starts.last() != count) starts.add(count) }

    /** The stagger index and load key of row [i]. */
    fun slot(i: Int): Pair<Int, String> {
        val start = starts.lastOrNull { it <= i } ?: 0
        return (i - start) to "$search-$start"
    }
}

fun Modifier.vxAppear(i: Int, paging: PagedAppear): Modifier {
    val (index, key) = paging.slot(i)
    return vxAppear(index, key)
}

