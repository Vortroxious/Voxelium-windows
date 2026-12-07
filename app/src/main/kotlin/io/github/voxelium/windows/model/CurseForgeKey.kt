/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/Browse/CurseForgeBrowseView.swift, CurseForgeKey).
 * CurseForge API keys, never logged: Voxelium's own (a resource added by release builds from
 * the git-ignored Config/curseforge.key), else one the player entered, kept in the
 * DPAPI-encrypted secrets file in place of the Keychain.
 */

package io.github.voxelium.windows.model

import io.github.voxelium.core.accounts.SecretStore

object CurseForgeKey {
    private const val NAME = "curseforge.apiKey"

    /** Voxelium's key, in release builds. */
    val builtIn: String? by lazy {
        CurseForgeKey::class.java.getResource("/curseforge-key.txt")?.readText()?.trim()?.ifEmpty { null }
    }

    /** The player's own key. */
    fun value(store: SecretStore?): String? = store?.get(NAME)?.ifEmpty { null }
    fun save(store: SecretStore?, key: String) { (store ?: error("The data folder is not ready.")).put(NAME, key) }
    fun delete(store: SecretStore?) { store?.remove(NAME) }
}
