/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/Play/HeroBackdrop.swift): the picture behind the
 * top of the Play page, made from the player's own game (their newest screenshot, else the icon
 * of the world they played last). Without either it is a quiet accent gradient.
 */

package io.github.voxelium.windows.ui.play

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalWindowInfo
import io.github.voxelium.core.content.ScreenshotFinder
import io.github.voxelium.windows.ui.design.VX
import io.github.voxelium.windows.ui.design.motionEnabled
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Image as SkImage
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface

/** [paused] stops the slow zoom (the game is running: the GPU is the game's). */
@Composable
fun HeroBackdrop(picture: ScreenshotFinder.Found?, paused: Boolean, modifier: Modifier = Modifier) {
    val c = VX.colors
    val motion = motionEnabled
    val focused = LocalWindowInfo.current.isWindowFocused
    var image by remember { mutableStateOf<ImageBitmap?>(null) }
    val shown = remember { Animatable(0f) }
    val zoom = remember { Animatable(1f) }

    LaunchedEffect(picture) {
        val loaded = HeroImages.load(picture)
        if (loaded !== image) {
            shown.snapTo(0f)
            image = loaded
            if (loaded != null) shown.animateTo(1f, tween(600, easing = CubicBezierEasing(0f, 0f, 0.58f, 1f)))
        }
    }
    val zooming = motion && !paused && image != null && focused
    LaunchedEffect(zooming) {
        if (zooming) {
            // Ken Burns: 1.0 → 1.06 over 24 s and back.
            zoom.animateTo(1.06f, infiniteRepeatable(tween(24_000, easing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)), RepeatMode.Reverse))
        } else {
            // Settle back from wherever it is instead of jumping.
            zoom.animateTo(1f, tween(1200, easing = CubicBezierEasing(0f, 0f, 0.58f, 1f)))
        }
    }

    Box(
        modifier.clipToBounds().background(
            Brush.linearGradient(listOf(c.primary.copy(alpha = 0.28f), c.secondaryContainer.copy(alpha = 0.35f), c.background)),
        ),
    ) {
        image?.let { bitmap ->
            Image(
                bitmap, null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    alpha = 0.85f * shown.value
                    scaleX = zoom.value
                    scaleY = zoom.value
                },
            )
        }
        // Darkens toward the page so titles and cards stay easy to read, and ends in the page colour.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to c.background.copy(alpha = 0.35f), 0.55f to c.background.copy(alpha = 0.65f), 1f to c.background),
            ),
        )
    }
}

/** Blurred bitmaps by file and date: made once (off the UI thread), then only scaled. */
private object HeroImages {
    private val cache = HashMap<ScreenshotFinder.Found, ImageBitmap>()

    suspend fun load(picture: ScreenshotFinder.Found?): ImageBitmap? {
        picture ?: return null
        synchronized(cache) { cache[picture] }?.let { return it }
        val made = withContext(Dispatchers.IO) { runCatching { blurred(picture) }.getOrNull() } ?: return null
        synchronized(cache) {
            if (cache.size > 8) cache.clear()
            cache[picture] = made
        }
        return made
    }

    /** The picture at most 1280 px wide (a 64 px world icon is first smoothed up to 512), blurred so it reads as colour and light. */
    private fun blurred(picture: ScreenshotFinder.Found): ImageBitmap? {
        val source = SkImage.makeFromEncoded(picture.file.readBytes())
        if (source.width <= 0) return null
        val icon = picture.kind == ScreenshotFinder.Kind.WORLD_ICON
        val target = if (icon) 512f else minOf(1280f, source.width.toFloat())
        val scale = target / source.width
        val w = (source.width * scale).toInt().coerceAtLeast(1)
        val h = (source.height * scale).toInt().coerceAtLeast(1)
        val radius = if (icon) 28f else 16f
        val surface = Surface.makeRasterN32Premul(w, h)
        val paint = Paint().apply { imageFilter = ImageFilter.makeBlur(radius, radius, FilterTileMode.CLAMP) }
        surface.canvas.drawImageRect(source, Rect.makeWH(source.width.toFloat(), source.height.toFloat()), Rect.makeWH(w.toFloat(), h.toFloat()), SamplingMode.LINEAR, paint, true)
        return surface.makeImageSnapshot().toComposeImageBitmap()
    }
}
