/*
 * Voxelium for Windows
 * Copied from Voxelium for Android, VoxeliumCore (voxelium-android 9957f72).
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Ported from VoxeliumCore/Manifest/Rules.swift (zalithios e28b28b).
 * Windows: evaluated as windows / x86_64 (RulePlatform.DEFAULT, current()).
 */

package io.github.voxelium.core.manifest

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A Mojang `rules` entry, used on libraries and on conditional arguments. */
@Serializable
data class Rule(
    val action: Action,
    val os: OS? = null,
    val features: Map<String, Boolean>? = null
) {
    @Serializable
    enum class Action {
        @SerialName("allow") ALLOW,
        @SerialName("disallow") DISALLOW
    }

    @Serializable
    data class OS(
        val name: String? = null,
        val arch: String? = null,
        /** A regular expression matched against the OS version. */
        val version: String? = null
    )
}

/**
 * The platform that rules are evaluated against.
 *
 * Voxelium for Windows uses Mojang's own LWJGL and natives as shipped, so rules are evaluated
 * as `windows` on `x86_64` (Windows 10/11 report `os.version` 10.0, which Mojang's
 * `"version": "^10\\."` rule expects).
 */
data class RulePlatform(
    val osName: String,
    val osArch: String,
    val osVersion: String = "",
    val features: Map<String, Boolean> = emptyMap()
) {
    companion object {
        /** Windows 10/11 on x64, the platform Voxelium for Windows is built for. */
        val DEFAULT = RulePlatform(osName = "windows", osArch = "x86_64", osVersion = "10.0")

        /** The platform as Mojang names it, from Java's `os.name`, `os.arch` and `os.version`. */
        fun current(
            osName: String = System.getProperty("os.name") ?: "",
            osArch: String = System.getProperty("os.arch") ?: "",
            osVersion: String = System.getProperty("os.version") ?: ""
        ): RulePlatform = RulePlatform(osName = mojangOs(osName), osArch = mojangArch(osArch), osVersion = osVersion)

        /** "Windows 11" → "windows", "Mac OS X" → "osx", anything else → "linux". */
        fun mojangOs(javaOsName: String): String {
            val n = javaOsName.lowercase()
            return when {
                n.startsWith("windows") -> "windows"
                n.startsWith("mac") || n.startsWith("darwin") -> "osx"
                else -> "linux"
            }
        }

        /** Java's "amd64" → "x86_64", "aarch64" stays, "x86"/"i386" → "x86". */
        fun mojangArch(javaArch: String): String = when (javaArch.lowercase()) {
            "amd64", "x86_64", "x64" -> "x86_64"
            "aarch64", "arm64" -> "aarch64"
            "x86", "i386", "i486", "i586", "i686" -> "x86"
            else -> javaArch.lowercase()
        }
    }
}

object RuleEvaluator {
    /**
     * Standard launcher semantics: no rules means allowed; otherwise start disallowed and let
     * each matching rule set the outcome (last match wins).
     */
    fun allows(rules: List<Rule>?, platform: RulePlatform): Boolean {
        if (rules.isNullOrEmpty()) return true
        var allowed = false
        for (rule in rules) {
            if (matches(rule, platform)) allowed = rule.action == Rule.Action.ALLOW
        }
        return allowed
    }

    internal fun matches(rule: Rule, p: RulePlatform): Boolean {
        rule.os?.let { os ->
            if (os.name != null && os.name != p.osName) return false
            if (os.arch != null && !archMatches(os.arch, p.osArch)) return false
            if (os.version != null) {
                val re = runCatching { Regex(os.version) }.getOrNull() ?: return false
                if (!re.containsMatchIn(p.osVersion)) return false
            }
        }
        rule.features?.forEach { (key, value) ->
            if ((p.features[key] ?: false) != value) return false
        }
        return true
    }

    /** Mojang uses `x86` for 32-bit Intel only (it never matches x86_64); other aliases match loosely. */
    internal fun archMatches(ruleArch: String, arch: String): Boolean {
        if (ruleArch == arch) return true
        val aliases = mapOf(
            "x86" to setOf("x86", "i386", "i686"),
            "x86_64" to setOf("x86_64", "amd64", "x64"),
            "amd64" to setOf("x86_64", "amd64", "x64"),
            "arm64" to setOf("arm64", "aarch64"),
            "aarch64" to setOf("arm64", "aarch64")
        )
        return aliases[ruleArch]?.contains(arch) ?: false
    }
}
