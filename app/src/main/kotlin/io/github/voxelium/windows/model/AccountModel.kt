/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/Accounts/AccountModel.swift). Windows has no
 * ASWebAuthenticationSession, so the Microsoft page opens in a sign-in window of Voxelium's own
 * (SignInWindow: Edge or Chrome, watched over DevTools), which catches the `ms-xal-…://?code=…`
 * address Microsoft ends on. A plain browser can't open that address and just keeps loading.
 * Without Edge or Chrome, the default browser opens and the player pastes the address instead.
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
import io.github.voxelium.windows.platform.SignInWindow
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
        /** Live web sign-in in Voxelium's sign-in window; it finishes by itself. */
        data object InWindow : SignIn()
        /** Live web sign-in in the default browser (no Edge or Chrome): paste the address it ends on. */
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
        SignInWindow.deleteOldProfiles()
        val s = AccountStore(secrets, clientId = clientId)
        store = s
        account = s.load()
    }

    fun startSignIn(openBrowser: (String) -> Unit) {
        val s = store ?: return
        val auth = s.auth
        job?.cancel()
        if (clientId == null) {
            val browser = SignInWindow.findBrowser()
            if (browser == null) {
                log.info("account", "Microsoft sign-in started in the default browser (no Edge or Chrome for a sign-in window)")
                openBrowser(MicrosoftAuth.LIVE_AUTHORIZE_URL)
                signIn = SignIn.WaitingForAddress
                return
            }
            job = scope.launch {
                signIn = SignIn.InWindow
                log.info("account", "Microsoft sign-in started in a sign-in window (${browser.name})")
                val outcome = try {
                    SignInWindow(browser, ::isLiveCallback, log = { log.info("account", it) }).run(MicrosoftAuth.LIVE_AUTHORIZE_URL)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log.error("account", "The sign-in window didn't work ($e); opening the default browser instead")
                    openBrowser(MicrosoftAuth.LIVE_AUTHORIZE_URL)
                    signIn = SignIn.WaitingForAddress
                    return@launch
                }
                when (outcome) {
                    is SignInWindow.Outcome.Callback -> redeem(auth, outcome.url)
                    SignInWindow.Outcome.Closed -> {
                        log.info("account", "Microsoft sign-in window closed before signing in")
                        signIn = SignIn.Idle
                    }
                }
            }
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

    /** The address the browser ended on (`ms-xal-…://…?code=…` or `…/oauth20_desktop.srf?code=…`), pasted. */
    fun submitAddress(address: String) {
        val auth = store?.auth ?: return
        job?.cancel()
        job = scope.launch { redeem(auth, address.trim()) }
    }

    /** Turns the callback address into tokens and the Minecraft account. */
    private suspend fun redeem(auth: MicrosoftAuth, address: String) {
        val code = MicrosoftAuth.liveCode(address).getOrElse { e ->
            if (e is AuthException.Declined) { log.info("account", "Microsoft sign-in declined"); signIn = SignIn.Idle; return }
            signIn = SignIn.Failed(
                if (!address.contains("code=")) "That address has no sign-in code. Copy the whole address the browser shows after you sign in."
                else e.message ?: e.toString()
            )
            return
        }
        try {
            signIn = SignIn.Working("Signing in to Microsoft…")
            finish(auth, auth.redeemLiveCode(code))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            fail(e)
        }
    }

    /** Where Microsoft ends the Live sign-in: its `ms-xal-…` scheme, or the desktop page, with a code or an error. */
    private fun isLiveCallback(url: String): Boolean {
        val known = url.startsWith("${MicrosoftAuth.LIVE_CALLBACK_SCHEME}:") || url.startsWith(MicrosoftAuth.LIVE_REDIRECT)
        return known && ("code=" in url || "error=" in url)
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
