/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * From Voxelium for Mac (Sources/VoxeliumMac/LauncherModel.swift). App state only: the launcher's
 * logic lives in the core.
 */

package io.github.voxelium.windows.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.voxelium.core.accounts.HttpHeaders
import io.github.voxelium.core.config.LauncherSettings
import io.github.voxelium.core.config.SettingsStore
import io.github.voxelium.core.content.ModpackException
import io.github.voxelium.core.content.ModpackInstaller
import io.github.voxelium.core.content.ModrinthApi
import io.github.voxelium.core.download.DownloadItem
import io.github.voxelium.core.launch.GameInstaller
import io.github.voxelium.core.launch.LoaderVersion
import io.github.voxelium.core.launch.ModLoader
import io.github.voxelium.core.launch.ModLoaderMeta
import io.github.voxelium.core.launch.ResolvedVersion
import io.github.voxelium.core.launch.VersionDeleter
import io.github.voxelium.core.launch.VersionResolver
import io.github.voxelium.core.logging.Logger
import io.github.voxelium.core.manifest.VersionManifest
import io.github.voxelium.core.manifest.VersionType
import io.github.voxelium.core.paths.AppPaths
import io.github.voxelium.core.paths.DataRoot
import io.github.voxelium.core.runtime.JavaRuntime
import io.github.voxelium.core.runtime.RuntimeCatalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.time.Instant

/** A row of Play's Installed list. */
data class InstalledVersion(
    val id: String,
    /** The Minecraft version it runs (itself for vanilla). */
    val base: String,
    val isModded: Boolean,
    /** "Fabric", "Quilt", … for modded versions. */
    val loader: String?,
    val releaseTime: Instant?
) {
    /** Loader installs are named like "fabric-loader-0.19.5-1.21.11", "neoforge-21.1.264" or "1.20.1-forge-47.4.10"; anything else modded is a modpack named after itself. */
    val isModpack: Boolean
        get() = isModded && !id.startsWith("fabric-loader-") && !id.startsWith("quilt-loader-") && !id.startsWith("neoforge-") && !id.contains("-forge-")
    val loaderLine: String get() = "${loader ?: "Modded"} $base"
    val title: String get() = if (isModpack) id else if (isModded) loaderLine else id
    val subtitle: String get() = if (isModpack) "Modpack · $loaderLine" else if (isModded) id else "Vanilla"
}

class LauncherModel(private val scope: CoroutineScope) {
    sealed class InstallState {
        data object Preparing : InstallState()
        data class Downloading(val stage: String, val completed: Int, val total: Int, val failed: Int) : InstallState()
        data class Finished(val ok: Int, val failed: Int) : InstallState()
        data class Failed(val message: String) : InstallState()
    }

    /** Why the version list is missing, in words for the player (details go to the log). */
    sealed class ManifestProblem {
        data object Offline : ManifestProblem()
        data object Unavailable : ManifestProblem()
        data class Startup(val detail: String) : ManifestProblem()
    }

    sealed class ModpackState {
        data object Idle : ModpackState()
        data class Working(val stage: String, val completed: Int, val total: Int) : ModpackState()
        data class Finished(val id: String, val mods: Int) : ModpackState()
        data class Failed(val message: String) : ModpackState()
    }

    var manifest by mutableStateOf<VersionManifest?>(null); private set
    var manifestProblem by mutableStateOf<ManifestProblem?>(null); private set
    var loadingManifest by mutableStateOf(false); private set
    var installed by mutableStateOf<Set<String>>(emptySet()); private set
    val installState = mutableStateMapOf<String, InstallState>()
    var modpackState by mutableStateOf<ModpackState>(ModpackState.Idle); private set
    /** Goes up when something on disk changed (mods, worlds), so pages read their folders again. */
    var revision by mutableStateOf(0); private set

    /** A short note for the window's toast ("Fabric 1.21.11 is installed"); successes only. */
    var onNotice: (String) -> Unit = {}

    var settings by mutableStateOf(LauncherSettings())
        private set

    fun updateSettings(change: (LauncherSettings) -> LauncherSettings) {
        settings = change(settings)
        runCatching { settingsStore?.save(settings) }.onFailure { log.error("settings", "Could not save settings: $it") }
    }

    val log: Logger = Logger.shared
    var paths: AppPaths? by mutableStateOf(null); private set
    private var settingsStore: SettingsStore? = null
    var installer: GameInstaller? = null; private set

    fun start() {
        if (paths != null) return
        try {
            val p = AppPaths(DataRoot.default())
            p.createLayout()
            log.attachFile(File(p.logsDir, "launcher.log"))
            HttpHeaders.userAgent = "Voxelium-Windows/${AppInfo.version} (Minecraft launcher; github.com/Vortroxious/Voxelium-windows)"
            settingsStore = SettingsStore(p)
            settings = settingsStore!!.load()
            installer = GameInstaller(p)
            paths = p
            log.info("app", "Voxelium for Windows ${AppInfo.version} (build ${AppInfo.build}) on ${System.getProperty("os.name")} ${System.getProperty("os.version")} (${System.getProperty("os.arch")}), Java ${System.getProperty("java.version")}")
            log.info("app", "Data directory: ${p.root}")
            refreshInstalled()
            scope.launch { loadManifest() }
        } catch (e: Exception) {
            log.error("app", "Startup failed: $e")
            manifestProblem = ManifestProblem.Startup(e.message ?: e.toString())
        }
    }

    suspend fun loadManifest() {
        val installer = installer ?: return
        loadingManifest = true
        try {
            manifest = withContext(Dispatchers.IO) { installer.fetchManifest() }
            manifestProblem = null
        } catch (e: Exception) {
            log.error("versions", "Manifest download failed: $e")
            val offline = looksOffline(e)
            manifestProblem = if (offline) ManifestProblem.Offline else ManifestProblem.Unavailable
            // No network monitor on Windows: try again quietly while offline, as the Mac does when a connection comes back.
            if (offline) scope.launch {
                delay(20_000)
                if (manifest == null && manifestProblem == ManifestProblem.Offline) loadManifest()
            }
        } finally {
            loadingManifest = false
        }
    }

    fun refresh() {
        refreshInstalled()
        revision++
        scope.launch { loadManifest() }
    }

    val visibleVersions: List<VersionManifest.Entry>
        get() = manifest?.versions(if (settings.showSnapshots) setOf(VersionType.RELEASE, VersionType.SNAPSHOT) else setOf(VersionType.RELEASE)) ?: emptyList()

    fun refreshInstalled() {
        val p = paths ?: return
        val i = installer ?: return
        installed = (p.versionsDir.list() ?: emptyArray()).filter { i.isInstalled(it) }.toSet()
    }

    /** Everything installed, newest first: vanilla versions and mod loader versions (which Mojang's version list does not contain). */
    val installedVersions: List<InstalledVersion>
        get() {
            val p = paths ?: return emptyList()
            val resolver = VersionResolver(p)
            return installed.mapNotNull { id ->
                val r = runCatching { resolver.resolve(id) }.getOrNull() ?: return@mapNotNull null
                InstalledVersion(id, r.baseVersionId, r.isModded, loaderName(r), r.info.releaseTime)
            }.sortedWith(compareByDescending<InstalledVersion> { it.releaseTime ?: Instant.MIN }.thenByDescending { it.id })
        }

    /** Where a version's mods, packs and saves live: its own folder when modded, the shared game folder for vanilla. */
    fun gameDirectory(id: String): File? {
        val p = paths ?: return null
        val r = runCatching { VersionResolver(p).resolve(id) }.getOrNull() ?: return null
        return if (r.isModded) p.instanceDir(id) else p.gameDir
    }

    fun resolve(id: String): ResolvedVersion? = paths?.let { p -> runCatching { VersionResolver(p).resolve(id) }.getOrNull() }

    /** Deletes an installed version; returns an error message, or null when it was deleted. */
    suspend fun deleteVersion(id: String): String? {
        val p = paths ?: return "The data folder is not ready."
        val deleter = VersionDeleter(p)
        val worlds = deleter.worldCount(id)
        return try {
            withContext(Dispatchers.IO) { deleter.delete(id) }
            log.info("install", "Deleted version $id" + if (worlds > 0) " with its game folder ($worlds world${if (worlds == 1) "" else "s"})" else "")
            installState.remove(id)
            if (settings.versionJvmArguments.containsKey(id)) updateSettings { it.withJvmArguments(id, "") }
            refreshInstalled()
            null
        } catch (e: Exception) {
            log.error("install", "Could not delete $id: $e")
            refreshInstalled()
            e.message ?: e.toString()
        }
    }

    /** Versions that build on [id] and block deleting it. */
    fun versionsBuildingOn(id: String): List<String> = paths?.let { VersionDeleter(it).dependents(id) } ?: emptyList()

    fun install(entry: VersionManifest.Entry) {
        val installer = installer ?: return
        installState[entry.id] = InstallState.Preparing
        scope.launch {
            try {
                val report = withContext(Dispatchers.IO) {
                    val version = installer.fetchVersion(entry)
                    installer.install(version, settings.downloadConcurrency) { stage, p ->
                        scope.launch { installState[entry.id] = InstallState.Downloading(stageName(stage), p.completed, p.total, p.failed) }
                    }
                }
                installState[entry.id] = InstallState.Finished(report.outcomes.size, report.failures.size)
                if (report.succeeded) onNotice("Minecraft ${entry.id} is ready")
                report.failures.entries.take(20).forEach { (item, err) -> log.error("install", "${item.destination.name}: $err") }
                refreshInstalled()
            } catch (e: Exception) {
                log.error("install", "Install of ${entry.id} failed: $e")
                installState[entry.id] = InstallState.Failed(friendly(e))
            }
        }
    }

    /** Installs [minecraft] with a mod loader build (installing the vanilla base first if needed). Progress is shown on the Minecraft version's row. */
    fun installLoader(loader: ModLoader, build: String, minecraft: String) {
        val installer = installer ?: return
        installState[minecraft] = InstallState.Preparing
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    installer.installLoader(loader, minecraft, build, concurrency = settings.downloadConcurrency) { stage, p ->
                        scope.launch { installState[minecraft] = InstallState.Downloading(stageName(stage), p.completed, p.total, p.failed) }
                    }
                }
                val report = result.report
                installState[minecraft] = InstallState.Finished(report.outcomes.size, report.failures.size)
                if (report.succeeded) onNotice("${loader.displayName} $minecraft is installed")
                report.failures.entries.take(20).forEach { (item, err) -> log.error("install", "${item.destination.name}: $err") }
                log.info("install", "Installed ${loader.displayName} $build for $minecraft as ${result.id}: ${report.outcomes.size} files, ${report.failures.size} failed")
                refreshInstalled()
            } catch (e: Exception) {
                log.error("install", "${loader.displayName} $build for $minecraft failed: $e")
                installState[minecraft] = InstallState.Failed(friendly(e))
            }
        }
    }

    /** Loader builds offered for a Minecraft version (Fabric, Quilt, Forge, NeoForge). */
    suspend fun loaderBuilds(loader: ModLoader, minecraft: String): List<LoaderVersion> =
        withContext(Dispatchers.IO) { ModLoaderMeta().versions(loader, minecraft) }

    /** Downloads a Modrinth modpack version's .mrpack (checksum verified) and installs it. */
    fun installModpack(version: ModrinthApi.Version) {
        val installer = installer ?: return
        val file = version.primaryFile ?: return
        modpackState = ModpackState.Working("Downloading the modpack", 0, 1)
        scope.launch {
            val dest = File(System.getProperty("java.io.tmpdir"), "voxelium-modpacks/" + file.filename.replace('/', '_').replace('\\', '_'))
            try {
                withContext(Dispatchers.IO) {
                    dest.parentFile.mkdirs()
                    installer.downloader.ensure(DownloadItem(file.url, dest, file.hashes.sha1, file.size))
                }
                installModpackFile(dest, version.projectId to version.id)
            } catch (e: Exception) {
                log.error("modpack", "Download of ${file.filename} failed: $e")
                modpackState = ModpackState.Failed(
                    if (looksOffline(e)) "No internet connection. Please turn on your internet and try again."
                    else "The modpack could not be downloaded. Please try again in a moment."
                )
            }
        }
    }

    /** Installs a .mrpack file (from Modrinth or File Explorer) as its own version. */
    suspend fun installModpackFile(file: File, source: Pair<String, String>? = null) {
        val installer = installer ?: return
        modpackState = ModpackState.Working("Reading the modpack", 0, 1)
        try {
            val result = withContext(Dispatchers.IO) {
                ModpackInstaller(installer).install(file, source = source) { stage, p ->
                    val label = when (stage) {
                        ModpackInstaller.Stage.MINECRAFT -> "Installing Minecraft"
                        ModpackInstaller.Stage.LOADER -> "Installing the mod loader"
                        ModpackInstaller.Stage.MODPACK_FILES -> "Downloading mods"
                        ModpackInstaller.Stage.OVERRIDES -> "Copying settings"
                    }
                    scope.launch { modpackState = ModpackState.Working(label, p.completed, p.total) }
                }
            }
            result.report.failures.entries.take(20).forEach { (item, err) -> log.error("modpack", "${item.destination.name}: $err") }
            if (result.report.succeeded) {
                val mods = runCatching { ModpackInstaller.read(file).let { (index, zip) -> zip.close(); index.clientModCount } }.getOrDefault(0)
                log.info("modpack", "Installed modpack ${result.id} ($mods mods, ${result.report.outcomes.size} game files)")
                modpackState = ModpackState.Finished(result.id, mods)
                onNotice("${result.id} is installed ($mods mod${if (mods == 1) "" else "s"})")
            } else {
                val n = result.report.failures.size
                modpackState = ModpackState.Failed("$n file${if (n == 1) "" else "s"} could not be downloaded. Click Install to try again; finished files are kept.")
            }
            refreshInstalled()
        } catch (e: ModpackException) {
            log.error("modpack", "${file.name}: $e")
            modpackState = ModpackState.Failed(e.message ?: e.toString())
        } catch (e: Exception) {
            log.error("modpack", "${file.name}: $e")
            modpackState = ModpackState.Failed(
                if (looksOffline(e)) "No internet connection. Please turn on your internet and try again."
                else "The modpack could not be installed. Details are in Settings → Logs."
            )
        }
    }

    fun resetModpackState() { modpackState = ModpackState.Idle }

    fun changed() { revision++ }

    val runtimes: List<JavaRuntime> get() = paths?.let { RuntimeCatalog(it.runtimesDir).discover() } ?: emptyList()

    private fun stageName(stage: GameInstaller.Stage) = if (stage == GameInstaller.Stage.ASSETS) "Assets" else "Game files"

    private fun friendly(e: Exception): String =
        if (looksOffline(e)) "No internet connection. Please turn on your internet and try again." else (e.message ?: e.toString())

    companion object {
        /** Forge and NeoForge share main classes across versions; their installers name versions "neoforge-21.1.264" and "1.20.1-forge-47.4.10". */
        fun loaderName(r: ResolvedVersion): String? {
            if (!r.isModded) return null
            val main = r.info.mainClass
            if (main.startsWith("net.fabricmc")) return "Fabric"
            if (main.startsWith("org.quiltmc")) return "Quilt"
            if (r.chain.any { it.startsWith("neoforge-") }) return "NeoForge"
            if (r.chain.any { it.contains("-forge-") }) return "Forge"
            return "Modded"
        }

        /** Whether an error means there is no connection. */
        fun looksOffline(e: Throwable): Boolean {
            var t: Throwable? = e
            while (t != null) {
                if (t is UnknownHostException || t is ConnectException || t is NoRouteToHostException) return true
                val text = t.toString().lowercase()
                if (t is IOException && ("network is unreachable" in text || "no such host" in text)) return true
                t = t.cause
            }
            return false
        }
    }
}

object AppInfo {
    private val stamp: java.util.Properties = java.util.Properties().also { props ->
        AppInfo::class.java.getResourceAsStream("/io/github/voxelium/windows/build-stamp.properties")?.use { props.load(it) }
    }

    /** The version in gradle.properties, stamped into every build; "dev" only if the stamp is missing. */
    val version: String = stamp.getProperty("version") ?: LauncherModel::class.java.`package`?.implementationVersion ?: "dev"

    /** The commit the build came from ("+changes" when it had uncommitted edits) and when it was built. */
    val build: String = listOfNotNull(stamp.getProperty("commit"), stamp.getProperty("built")).joinToString(", ").ifEmpty { "unknown build" }
}
