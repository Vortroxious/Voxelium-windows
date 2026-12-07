/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/Play/MinecraftLauncher.swift and LaunchFlow.swift).
 */

package io.github.voxelium.windows.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.voxelium.core.content.ModCheck
import io.github.voxelium.core.content.ModProblem
import io.github.voxelium.core.content.ShaderLaunchAdvice
import io.github.voxelium.core.launch.GameLauncher
import io.github.voxelium.core.launch.GameProcess
import io.github.voxelium.core.launch.JvmArguments
import io.github.voxelium.core.logging.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** The game: the same states as the Mac's Play page; the game runs as its own Java process. */
class GameModel(private val scope: CoroutineScope) {
    sealed class State {
        data object Idle : State()
        data class Starting(val message: String) : State()
        data class Running(val message: String) : State()
        data class Finished(val ok: Boolean, val message: String) : State()
    }

    var state by mutableStateOf<State>(State.Idle); private set
    /** The running game's output, newest last (the game-ended sheet shows these lines). */
    val gameLines = mutableStateListOf<String>()
    var lastLogFile by mutableStateOf<File?>(null); private set
    /** The version being started or run (or that ran last), so its Play button shows the state. */
    var activeVersion by mutableStateOf<String?>(null); private set
    /** How far a countable start-up step is (0–1), when there is one. */
    var startProgress by mutableStateOf<Double?>(null); private set
    /** Minecraft reached Running in this launch, so a failure after it is the game's own. */
    var wasRunning = false; private set

    private var game: GameProcess? = null
    private val log = Logger.shared

    val gameActive: Boolean get() = state is State.Starting || state is State.Running

    fun launch(versionId: String, model: LauncherModel, accounts: AccountModel) {
        if (gameActive) return
        val paths = model.paths ?: return
        gameLines.clear()
        activeVersion = versionId
        startProgress = null
        wasRunning = false
        if (accounts.account == null) {
            state = State.Finished(false, "Sign in with your Microsoft account in Accounts to play.")
            return
        }
        state = State.Starting("Checking your Microsoft sign-in…")
        scope.launch {
            val identity = try {
                accounts.launchIdentity()
            } catch (e: Exception) {
                state = State.Finished(false, "Microsoft sign-in: ${e.message ?: e}")
                log.error("launch", "Microsoft token refresh failed: $e")
                return@launch
            }
            val launcher = GameLauncher(paths, launcherVersion = AppInfo.version)
            try {
                state = State.Starting("Preparing $versionId…")
                val prepared = withContext(Dispatchers.IO) {
                    launcher.prepare(
                        versionId, identity, model.settings.maxMemoryMB,
                        userJvm = JvmArguments.forLaunch(model.settings.jvmArgumentsText(versionId))
                    ) { event ->
                        scope.launch {
                            when (event) {
                                is GameLauncher.Event.Status -> state = State.Starting(event.text)
                                is GameLauncher.Event.InstallingJava -> {
                                    startProgress = null
                                    state = State.Starting("Downloading Java ${event.pkg.major} (Temurin)…")
                                }
                                is GameLauncher.Event.Progress -> startProgress = if (event.total > 0) event.completed.toDouble() / event.total else null
                            }
                        }
                    }
                }
                startProgress = null
                state = State.Starting("Starting Minecraft $versionId…")
                val g = launcher.start(prepared) { line -> scope.launch { append(line) } }
                game = g
                lastLogFile = g.logFile
                wasRunning = true
                state = State.Running("Minecraft $versionId is running (Java ${prepared.java.majorVersion}).")
                val status = g.waitForExit()
                game = null
                log.info("launch", "Minecraft $versionId exited with status $status")
                state = if (status == 0) State.Finished(true, "Minecraft $versionId closed.")
                else State.Finished(false, explain(status, g.recentLines))
            } catch (e: Exception) {
                log.error("launch", "Could not start $versionId: $e")
                state = State.Finished(false, if (LauncherModel.looksOffline(e)) "No internet connection. Java and missing game files need it the first time." else e.message ?: e.toString())
            }
        }
    }

    /** Stops the running game. */
    fun stop() { game?.let { g -> scope.launch(Dispatchers.IO) { g.terminate() } } }

    private fun append(line: String) {
        gameLines.add(line)
        if (gameLines.size > GameProcess.TAIL_LINES) gameLines.removeRange(0, gameLines.size - GameProcess.TAIL_LINES)
    }

    companion object {
        /** A short reason for an exit, from the game's last lines. */
        fun explain(status: Int, lines: List<String>): String {
            val hint = lines.lastOrNull { "Exception" in it || "Error" in it || "FATAL" in it }
            return "Minecraft stopped with exit code $status." + (hint?.let { " Last error: ${it.trim().take(240)}" } ?: "")
        }
    }
}

/** Starting a version from any Play button: the mod check, then the shader render-distance check, then the launch. */
class LaunchFlow(private val scope: CoroutineScope, private val model: LauncherModel, private val game: GameModel, private val accounts: AccountModel) {
    var advice by mutableStateOf<ShaderLaunchAdvice?>(null)
    /** What Fabric or Quilt will refuse; set while the warning is up. */
    var modProblems by mutableStateOf<List<ModProblem>?>(null)
    private var pendingId: String? = null

    fun play(id: String) {
        pendingId = id
        val paths = model.paths ?: return checkShaders()
        scope.launch {
            // Reads every mod jar (and the jars nested in them): off the UI thread.
            val problems = withContext(Dispatchers.IO) { ModCheck.problems(id, paths) }
            if (pendingId != id) return@launch
            if (problems.isEmpty()) checkShaders()
            else {
                problems.forEach { model.log.warning("launch", "Mod problem in $id: $it") }
                modProblems = problems
            }
        }
    }

    fun playDespiteMods() {
        val id = pendingId ?: return
        modProblems = null
        model.log.info("launch", "Mod warning for $id: played anyway")
        checkShaders()
    }

    private fun checkShaders() {
        val id = pendingId ?: return
        val found = model.gameDirectory(id)?.let { ShaderLaunchAdvice.check(it) }
        if (found != null) {
            model.log.info("launch", "Shader render-distance warning shown for $id: ${found.shaderPack} at render distance ${found.renderDistance}")
            advice = found
        } else start()
    }

    fun lowerAndPlay() {
        val id = pendingId ?: return
        advice = null
        model.gameDirectory(id)?.let { dir ->
            runCatching { ShaderLaunchAdvice.applySuggestion(dir) }
                .onSuccess { model.log.info("launch", "Render distance lowered to ${ShaderLaunchAdvice.SUGGESTED_RENDER_DISTANCE} for $id (shaders on)") }
                .onFailure { model.log.error("launch", "Could not change options.txt for $id: $it") }
        }
        start()
    }

    fun playAnyway() {
        val id = pendingId ?: return
        model.log.info("launch", "Shader render-distance warning for $id: played anyway at ${advice?.renderDistance ?: 0}")
        advice = null
        start()
    }

    fun cancel() {
        pendingId?.let { model.log.info("launch", "Launch warning for $it: cancelled") }
        pendingId = null
        advice = null
        modProblems = null
    }

    private fun start() {
        val id = pendingId ?: return
        pendingId = null
        model.updateSettings { it.copy(selectedVersion = id) }
        game.launch(id, model, accounts)
    }

    companion object {
        /** The mod warning's text: the first few problems and what to do about them. */
        fun modMessage(problems: List<ModProblem>): String {
            val shown = problems.take(6).map { "• $it" }
            val more = if (problems.size > shown.size) listOf("…and ${problems.size - shown.size} more (Settings → Logs).") else emptyList()
            return (shown + more + listOf("", "The mod loader will stop at start-up. Change the mods under the version's Mods, then play again.")).joinToString("\n")
        }
    }
}

/** Short notes at the bottom of the window ("Fabric 1.21.11 is installed"). Errors are not toasts. */
class ToastCenter {
    data class Toast(val id: Long, val text: String, val error: Boolean = false)

    var current by mutableStateOf<Toast?>(null); private set
    private var next = 0L

    fun show(text: String) {
        Logger.shared.info("ui", "Toast: $text")
        current = Toast(++next, text)
    }

    fun dismiss(toast: Toast) {
        if (current?.id == toast.id) current = null
    }

    companion object {
        /** How long a toast stays while the pointer isn't on it. */
        const val DURATION_MILLIS = 3500L
    }
}
