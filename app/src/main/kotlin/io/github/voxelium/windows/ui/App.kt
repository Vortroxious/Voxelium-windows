/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * The Mac app's environment objects (LauncherModel, MinecraftLauncher, AccountModel,
 * ToastCenter) as one holder that every page reads from `LocalApp`.
 */

package io.github.voxelium.windows.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.voxelium.core.logging.Logger
import io.github.voxelium.windows.platform.UiPrefs
import io.github.voxelium.windows.ui.design.Accent
import io.github.voxelium.windows.model.AccountModel
import io.github.voxelium.windows.model.GameModel
import io.github.voxelium.windows.model.LaunchFlow
import io.github.voxelium.windows.model.LauncherModel
import io.github.voxelium.windows.model.UpdateModel
import io.github.voxelium.windows.model.ToastCenter
import io.github.voxelium.core.accounts.SecretStore
import kotlinx.coroutines.CoroutineScope

class AppModels(scope: CoroutineScope) {
    val launcher = LauncherModel(scope)
    val accounts = AccountModel(scope)
    val game = GameModel(scope)
    val toasts = ToastCenter()
    val flow = LaunchFlow(scope, launcher, game, accounts)
    val appearance = AppearanceModel()
    val updates = UpdateModel(scope)
    /** Account tokens and the player's CurseForge key: one DPAPI-encrypted file. */
    var secrets: SecretStore? = null; private set

    fun start() {
        launcher.onNotice = { toasts.show(it) }
        launcher.start()
        launcher.paths?.let {
            val store = SecretStore.forThisComputer(it.configDir)
            secrets = store
            accounts.start(store)
        }
        updates.checkIfDue()
    }
}

/** The accent colour and the Animations switch (the Mac keeps them in UserDefaults). */
class AppearanceModel {
    var accent by mutableStateOf(Accent.named(UiPrefs.accent)); private set
    var animations by mutableStateOf(UiPrefs.animations); private set
    /** The Appearance sheet is held by the shell, so it stays open while every page redraws in the new colour. */
    var showPicker by mutableStateOf(false)

    fun choose(a: Accent) {
        accent = a
        UiPrefs.accent = a.id
        Logger.shared.info("ui", "Accent colour: ${a.name}")
    }

    fun changeAnimations(on: Boolean) {
        animations = on
        UiPrefs.animations = on
    }
}

val LocalApp = staticCompositionLocalOf<AppModels> { error("No AppModels") }
