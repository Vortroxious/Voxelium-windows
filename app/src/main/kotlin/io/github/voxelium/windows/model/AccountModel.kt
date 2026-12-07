/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/Accounts/AccountModel.swift). Windows has no
 * ASWebAuthenticationSession: the Microsoft page opens in the default browser, which ends on a
 * blank login.live.com page whose address holds the sign-in code; the player pastes that address.
 */

package io.github.voxelium.windows.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.voxelium.core.accounts.AccountStore
import io.github.voxelium.core.accounts.AuthException
import io.github.voxelium.core.accounts.MicrosoftAccount
import io.github.voxelium.core.accounts.MicrosoftAuth
import io.github.voxelium.core.accounts.SecretStore
import io.github.voxelium.core.launch.LaunchIdentity
import io.github.voxelium.core.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

/** The Microsoft account the player signed in with (tokens only in the DPAPI-encrypted store). There are no offline accounts. */
class AccountModel(private val scope: CoroutineScope) {
    sealed class SignIn {
        data object Idle : SignIn()
        /** Device code flow: a code to enter at microsoft.com/link. */
        data class WaitingForCode(val code: MicrosoftAuth.DeviceCode) : SignIn()
        /** Live web sign-in: the browser is open; paste the address it ends on. */
        data object WaitingForAddress : SignIn()
        data class Working(val text: String) : SignIn()
        data class Failed(val message: String) : SignIn()
    }

    var account by mutableStateOf<MicrosoftAccount?>(null); private set
    var signIn by mutableStateOf<SignIn>(SignIn.Idle); private set

    /** Your own Azure app (client) ID, if one was bundled at build time; then sign-in uses the device code flow. */
    val clientId: String? = AccountModel::class.java.getResource("/microsoft-client-id.txt")?.readText()?.trim()?.ifEmpty { null }

    private var store: AccountStore? = null
    private val log = Logger.shared
    private var job: Job? = null

    /** Opens the store in the data folder's config folder (called once the folder is ready). */
    fun start(secrets: SecretStore) {
        if (store != null) return
        val s = AccountStore(secrets, clientId = clientId)
        store = s
        account = s.load()
    }

    fun startSignIn(openBrowser: (String) -> Unit) {
        val s = store ?: return
        val auth = s.auth
        job?.cancel()
        if (clientId == null) {
            log.info("account", "Microsoft sign-in started (login.live.com web sign-in in the browser)")
            openBrowser(MicrosoftAuth.LIVE_AUTHORIZE_URL)
            signIn = SignIn.WaitingForAddress
            return
        }
        job = scope.launch {
            try {
                signIn = SignIn.Working("Contacting Microsoft…")
                val code = auth.requestDeviceCode()
                signIn = SignIn.WaitingForCode(code)
                finish(auth, auth.pollForTokens(code))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(e)
            }
        }
    }

    /** The address the browser ended on (`…/oauth20_desktop.srf?code=…`). */
    fun submitAddress(address: String) {
        val s = store ?: return
        val auth = s.auth
        val code = MicrosoftAuth.liveCode(address.trim()).getOrElse { e ->
            if (e is AuthException.Declined) { log.info("account", "Microsoft sign-in declined"); signIn = SignIn.Idle; return }
            signIn = SignIn.Failed(
                if (!address.contains("code=")) "That address has no sign-in code. Copy the whole address of the blank page Microsoft shows after you sign in."
                else e.message ?: e.toString()
            )
            return
        }
        job?.cancel()
        job = scope.launch {
            try {
                signIn = SignIn.Working("Signing in to Microsoft…")
                finish(auth, auth.redeemLiveCode(code))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(e)
            }
        }
    }

    private suspend fun finish(auth: MicrosoftAuth, ms: MicrosoftAuth.MicrosoftTokens) {
        signIn = SignIn.Working("Signing in to Xbox Live and Minecraft…")
        val acc = auth.minecraftAccount(ms)
        store?.save(acc)
        account = acc
        signIn = SignIn.Idle
        log.info("account", "Signed in to Microsoft as ${acc.username}")
    }

    private fun fail(e: Exception) {
        signIn = SignIn.Failed(if (LauncherModel.looksOffline(e)) "No internet connection. Please turn on your internet and try again." else e.message ?: e.toString())
        log.error("account", "Microsoft sign-in failed: $e")
    }

    fun cancelSignIn() {
        job?.cancel()
        job = null
        if (signIn != SignIn.Idle) log.info("account", "Microsoft sign-in cancelled")
        signIn = SignIn.Idle
    }

    fun signOut() {
        store?.delete()
        account = null
        log.info("account", "Signed out of Microsoft")
    }

    /** A launch identity with a valid Minecraft token (refreshed when near expiry). */
    suspend fun launchIdentity(): LaunchIdentity {
        val s = store ?: throw AuthException.SignInAgain
        val (identity, acc) = s.launchIdentity()
        if (acc != account) {
            account = acc
            log.info("account", "Refreshed the Minecraft token for ${acc.username}")
        }
        return identity
    }
}
