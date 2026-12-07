/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/UpdateModel.swift), itself from Voxelium for iOS.
 * The Mac has no release channel; Windows has its own repository, Vortroxious/Voxelium-windows,
 * so the update check never offers an iOS or Android release.
 */

package io.github.voxelium.windows.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.voxelium.core.launch.UpdateCheck
import io.github.voxelium.core.logging.Logger
import io.github.voxelium.windows.platform.UiPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Launcher update checks against the Windows releases on GitHub. Nothing is downloaded or installed by itself. */
class UpdateModel(private val scope: CoroutineScope, private val check: UpdateCheck = UpdateCheck(repository = REPOSITORY)) {
    sealed class Status {
        data object Idle : Status()
        data object Checking : Status()
        data class UpToDate(val latest: String) : Status()
        data class Available(val release: UpdateCheck.Release) : Status()
        data class Failed(val reason: String) : Status()
    }

    var status by mutableStateOf<Status>(Status.Idle); private set
    var automatic by mutableStateOf(UiPrefs.updateCheckAutomatic)
        private set
    private var dismissed by mutableStateOf(UiPrefs.updateDismissed)
    private val log = Logger.shared

    fun changeAutomatic(on: Boolean) {
        automatic = on
        UiPrefs.updateCheckAutomatic = on
    }

    /** The release to show on Play: newer, and not dismissed with "Not now". */
    val banner: UpdateCheck.Release?
        get() = (status as? Status.Available)?.release?.takeIf { it.version != dismissed }

    fun dismiss(release: UpdateCheck.Release) {
        dismissed = release.version
        UiPrefs.updateDismissed = release.version
    }

    /** At start: at most once every 24 hours, when automatic checks are on. */
    fun checkIfDue() {
        if (!automatic || status == Status.Checking) return
        if (System.getenv("VXW_UI_UPDATE") == null && System.currentTimeMillis() - UiPrefs.updateLastCheck < DAY_MILLIS) return
        check()
    }

    fun check() {
        if (status == Status.Checking) return
        // Development hook for screenshots: VXW_UI_UPDATE=<version> shows that version as available.
        System.getenv("VXW_UI_UPDATE")?.takeIf { it.isNotBlank() }?.let { v ->
            status = Status.Available(UpdateCheck.Release(tagName = "v$v", htmlUrl = "$REPOSITORY_URL/releases"))
            return
        }
        status = Status.Checking
        val current = AppInfo.version
        scope.launch {
            status = try {
                when (val r = check.check(current)) {
                    is UpdateCheck.Result.UpToDate -> {
                        log.info("update", "Voxelium $current is up to date (latest release ${r.latest})")
                        Status.UpToDate(r.latest)
                    }
                    is UpdateCheck.Result.Available -> {
                        log.info("update", "Voxelium ${r.release.version} is available (running $current)")
                        Status.Available(r.release)
                    }
                }.also { UiPrefs.updateLastCheck = System.currentTimeMillis() }
            } catch (e: Exception) {
                val reason = when {
                    LauncherModel.looksOffline(e) -> "No internet connection."
                    e is UpdateCheck.CheckException.Http && e.status == 404 -> "No Windows release has been published yet."
                    else -> e.message ?: e.toString()
                }
                log.warning("update", "Update check failed: $reason")
                Status.Failed(reason)
            }
        }
    }

    companion object {
        const val REPOSITORY = "Vortroxious/Voxelium-windows"
        const val REPOSITORY_URL = "https://github.com/$REPOSITORY"
        private const val DAY_MILLIS = 24L * 3600 * 1000
    }
}
