/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/Design/Motion.swift): the same motion tokens,
 * hover, press and stagger. SwiftUI's springs are given as Compose springs with the same
 * response (stiffness = (2π / response)²) and damping.
 */

package io.github.voxelium.windows.ui.design

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import kotlin.math.PI
import kotlin.math.min

object Motion {
    /** SwiftUI's `.smooth` and `.snappy` ease: quick start, long settle. */
    private val smoothEase = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)
    private val snappyEase = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    private val easeInOut = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

    private fun stiffness(response: Double) = ((2 * PI / response) * (2 * PI / response)).toFloat()

    /** Hover and press feedback (.snappy 0.18 s). */
    fun <T> hover(): FiniteAnimationSpec<T> = tween(180, easing = snappyEase)
    /** Content that changes in place (.smooth 0.25 s). */
    fun <T> content(): FiniteAnimationSpec<T> = tween(250, easing = smoothEase)
    /** Switching sidebar pages (.smooth 0.2 s). */
    fun <T> page(): FiniteAnimationSpec<T> = tween(200, easing = smoothEase)
    /** Layout changes (.spring response 0.45, damping 0.85). */
    fun <T> layout(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.85f, stiffness = stiffness(0.45))
    /** Progress bars and fills (.linear 0.25 s). */
    fun <T> progress(): FiniteAnimationSpec<T> = tween(250, easing = LinearEasing)
    /** Toasts arriving (.bouncy 0.35 s). */
    fun <T> toast(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.7f, stiffness = stiffness(0.35))
    /** What replaces every animation when motion is off: a short fade only. */
    fun <T> reduced(): FiniteAnimationSpec<T> = tween(150, easing = easeInOut)

    /** The delay of the `index`th row of a list as it first appears: 40 ms apart, at most 0.4 s. */
    fun staggerMillis(index: Int): Int = min(index.coerceAtLeast(0), 10) * 40
}

/** `true` when views may move (scale, slide, zoom, shimmer): the Animations switch is on and
 *  Windows' "Animation effects" is on. Colour and opacity changes happen either way. */
val LocalMotionEnabled = staticCompositionLocalOf { true }

val motionEnabled: Boolean
    @Composable @ReadOnlyComposable get() = LocalMotionEnabled.current

/** `spec` when motion is on, otherwise the short fade. */
@Composable
@ReadOnlyComposable
fun <T> motion(spec: FiniteAnimationSpec<T>): FiniteAnimationSpec<T> = if (LocalMotionEnabled.current) spec else Motion.reduced()
