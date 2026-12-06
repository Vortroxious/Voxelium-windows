/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Ported from Voxelium for Mac, Tests/LauncherCoreTests/ModCheckTests.swift.
 */

package io.github.voxelium.core.content

import io.github.voxelium.core.TempDir
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ModCheckTests {
    private val env = ModCheck.Environment("fabric", "0.20.1", "26.3")

    private fun zip(entries: List<Pair<String, ByteArray>>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z -> for ((n, d) in entries) { z.putNextEntry(ZipEntry(n)); z.write(d); z.closeEntry() } }
        return out.toByteArray()
    }

    private fun fabricJar(json: String, nested: List<Pair<String, ByteArray>> = emptyList()) =
        zip(listOf("fabric.mod.json" to json.toByteArray()) + nested)

    private fun TempDir.mods(jars: Map<String, ByteArray>): File {
        val d = File(dir, "mods").apply { mkdirs() }
        for ((n, b) in jars) File(d, n).writeBytes(b)
        return d
    }

    // The pair that failed on 2026-12-04 on the Mac: Sodium 0.9.3 breaks every Iris up to 1.12.0.
    private fun sodium(version: String) = fabricJar(
        """{"id":"sodium","name":"Sodium","version":"$version+mc26.3",
           "depends":{"minecraft":"26.3.x","fabricloader":">=0.16.0","fabric-api-base":"*"},
           "breaks":{"iris":"${if (version == "0.9.3") "<=1.12.0" else "<=1.11.2"}","embeddium":"*"},
           "jars":[{"file":"META-INF/jars/fabric-api-base.jar"}]}""",
        listOf("META-INF/jars/fabric-api-base.jar" to fabricJar("""{"id":"fabric-api-base","version":"2.0.6+fcdff87f02"}"""))
    )

    private fun iris(version: String) = fabricJar(
        """{"id":"iris","name":"Iris","version":"$version+mc26.3","depends":{"fabricloader":">=0.12.3","sodium":["0.9.x"]}}"""
    )

    @Test
    fun sodium093BreaksIris1117() = TempDir().use { tmp ->
        val problems = ModCheck.problems(tmp.mods(mapOf("sodium.jar" to sodium("0.9.3"), "iris.jar" to iris("1.11.7"))), env)
        assertEquals(listOf(ModProblem.Kind.BREAKS), problems.map { it.kind })
        assertEquals("Sodium 0.9.3+mc26.3 doesn't work with Iris 1.11.7+mc26.3 (it marks Iris <=1.12.0 as incompatible).", problems[0].description)
        assertEquals(listOf("sodium.jar", "iris.jar"), problems[0].files)
    }

    @Test
    fun sodium092WithIrisIsFine() = TempDir().use { tmp ->
        assertTrue(ModCheck.problems(tmp.mods(mapOf("sodium.jar" to sodium("0.9.2"), "iris.jar" to iris("1.11.7"))), env).isEmpty())
    }

    @Test
    fun missingAndWrongVersions() = TempDir().use { tmp ->
        val dir = tmp.mods(mapOf(
            "iris.jar" to iris("1.11.7"),
            "old.jar" to fabricJar("""{"id":"old","name":"Old","version":"1.0","depends":{"minecraft":"~1.21.11","fabricloader":">=0.99"}}""")
        ))
        assertEquals(setOf(
            "Iris 1.11.7+mc26.3 needs sodium 0.9.x, which isn't installed.",
            "Old 1.0 needs Minecraft ~1.21.11, but Minecraft 26.3 is installed.",
            "Old 1.0 needs fabricloader >=0.99, but fabricloader 0.20.1 is installed."
        ), ModCheck.problems(dir, env).map { it.description }.toSet())
    }

    @Test
    fun providedNestedAndBuiltinIdsCount() = TempDir().use { tmp ->
        val api = fabricJar(
            """{"id":"fabric-api","version":"0.141.0+26.3","provides":["fabric"],"jars":[{"file":"META-INF/jars/rendering.jar"}]}""",
            listOf("META-INF/jars/rendering.jar" to fabricJar("""{"id":"fabric-rendering-v1","version":"5.1.0"}"""))
        )
        val user = fabricJar("""{"id":"user","version":"1.0","depends":{"fabric":"*","fabric-rendering-v1":">=5","mixinextras":">=0.4","java":">=21"}}""")
        assertTrue(ModCheck.problems(tmp.mods(mapOf("api.jar" to api, "user.jar" to user)), env).isEmpty())
    }

    @Test
    fun disabledJarsAndDuplicates() = TempDir().use { tmp ->
        val problems = ModCheck.problems(tmp.mods(mapOf("a.jar" to iris("1.11.7"), "b.jar" to iris("1.11.6"), "sodium.jar.disabled" to sodium("0.9.3"))), env)
        assertEquals(setOf(ModProblem.Kind.DUPLICATE, ModProblem.Kind.MISSING), problems.map { it.kind }.toSet())
        assertTrue(problems.any { it.description == "Iris is in the mods folder twice: a.jar, b.jar." })
    }

    @Test
    fun snapshotsAndUnreadableVersionsAreLetThrough() = TempDir().use { tmp ->
        val snapshot = ModCheck.Environment("fabric", "0.20.1", "26.4-snapshot-2")
        val odd = fabricJar("""{"id":"odd","version":"${'$'}{version}","depends":{"minecraft":"26.3.x"}}""")
        val user = fabricJar("""{"id":"user","version":"1","depends":{"odd":">=2"},"breaks":{"odd":"*"}}""")
        assertTrue(ModCheck.problems(tmp.mods(mapOf("odd.jar" to odd, "user.jar" to user)), snapshot).isEmpty())
    }

    @Test
    fun quiltMetadata() = TempDir().use { tmp ->
        val q = """{"quilt_loader":{"id":"qmod","version":"2.0.0","metadata":{"name":"Q Mod"},
            "depends":["quilt_loader",{"id":"org.example:needed","versions":">=1.0"},{"id":"maybe","optional":true}],
            "breaks":[{"id":"iris","versions":"<1.12"}]}}"""
        val dir = tmp.mods(mapOf("q.jar" to zip(listOf("quilt.mod.json" to q.toByteArray())), "iris.jar" to iris("1.11.7")))
        assertEquals(setOf(
            "Q Mod 2.0.0 needs needed >=1.0, which isn't installed.",
            "Q Mod 2.0.0 doesn't work with Iris 1.11.7+mc26.3 (it marks Iris <1.12 as incompatible).",
            "Iris 1.11.7+mc26.3 needs sodium 0.9.x, which isn't installed."
        ), ModCheck.problems(dir, ModCheck.Environment("quilt", "0.29.0", "26.3")).map { it.description }.toSet())
    }

    @Test
    fun fabricVersionRanges() {
        fun m(range: String, v: String) = VersionRange.matchesAny(listOf(range), v)
        assertEquals(true, m("*", "1.0"))
        assertEquals(true, m("0.9.x", "0.9.3+mc26.3")); assertEquals(false, m("0.9.x", "0.10.0"))
        assertEquals(true, m("26.3.x", "26.3"))
        assertEquals(true, m("<=1.12.0", "1.11.7+mc26.3")); assertEquals(false, m("<=1.12.0", "1.12.1"))
        assertEquals(true, m(">=0.16.0", "0.20.1")); assertEquals(false, m(">0.20.1", "0.20.1"))
        assertEquals(true, m("^1.2.3", "1.9.0")); assertEquals(false, m("^1.2.3", "2.0.0"))
        assertEquals(true, m("~1.2.3", "1.2.9")); assertEquals(false, m("~1.2.3", "1.3.0"))
        assertEquals(true, m(">=1.0 <2.0", "1.5")); assertEquals(false, m(">=1.0 <2.0", "2.0"))
        assertEquals(true, m("1.0.0", "1.0"))
        // Pre-releases come before their release.
        assertEquals(true, m("<2.0.2-1.21.2", "2.0.2-1.21.1")); assertEquals(true, m("<2.0.2", "2.0.2-beta")); assertEquals(false, m("<2.0.2", "2.0.2"))
        assertEquals(false, m("<=3.4.0-fabric", "3.4.0"))
        // Unreadable versions or ranges: unknown, not a problem.
        assertNull(m(">=1.0", "\${version}")); assertNull(m(">=x.y", "1.0"))
        assertEquals(true, VersionRange.matchesAny(listOf("<1.0", "1.5.x"), "1.5.2"))
    }
}
