/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Ported from Voxelium for Mac, Sources/LauncherCore/Content/ModCheck.swift.
 */

package io.github.voxelium.core.content

import io.github.voxelium.core.launch.ResolvedVersion
import io.github.voxelium.core.launch.VersionResolver
import io.github.voxelium.core.paths.AppPaths
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

/**
 * Checks a Fabric or Quilt version's mods against each other before launch, the way the loader
 * will: `depends` (missing mods, wrong versions, wrong Minecraft) and `breaks`. Without it the
 * player only sees an exit code 1. Forge and NeoForge are not checked; their own error screen
 * names the mod. Anything this can't read is let through: the check may miss a problem, but
 * should not invent one.
 */
object ModCheck {
    /** The loader and game a version's mods will run on. */
    data class Environment(
        /** "fabric" or "quilt". */
        val loader: String,
        val loaderVersion: String?,
        /** The vanilla version id; only checked when it is a plain release ("26.3", "1.21.11"). */
        val minecraftVersion: String?
    ) {
        companion object {
            /** Fabric or Quilt from the version's libraries; null for vanilla, Forge and NeoForge. */
            fun of(resolved: ResolvedVersion): Environment? {
                fun version(prefix: String) = resolved.info.libraries.map { it.name }.firstOrNull { it.startsWith(prefix) }?.removePrefix(prefix)
                version("org.quiltmc:quilt-loader:")?.let { return Environment("quilt", it, resolved.baseVersionId) }
                version("net.fabricmc:fabric-loader:")?.let { return Environment("fabric", it, resolved.baseVersionId) }
                return null
            }
        }
    }

    /** The problems with an installed version's mods; empty when there are none, or when the version isn't Fabric or Quilt. */
    fun problems(versionId: String, paths: AppPaths): List<ModProblem> {
        val resolved = runCatching { VersionResolver(paths).resolve(versionId) }.getOrNull() ?: return emptyList()
        if (!resolved.isModded) return emptyList()
        val env = Environment.of(resolved) ?: return emptyList()
        val dir = runCatching { paths.instanceDir(versionId) }.getOrNull() ?: return emptyList()
        return problems(File(dir, ContentKind.MODS.folderName), env)
    }

    /** The problems with the switched-on jars in [modsDirectory]. */
    fun problems(modsDirectory: File, environment: Environment): List<ModProblem> {
        val names = modsDirectory.list()?.sorted() ?: return emptyList()
        val mods = mutableListOf<Mod>()
        for (name in names) {
            if (!name.lowercase().endsWith(".jar") || name.startsWith(".")) continue
            val jar = runCatching { JarView.of(File(modsDirectory, name)) }.getOrNull() ?: continue
            jar.use { mods += Mod.read(it, name, topLevel = true, depth = 0) }
        }
        return problems(mods, environment)
    }

    internal fun problems(mods: List<Mod>, env: Environment): List<ModProblem> {
        val result = mutableListOf<ModProblem>()
        // Two jars with the same mod id in the mods folder: the loader refuses both.
        for ((_, dupes) in mods.filter { it.topLevel }.groupBy { it.id }) {
            if (dupes.size > 1) result.add(ModProblem(ModProblem.Kind.DUPLICATE, dupes[0].name, null, dupes[0].name, null, "", dupes.map { it.file }.sorted()))
        }
        // Nested copies of the same id: the loader keeps the newest.
        val chosen = LinkedHashMap<String, Mod>()
        for (mod in mods) {
            val current = chosen[mod.id]
            if (current != null && !isNewer(mod, current)) continue
            chosen[mod.id] = mod
        }
        val provided = mutableMapOf<String, Mod>()
        for (mod in chosen.values) for (p in mod.provides) if (chosen[p] == null) provided[p] = mod
        fun installed(id: String) = chosen[id] ?: provided[id]
        fun builtin(id: String): Pair<Boolean, String?> = when (id) {
            "minecraft" -> true to env.minecraftVersion?.takeIf { v -> v.all { it.isDigit() || it == '.' } }
            "fabricloader", "fabric-loader" -> true to (if (env.loader == "fabric") env.loaderVersion else null)
            "quilt_loader" -> (env.loader == "quilt") to env.loaderVersion
            // Java's version, and MixinExtras (bundled with Fabric Loader 0.15+ and Quilt).
            "java", "mixinextras" -> true to null
            else -> false to null
        }

        val ordered = chosen.values.sortedWith(compareBy<Mod>({ if (it.topLevel) 0 else 1 }, { it.name }))
        for (mod in ordered) {
            for ((dep, ranges) in mod.depends.toSortedMap()) {
                if (dep == mod.id) continue
                val (known, version) = builtin(dep)
                if (known) {
                    if (version != null && VersionRange.matchesAny(ranges, version) == false) {
                        result.add(ModProblem(ModProblem.Kind.WRONG_VERSION, mod.name, mod.version, if (dep == "minecraft") "Minecraft" else dep,
                            version, ranges.joinToString(" or "), listOf(mod.file)))
                    }
                    continue
                }
                val other = installed(dep)
                if (other == null) {
                    result.add(ModProblem(ModProblem.Kind.MISSING, mod.name, mod.version, dep, null, ranges.joinToString(" or "), listOf(mod.file)))
                    continue
                }
                val v = other.version
                if (v != null && VersionRange.matchesAny(ranges, v) == false) {
                    result.add(ModProblem(ModProblem.Kind.WRONG_VERSION, mod.name, mod.version, other.name, v, ranges.joinToString(" or "), listOf(mod.file, other.file)))
                }
            }
            for ((bad, ranges) in mod.breaks.toSortedMap()) {
                if (bad == mod.id) continue
                val other = installed(bad) ?: continue
                val v = other.version ?: continue
                if (VersionRange.matchesAny(ranges, v) != true) continue
                result.add(ModProblem(ModProblem.Kind.BREAKS, mod.name, mod.version, other.name, v, ranges.joinToString(" or "), listOf(mod.file, other.file)))
            }
        }
        // One line per problem: a mod nested in two jars can repeat one.
        val seen = mutableSetOf<String>()
        return result.filter { seen.add(it.description) }
    }

    internal fun isNewer(a: Mod, b: Mod): Boolean {
        val va = a.version?.let { ModVersion.parse(it) }
        val vb = b.version?.let { ModVersion.parse(it) }
        if (va == null || vb == null) return a.topLevel && !b.topLevel
        return va > vb
    }

    /** A jar's files by name: a jar on disk, or a jar nested in another (read from memory). */
    internal abstract class JarView : AutoCloseable {
        abstract fun read(name: String, limit: Long = 4L shl 20): ByteArray?
        override fun close() {}

        companion object {
            fun of(file: File): JarView = object : JarView() {
                val zip = ZipFile(file)
                override fun read(name: String, limit: Long): ByteArray? {
                    val e = zip.getEntry(name) ?: return null
                    if (e.size > limit) return null
                    return zip.getInputStream(e).use { it.readNBytes(limit.toInt().coerceAtLeast(0) + 1) }.takeIf { it.size <= limit }
                }
                override fun close() = zip.close()
            }

            fun of(bytes: ByteArray): JarView = object : JarView() {
                override fun read(name: String, limit: Long): ByteArray? {
                    ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
                        while (true) {
                            val e = z.nextEntry ?: return null
                            if (e.name == name) return z.readNBytes(limit.toInt() + 1).takeIf { it.size <= limit }
                        }
                    }
                }
            }
        }
    }

    /** One mod read from a jar (or a jar inside it). */
    internal data class Mod(
        val id: String,
        val name: String,
        val version: String?,
        val file: String,
        val topLevel: Boolean,
        /** Mod id → version ranges, any of which will do. */
        val depends: Map<String, List<String>> = emptyMap(),
        val breaks: Map<String, List<String>> = emptyMap(),
        val provides: List<String> = emptyList()
    ) {
        companion object {
            /** The mod in [jar] and the mods nested in it (Fabric `jars`, Quilt `jars`). */
            fun read(jar: JarView, file: String, topLevel: Boolean, depth: Int): List<Mod> {
                var nested = emptyList<String>()
                var mod: Mod? = null
                val quilt = jar.read("quilt.mod.json")?.let { json(it) }?.get("quilt_loader") as? JsonObject
                val fabric = if (quilt == null) jar.read("fabric.mod.json")?.let { json(it) } else null
                if (quilt != null && quilt.str("id") != null) {
                    val id = quilt.str("id")!!
                    val meta = quilt["metadata"] as? JsonObject
                    mod = Mod(
                        id, meta?.str("name") ?: id, quilt.str("version"), file, topLevel,
                        depends = quiltList(quilt["depends"]), breaks = quiltList(quilt["breaks"]),
                        provides = (quilt["provides"] as? JsonArray ?: JsonArray(emptyList())).mapNotNull { p ->
                            (p as? JsonPrimitive)?.takeIf { it.isString }?.content ?: (p as? JsonObject)?.str("id")
                        }.map { quiltId(it) }
                    )
                    nested = (quilt["jars"] as? JsonArray ?: JsonArray(emptyList())).mapNotNull { (it as? JsonPrimitive)?.content }
                } else if (fabric != null && fabric.str("id") != null) {
                    val id = fabric.str("id")!!
                    mod = Mod(
                        id, fabric.str("name") ?: id, fabric.str("version"), file, topLevel,
                        depends = fabricMap(fabric["depends"]), breaks = fabricMap(fabric["breaks"]),
                        provides = (fabric["provides"] as? JsonArray ?: JsonArray(emptyList())).mapNotNull { (it as? JsonPrimitive)?.content }
                    )
                    nested = (fabric["jars"] as? JsonArray ?: JsonArray(emptyList())).mapNotNull { (it as? JsonObject)?.str("file") }
                }
                // A nested mod is listed under the jar the player sees.
                val found = mod ?: return emptyList()
                val all = mutableListOf(found)
                if (depth < 3) {
                    for (path in nested) {
                        val data = jar.read(path, 64L shl 20) ?: continue
                        all += runCatching { read(JarView.of(data), file, false, depth + 1) }.getOrDefault(emptyList())
                    }
                }
                return all
            }

            private fun json(bytes: ByteArray): JsonObject? =
                runCatching { LENIENT.parseToJsonElement(bytes.decodeToString().removePrefix("﻿")) as? JsonObject }.getOrNull()

            private val LENIENT = Json { isLenient = true }

            private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

            /** Fabric: `"id": "range"` or `"id": ["range", "range"]`. */
            internal fun fabricMap(e: JsonElement?): Map<String, List<String>> {
                val o = e as? JsonObject ?: return emptyMap()
                val out = mutableMapOf<String, List<String>>()
                for ((id, value) in o) {
                    when (value) {
                        is JsonPrimitive -> if (value.isString) out[id] = listOf(value.content)
                        is JsonArray -> out[id] = value.mapNotNull { (it as? JsonPrimitive)?.content }.ifEmpty { listOf("*") }
                        else -> Unit
                    }
                }
                return out
            }

            /**
             * Quilt: `["id", {"id": …, "versions": …, "optional": …}]`. Optional entries, `unless` and
             * version objects (`any`/`all`) are left out.
             */
            internal fun quiltList(e: JsonElement?): Map<String, List<String>> {
                val out = mutableMapOf<String, List<String>>()
                for (item in e as? JsonArray ?: return out) {
                    if (item is JsonPrimitive && item.isString) { out[quiltId(item.content)] = listOf("*"); continue }
                    val o = item as? JsonObject ?: continue
                    val id = o.str("id") ?: continue
                    if ((o["optional"] as? JsonPrimitive)?.booleanOrNull == true || o["unless"] != null) continue
                    when (val v = o["versions"]) {
                        null -> out[quiltId(id)] = listOf("*")
                        is JsonPrimitive -> if (v.isString) out[quiltId(id)] = listOf(v.content)
                        is JsonArray -> out[quiltId(id)] = v.mapNotNull { (it as? JsonPrimitive)?.content }.ifEmpty { listOf("*") }
                        else -> Unit
                    }
                }
                return out
            }

            /** "org.example:mymod" → "mymod". */
            internal fun quiltId(s: String): String = s.substringAfterLast(':')
        }
    }
}

/** Something the loader will refuse at start-up. */
data class ModProblem(
    val kind: Kind,
    val mod: String,
    val modVersion: String?,
    val other: String,
    val otherVersion: String?,
    val requirement: String,
    /** The jars involved, as named in the mods folder. */
    val files: List<String>
) {
    enum class Kind {
        /** [mod] needs [other], which isn't installed. */
        MISSING,
        /** [mod] needs [other] in [requirement], and [otherVersion] is installed. */
        WRONG_VERSION,
        /** [mod] lists [other] (at [otherVersion]) as incompatible. */
        BREAKS,
        /** The same mod twice in the mods folder. */
        DUPLICATE
    }

    val description: String
        get() {
            val m = listOfNotNull(mod, modVersion).joinToString(" ")
            val o = listOfNotNull(other, otherVersion).joinToString(" ")
            return when (kind) {
                Kind.MISSING -> "$m needs $other${if (requirement == "*") "" else " $requirement"}, which isn't installed."
                Kind.WRONG_VERSION -> "$m needs $other $requirement, but $o is installed."
                Kind.BREAKS -> "$m doesn't work with $o (it marks $other $requirement as incompatible)."
                Kind.DUPLICATE -> "$mod is in the mods folder twice: ${files.joinToString(", ")}."
            }
        }

    override fun toString(): String = description
}

/**
 * A mod version as Fabric reads it ("0.9.3+mc26.3" → 0.9.3; "1.21-4.5" → 1.21 pre-release 4.5).
 * Versions that aren't of this form give null and are not compared.
 */
class ModVersion internal constructor(internal val core: List<Int>, internal val pre: List<String>?) : Comparable<ModVersion> {
    override fun compareTo(other: ModVersion): Int {
        for (i in 0 until maxOf(core.size, other.core.size)) {
            val x = core.getOrElse(i) { 0 }
            val y = other.core.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        val pa = pre
        val pb = other.pre
        if (pa == null && pb == null) return 0
        if (pa == null) return 1
        if (pb == null) return -1
        for (i in 0 until minOf(pa.size, pb.size)) {
            if (pa[i] == pb[i]) continue
            val x = pa[i].toIntOrNull()
            val y = pb[i].toIntOrNull()
            return when {
                x != null && y != null -> x.compareTo(y)
                x != null -> -1
                y != null -> 1
                else -> pa[i].compareTo(pb[i])
            }
        }
        return pa.size.compareTo(pb.size)
    }

    override fun equals(other: Any?): Boolean = other is ModVersion && compareTo(other) == 0
    override fun hashCode(): Int = core.dropLastWhile { it == 0 }.hashCode()

    companion object {
        fun parse(string: String): ModVersion? {
            var s = string.substringBefore('+')
            var pre: List<String>? = null
            val dash = s.indexOf('-')
            if (dash >= 0) {
                pre = s.substring(dash + 1).split(".")
                s = s.substring(0, dash)
            }
            val core = s.split(".").map { p -> if (p.isNotEmpty() && p.all { it.isDigit() }) p.toIntOrNull() ?: return null else return null }
            if (core.isEmpty()) return null
            return ModVersion(core, pre)
        }
    }
}

/** Fabric's version ranges: `*`, `=`, `>=`, `>`, `<=`, `<`, `^` (same major), `~` (same minor), `1.2.x` wildcards, several separated by spaces (all must hold). */
object VersionRange {
    /** Whether [version] is in any of [ranges]; null when something can't be read. */
    fun matchesAny(ranges: List<String>, version: String): Boolean? {
        val v = ModVersion.parse(version) ?: return null
        var unknown = false
        for (r in ranges) {
            when (matches(r, v)) {
                true -> return true
                null -> unknown = true
                false -> Unit
            }
        }
        return if (unknown) null else false
    }

    internal fun matches(range: String, v: ModVersion): Boolean? {
        val terms = range.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (terms.isEmpty()) return true
        for (t in terms) {
            val ok = matchesTerm(t, v) ?: return null
            if (!ok) return false
        }
        return true
    }

    internal fun matchesTerm(term: String, v: ModVersion): Boolean? {
        if (term == "*") return true
        var op = ""
        var rest = term
        for (candidate in listOf(">=", "<=", ">", "<", "=", "^", "~")) {
            if (rest.startsWith(candidate)) {
                op = candidate
                rest = rest.removePrefix(candidate)
                break
            }
        }
        if (rest == "*") return true
        // "1.2.x": everything that starts 1.2 (Fabric: >=1.2.0- <1.3.0-).
        val core = rest.substringBefore('+')
        val pieces = core.substringBefore('-').split(".")
        val w = pieces.indexOfFirst { it in setOf("x", "X", "*") }
        if (w >= 0) {
            if (op.isNotEmpty() && op != "=") return null
            val prefix = pieces.subList(0, w).mapNotNull { it.toIntOrNull() }
            if (prefix.size != w) return null
            return prefix.withIndex().all { (i, n) -> v.core.getOrElse(i) { 0 } == n }
        }
        val bound = ModVersion.parse(rest) ?: return null
        return when (op) {
            "", "=" -> v.compareTo(bound) == 0
            ">=" -> v >= bound
            ">" -> v > bound
            "<=" -> v <= bound
            "<" -> v < bound
            "^" -> v >= bound && v.core.first() == bound.core.first()
            "~" -> v >= bound && v.core.first() == bound.core.first() && v.core.getOrElse(1) { 0 } == bound.core.getOrElse(1) { 0 }
            else -> null
        }
    }
}
