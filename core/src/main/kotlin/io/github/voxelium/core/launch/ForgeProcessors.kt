/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Ported from Voxelium for Mac, Sources/LauncherCore/Launch/ForgeProcessors.swift.
 */

package io.github.voxelium.core.launch

import io.github.voxelium.core.content.ZipReader
import io.github.voxelium.core.download.FileHash
import io.github.voxelium.core.runtime.JavaRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Runs a Forge/NeoForge version's installer processors (binary patcher, remapper, …) once, before
 * its first launch, each as its own Java process, as Forge's own installer does. The plan is the
 * one [ForgeInstaller] writes ([ProcessorPlan]); `<plan>.done` is written once every processor
 * succeeded.
 */
object ForgeProcessors {
    sealed class Failure(message: String) : Exception(message) {
        data class NoMainClass(val jar: String) : Failure("The mod loader's setup tool ${File(jar).name} has no Main-Class.")
        data class Failed(val name: String, val status: Int, val log: String) :
            Failure("Setting up the mod loader failed at $name (exit $status). Log: $log")
        data class BadOutput(val name: String, val file: String, val detail: String) :
            Failure("Setting up the mod loader failed: $name wrote ${File(file).name} $detail.")
    }

    /** The jar's `Main-Class` from its manifest. */
    internal fun mainClass(jar: String): String {
        val text = runCatching { ZipReader(File(jar)).use { it.read("META-INF/MANIFEST.MF") } }.getOrNull()?.decodeToString()
            ?: throw Failure.NoMainClass(jar)
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.startsWith("Main-Class:")) {
                val main = line.removePrefix("Main-Class:").trim()
                if (main.isNotEmpty()) return main
            }
        }
        throw Failure.NoMainClass(jar)
    }

    /**
     * Runs every processor whose outputs are not already in place, logging to [log].
     * [onStep] (index from 1, count, name) reports progress. Writes `<plan>.done` at the end.
     */
    suspend fun run(plan: File, java: JavaRuntime, log: File, onStep: ((Int, Int, String) -> Unit)? = null) = withContext(Dispatchers.IO) {
        val list = ProcessorPlan.read(plan)
        log.parentFile?.mkdirs()
        log.writeText("")
        fun note(s: String) = log.appendText(s + "\n")

        note("Setting up the mod loader: ${list.size} steps (first launch only), Java ${java.javaVersion}")
        for ((i, p) in list.withIndex()) {
            onStep?.invoke(i + 1, list.size, p.name)
            if (p.outputs.isNotEmpty() && ProcessorPlan.outputsValid(p)) {
                note("step ${i + 1}/${list.size} ${p.name}: already done")
                continue
            }
            note("step ${i + 1}/${list.size} ${p.name}")
            val main = mainClass(p.jar)
            val builder = ProcessBuilder(listOf(java.executable.path, "-cp", (listOf(p.jar) + p.classpath).joinToString(File.pathSeparator), main) + p.args)
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.appendTo(log))
            val env = builder.environment()
            listOf("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS").forEach { env.remove(it) }
            env["JAVA_HOME"] = java.home.path
            val status = builder.start().waitFor()
            if (status != 0) throw Failure.Failed(p.name, status, log.path)
            for ((path, sha) in p.outputs) {
                val f = File(path)
                if (!f.isFile) throw Failure.BadOutput(p.name, path, "(missing)")
                if (sha != null) {
                    val got = FileHash.sha1(f)
                    if (!got.equals(sha, ignoreCase = true)) {
                        f.delete()
                        throw Failure.BadOutput(p.name, path, "with SHA-1 $got, expected $sha")
                    }
                }
            }
        }
        ProcessorPlan.doneMarker(plan).writeText("ok\n")
        note("Mod loader set up.")
    }
}
