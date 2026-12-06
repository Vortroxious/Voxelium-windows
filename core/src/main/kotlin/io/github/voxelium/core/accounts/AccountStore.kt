/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Ported from Voxelium for Mac, Sources/LauncherCore/Accounts/AccountStore.swift.
 */

package io.github.voxelium.core.accounts

import io.github.voxelium.core.launch.LaunchIdentity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.time.Instant

/** The signed-in Microsoft account, kept in the [SecretStore] (tokens never go to plain files or logs). */
class AccountStore(
    private val secrets: SecretStore,
    private val key: String = "microsoft.default",
    /** Your own Azure app ID once Mojang approves it; null = Live web sign-in. */
    val clientId: String? = null
) {
    fun load(): MicrosoftAccount? = secrets.get(key)?.let { decode(it) }

    fun save(account: MicrosoftAccount) = secrets.put(key, encode(account))

    fun delete() = secrets.remove(key)

    /** The flow for a new sign-in. */
    val auth: MicrosoftAuth get() = clientId?.let { MicrosoftAuth(it) } ?: MicrosoftAuth.live()

    /** The flow for an existing account: the client ID it signed in with. */
    fun auth(account: MicrosoftAccount): MicrosoftAuth {
        val id = account.clientId
        return if (id == null || id == MicrosoftAuth.LIVE_CLIENT_ID) MicrosoftAuth.live() else MicrosoftAuth(id)
    }

    /** A launch identity with a current Minecraft token, refreshed and saved when it is near expiry. */
    suspend fun launchIdentity(): Pair<LaunchIdentity, MicrosoftAccount> {
        val account = load() ?: throw AuthException.SignInAgain
        val valid = auth(account).validAccount(account)
        if (valid != account) save(valid)
        return valid.identity to valid
    }

    companion object {
        internal fun encode(a: MicrosoftAccount): String = buildJsonObject {
            put("username", a.username)
            put("uuid", a.uuid)
            put("xuid", a.xuid)
            put("minecraftAccessToken", a.minecraftAccessToken)
            put("minecraftTokenExpiry", a.minecraftTokenExpiry.epochSecond)
            put("microsoftRefreshToken", a.microsoftRefreshToken)
            a.clientId?.let { put("clientId", it) }
        }.toString()

        internal fun decode(text: String): MicrosoftAccount? = runCatching {
            val o: JsonObject = Json.parseToJsonElement(text).jsonObject
            fun s(k: String) = o[k]!!.jsonPrimitive.content
            MicrosoftAccount(
                username = s("username"), uuid = s("uuid"), xuid = s("xuid"),
                minecraftAccessToken = s("minecraftAccessToken"),
                minecraftTokenExpiry = Instant.ofEpochSecond(o["minecraftTokenExpiry"]!!.jsonPrimitive.longOrNull!!),
                microsoftRefreshToken = s("microsoftRefreshToken"),
                clientId = o["clientId"]?.jsonPrimitive?.content
            )
        }.getOrNull()
    }
}
