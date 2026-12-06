/*
 * Voxelium for Windows
 * Copied from Voxelium for Android, VoxeliumCore (voxelium-android 9957f72).
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Ported from VoxeliumCore/Launch/GameFilePlanner.swift (zalithios e28b28b).
 * Windows: Mojang's LWJGL and natives are used as shipped (nothing is replaced), 1.19+ natives
 * jars go on the classpath, and older versions' `natives` map entries are downloaded and
 * extracted (NativesExtractor), as Mojang's launcher does.
 */

package io.github.voxelium.core.launch

import io.github.voxelium.core.download.DownloadItem
import io.github.voxelium.core.manifest.AssetIndex
import io.github.voxelium.core.manifest.Library
import io.github.voxelium.core.manifest.RemoteFile
import io.github.voxelium.core.manifest.RuleEvaluator
import io.github.voxelium.core.manifest.RulePlatform
import io.github.voxelium.core.manifest.VersionInfo
import io.github.voxelium.core.paths.AppPaths
import java.io.File

/** Decides which libraries a version needs on this launcher and which files must be downloaded to install it. */
class GameFilePlanner(val paths: AppPaths, val platform: RulePlatform = RulePlatform.DEFAULT) {
    /** A legacy natives jar (pre-1.19) to unpack into the version's natives folder. */
    data class LegacyNative(val library: Library, val file: RemoteFile, val exclude: List<String>)

    /**
     * Java libraries for the classpath, de-duplicated by group:artifact:classifier with the later
     * entry winning (mod loader convention), in manifest order. 1.19+ natives jars
     * (`…:natives-windows`) are included: LWJGL finds and unpacks its own natives from them.
     */
    fun classpathLibraries(version: VersionInfo): List<Library> {
        val byKey = LinkedHashMap<String, Library>()
        for (lib in version.libraries) {
            if (!RuleEvaluator.allows(lib.rules, platform) || isReplacedByLauncher(lib)) continue
            if (lib.natives != null) {
                // Pre-1.19 entries with a `natives` map: only their plain jar (when they have one) goes on the classpath.
                if (lib.downloads?.artifact == null) continue
            } else if (lib.isNative && !isNativeForThisArch(lib)) {
                continue
            }
            byKey[lib.coordinate?.key ?: lib.name] = lib
        }
        return byKey.values.toList()
    }

    /** The jar of a classpath library: a `natives` map entry only has its `downloads.artifact`. */
    private fun classpathArtifact(lib: Library): RemoteFile? = if (lib.natives != null) lib.downloads?.artifact else lib.artifact

    /**
     * 1.19+ lists a natives jar per architecture (`natives-windows`, `natives-windows-arm64`,
     * `natives-windows-x86`), all allowed on Windows; keep the one for this PC.
     */
    internal fun isNativeForThisArch(lib: Library): Boolean {
        val classifier = lib.coordinate?.classifier ?: return true
        val arch = classifier.removePrefix("natives-").substringAfter('-', "")
        if (arch.isEmpty()) return platform.osArch == "x86_64" || platform.osArch.isEmpty()
        return RuleEvaluator.archMatches(if (arch == "arm64") "aarch64" else arch, platform.osArch)
    }

    /**
     * Pre-1.19 natives: each allowed library's `natives[os]` classifier (`${arch}` is 64 or 32),
     * de-duplicated by name (a later entry wins, as for the classpath).
     */
    fun legacyNatives(version: VersionInfo): List<LegacyNative> {
        val byName = LinkedHashMap<String, LegacyNative>()
        val bits = if (platform.osArch == "x86") "32" else "64"
        for (lib in version.libraries) {
            val natives = lib.natives ?: continue
            if (!RuleEvaluator.allows(lib.rules, platform)) continue
            val classifier = natives[platform.osName]?.replace("\${arch}", bits) ?: continue
            val file = lib.downloads?.classifiers?.get(classifier) ?: continue
            val path = file.path ?: lib.coordinate?.copy(classifier = classifier)?.path ?: continue
            byName[lib.name] = LegacyNative(lib, file.copy(path = path), lib.extract?.exclude ?: emptyList())
        }
        return byName.values.toList()
    }

    /** Everything needed to install [version] except assets objects (which require the asset index to be downloaded first; see [assetItems]). */
    fun installItems(version: VersionInfo): List<DownloadItem> {
        val items = mutableListOf<DownloadItem>()
        version.downloads?.client?.let { client ->
            items.add(DownloadItem(client.url, paths.clientJar(version.clientJarId), client.sha1, client.size))
        }
        for (lib in classpathLibraries(version)) {
            // Forge/NeoForge files their installer's processors create on first launch.
            val a = classpathArtifact(lib) ?: continue
            if (a.isProducedByInstaller) continue
            val path = a.path ?: lib.coordinate?.path ?: continue
            items.add(DownloadItem(a.url, paths.library(path), a.sha1, a.size))
        }
        for (n in legacyNatives(version)) {
            items.add(DownloadItem(n.file.url, paths.library(n.file.path!!), n.file.sha1, n.file.size))
        }
        version.assetIndex?.let { idx ->
            items.add(DownloadItem(idx.url, paths.assetIndex(idx.id), idx.sha1, idx.size))
        }
        version.logging?.client?.let { cfg ->
            val id = cfg.file.id ?: return@let
            items.add(DownloadItem(cfg.file.url, paths.resolve("log_configs/$id", paths.assetsDir), cfg.file.sha1, cfg.file.size))
        }
        return items
    }

    fun assetItems(index: AssetIndex, base: String = AssetIndex.RESOURCE_BASE): List<DownloadItem> =
        index.uniqueObjects.map { DownloadItem(AssetIndex.url(it, base), paths.assetObject(it.hash), it.hash, it.size) }

    /** Where a library lives on disk, or null when it has no artifact path. */
    fun libraryFile(lib: Library): File? = (classpathArtifact(lib)?.path ?: lib.coordinate?.path)?.let { paths.library(it) }

    companion object {
        /** On Android LWJGL was replaced by the app's own build; on Windows nothing is replaced. */
        @Suppress("UNUSED_PARAMETER")
        fun isReplacedByLauncher(library: Library): Boolean = false
    }
}
