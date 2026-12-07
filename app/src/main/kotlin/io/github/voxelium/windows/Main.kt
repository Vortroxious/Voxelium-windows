/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.voxelium.windows

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import io.github.voxelium.windows.platform.UiPrefs
import io.github.voxelium.windows.platform.WindowsSystem
import io.github.voxelium.windows.ui.AppTab
import io.github.voxelium.windows.ui.AppModels
import io.github.voxelium.windows.ui.LocalApp
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import io.github.voxelium.windows.ui.Shell
import io.github.voxelium.windows.ui.design.Accent
import io.github.voxelium.windows.ui.design.LocalMotionEnabled
import io.github.voxelium.windows.ui.design.VXColors
import io.github.voxelium.windows.ui.design.VoxeliumTheme
import java.awt.Dimension

private val isMac = System.getProperty("os.name").startsWith("Mac")

fun main() {
    if (isMac) {
        // Development on a Mac: draw under a transparent title bar, like the Mac app.
        System.setProperty("apple.awt.application.name", "Voxelium")
        // Follow the Mac's light or dark mode, so the title bar matches the app when checking the UI.
        // VXW_UI_APPEARANCE=light|dark picks one for side-by-side screenshots.
        System.setProperty(
            "apple.awt.application.appearance",
            // (The Mac's title bar over this window stays light either way; Windows draws its own.)
            if (System.getenv("VXW_UI_APPEARANCE") == "light") "NSAppearanceNameAqua" else "system",
        )
    }
    application {
        // VXW_UI_WINDOW=900x598 sizes the window like the Mac app's for side-by-side screenshots.
        val size = System.getenv("VXW_UI_WINDOW")?.split("x")?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 2 }
        val state = rememberWindowState(size = if (size != null) DpSize(size[0].dp, size[1].dp) else DpSize(1100.dp, 760.dp))
        // The page to open on: Play, or (for checking the UI) the one named by VXW_UI_TAB.
        var tab by remember {
            mutableStateOf(AppTab.entries.firstOrNull { it.name.equals(System.getenv("VXW_UI_TAB"), ignoreCase = true) } ?: AppTab.Play)
        }
        val scope = rememberCoroutineScope()
        val app = remember { AppModels(scope).also { it.start() } }
        val accent = app.appearance.accent
        val animations = app.appearance.animations
        Window(
            onCloseRequest = ::exitApplication,
            title = "Voxelium",
            state = state,
            icon = painterResource("icons/voxelium-256.png"),
            onPreviewKeyEvent = { e ->
                // Ctrl+1–4 (⌘ on a Mac) change page, like the Mac's Go menu.
                val command = if (isMac) e.isMetaPressed else e.isCtrlPressed
                if (e.type == KeyEventType.KeyDown && command) {
                    val target = when (e.key) {
                        Key.One -> AppTab.Play
                        Key.Two -> AppTab.Install
                        Key.Three -> AppTab.Accounts
                        Key.Four -> AppTab.Settings
                        else -> null
                    }
                    when {
                        target != null -> { tab = target; true }
                        // The Mac's View → Refresh (⌘R): versions on disk and the version list.
                        e.key == Key.R -> {
                            app.launcher.refreshInstalled()
                            scope.launch { app.launcher.loadManifest() }
                            true
                        }
                        // Game → Stop Minecraft (⌘.).
                        e.key == Key.Period && app.game.gameActive -> { app.game.stop(); true }
                        else -> false
                    }
                } else false
            },
        ) {
            val dark = when (System.getenv("VXW_UI_APPEARANCE")) { "light" -> false; "dark" -> true; else -> isSystemInDarkTheme() }
            val colors = remember(dark, accent) { VXColors.of(dark, accent) }
            LaunchedEffect(Unit) {
                window.minimumSize = Dimension(760, 560)
                if (isMac) {
                    window.rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
                }
            }
            LaunchedEffect(colors) {
                WindowsSystem.styleTitleBar(
                    window, dark,
                    captionRgb = colors.titleBar.toArgb().toLong() and 0xFFFFFF,
                    textRgb = colors.onSurface.toArgb().toLong() and 0xFFFFFF,
                )
            }
            CompositionLocalProvider(LocalMotionEnabled provides (animations && WindowsSystem.animationEffectsOn())) {
                VoxeliumTheme(colors) {
                    CompositionLocalProvider(LocalApp provides app) {
                        Shell(tab, onSelect = { tab = it })
                    }
                }
            }
        }
    }
}
