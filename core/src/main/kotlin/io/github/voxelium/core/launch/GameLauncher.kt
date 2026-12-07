/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Ported from Voxelium for Mac, Sources/LauncherCore/Launch/GameLauncher.swift. Windows needs no GL
 * layer: Mojang's LWJGL runs on the graphics driver's own OpenGL, so there is no renderer choice
 * and FML's early loading window stays on.
 */

package io.github.voxelium.core.launch

import io.github.voxelium.core.download.HttpTransport
import io.github.voxelium.core.download.OkHttpTransport
import io.github.voxelium.core.logging.Logger
import io.github.voxelium.core.manifest.RulePlatform
import io.github.voxelium.core.manifest.VersionInfo
import io.github.voxelium.core.paths.AppPaths
import io.github.voxelium.core.runtime.JavaDownloadException
import io.github.voxelium.core.runtime.JavaDownloads
import io.github.voxelium.core.runtime.JavaInstaller
import io.github.voxelium.core.runtime.JavaPackage
import io.github.voxelium.core.runtime.JavaRuntime
import io.github.voxelium.core.runtime.RuntimeCatalog
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Everything between "Play" and a running game: resolve the version, check its files, pick (or install) Java, plan and build the command, start it. */
class GameLauncher(
    val paths: AppPaths,
    val platform: RulePlatform = RulePlatform.DEFAULT,
    private val javaDownloads: JavaDownloads = JavaDownloads(),
    private val transport: HttpTransport = OkHttpTransport(),
    private val log: Logger = Logger.shared,
    launcherVersion: String = "0.1.0"
) {
    val planner = LaunchPlanner(paths, platform, launcherVersion = launcherVersion)

    data class Prepared(
        val version: ResolvedVersion,
        val plan: LaunchPlan,
        val java: JavaRuntime,
        val command: GameCommand,
        /** The token and anything else to hide when the command is shown. */
        val secrets: List<String>
    )

    sealed class Event {
        data class Status(val text: String) : Event()
        data class InstallingJava(val pkg: JavaPackage) : Event()
        /** A step that can be counted (the mod loader's first-launch set-up). */
        data class Progress(val completed: Int, val total: Int) : Event()
    }

    /** An installed runtime of exactly that major, or a freshly installed one. */
    suspend fun java(major: Int, installIfMissing: Boolean, onEvent: ((Event) -> Unit)? = null): JavaRuntime {
        val catalog = RuntimeCatalog(paths.runtimesDir)
        catalog.discover().firstOrNull { it.majorVersion == major }?.let { return it }
        if (!installIfMissing) throw JavaDownloadException.NotFound(major)
        onEvent?.invoke(Event.Status("Finding Java $major…"))
        val pkg = javaDownloads.latest(major)
        onEvent?.invoke(Event.InstallingJava(pkg))
        JavaInstaller(paths.runtimesDir, transport, log).install(pkg)
        return catalog.discover().firstOrNull { it.majorVersion == major } ?: throw JavaDownloadException.NotFound(major)
    }

    suspend fun prepare(
        versionId: String,
        identity: LaunchIdentity,
        maxMemoryMB: Int,
        resolution: LaunchPlanner.Resolution? = null,
        installJava: Boolean = true,
        setUpLoader: Boolean = true,
        userJvm: List<String> = emptyList(),
        onEvent: ((Event) -> Unit)? = null
    ): Prepared {
        val resolved = VersionResolver(paths).resolve(versionId)
        // Modded versions keep their mods, packs and saves in their own folder; vanilla versions share the game folder.
        val gameDir = if (resolved.isModded) paths.instanceDir(versionId) else paths.gameDir
        val files = GameFilePlanner(paths, platform)
        // Forge and NeoForge (1.17+) put their patched client on the classpath themselves.
        val loaderPlan = ForgeLaunch.processorPlan(resolved, paths)
        val plan = planner.plan(resolved.info, identity, resolution, gameDirectory = gameDir, includeClientJar = loaderPlan == null)
        val java = java(javaMajor(resolved.info), installJava, onEvent)

        // Pre-1.19 versions: unpack the natives jars for -Djava.library.path.
        val natives = files.legacyNatives(resolved.info)
        if (natives.isNotEmpty()) {
            onEvent?.invoke(Event.Status("Preparing the game's native libraries…"))
            NativesExtractor(paths).extract(resolved.info.id, natives)
        }
        // Forge/NeoForge: their installer processors run once, before the first launch.
        if (loaderPlan != null && setUpLoader && !ForgeInstaller.processorsDone(loaderPlan)) {
            onEvent?.invoke(Event.Status("Setting up the mod loader (first launch only)…"))
            val setupLog = File(paths.logsDir, "loader-setup-$versionId.log")
            ForgeProcessors.run(loaderPlan, java, setupLog) { i, n, name ->
                onEvent?.invoke(Event.Status("Setting up the mod loader: step $i of $n ($name)…"))
                onEvent?.invoke(Event.Progress(i - 1, n))
            }
        }
        val command = GameCommandBuilder.command(
            plan, java, gameDir, maxMemoryMB, userJvm,
            argFile = File(paths.versionDir(versionId), "voxelium-jvm-args.txt")
        )
        return Prepared(resolved, plan, java, command, secrets = listOf(identity.accessToken))
    }

    /** Starts the prepared game, logging to `logs\game-<version>-<time>.log`. */
    fun start(prepared: Prepared, onLine: ((String) -> Unit)? = null): GameProcess {
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HHmmss"))
        val gameLog = File(paths.logsDir, "game-${prepared.version.info.id}-$stamp.log")
        log.info("launch", "Starting ${prepared.version.info.id} on Java ${prepared.java.javaVersion}: ${prepared.command.redacted(prepared.secrets)}")
        return GameProcess(prepared.command, gameLog, prepared.secrets).also { it.start(onLine) }
    }

    companion object {
        /** The Java major to use for a version: the launcher's own runtime that covers what the version asks for (16 → 17). */
        fun javaMajor(version: VersionInfo): Int {
            val need = GameRuntime.javaMajor(version)
            return GameRuntime.java(need) ?: need
        }
    }
}
