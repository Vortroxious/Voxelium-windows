/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.voxelium.core.launch

import io.github.voxelium.core.Fixture
import io.github.voxelium.core.TempDir
import io.github.voxelium.core.config.LauncherSettings
import io.github.voxelium.core.download.FileHash
import io.github.voxelium.core.logging.Logger
import io.github.voxelium.core.runtime.JavaRuntime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.util.jar.Attributes
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream
import java.util.jar.Manifest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.tools.ToolProvider

class JvmArgumentsTests {
    @Test
    fun splitsLikeAShellButKeepsWindowsPaths() {
        assertEquals(listOf("-XX:+UseZGC", "-Dfml.ignorePatchDiscrepancies=true"), JvmArguments.parse("  -XX:+UseZGC   -Dfml.ignorePatchDiscrepancies=true "))
        assertEquals(listOf("-Djava.io.tmpdir=C:\\Temp\\mc"), JvmArguments.parse("-Djava.io.tmpdir=C:\\Temp\\mc"))
        assertEquals(listOf("-Dx=C:\\Program Files\\a"), JvmArguments.parse("\"-Dx=C:\\Program Files\\a\""))
        assertEquals(listOf("-Dq=say \"hi\""), JvmArguments.parse("'-Dq=say \"hi\"'"))
    }

    @Test
    fun problemsAreNamed() {
        assertEquals(JvmArguments.Problem.UnclosedQuote, runCatching { JvmArguments.parse("\"-Xmx2G") }.exceptionOrNull())
        assertEquals(JvmArguments.Problem.NotAnOption("Xmx2G"), runCatching { JvmArguments.parse("Xmx2G") }.exceptionOrNull())
        assertEquals(JvmArguments.Problem.NotAllowed("-cp"), runCatching { JvmArguments.parse("-cp x.jar") }.exceptionOrNull())
        assertEquals(emptyList<String>(), JvmArguments.forLaunch("-jar evil.jar"))
    }

    @Test
    fun settingsKeepEachVersionsArguments() {
        val s = LauncherSettings().withJvmArguments("1.21.11", "  -XX:+UseZGC ")
        assertEquals("-XX:+UseZGC", s.jvmArgumentsText("1.21.11"))
        assertEquals("", s.withJvmArguments("1.21.11", " ").jvmArgumentsText("1.21.11"))
    }
}

class GameCommandTests {
    private fun runtime(dir: File, major: Int): JavaRuntime {
        val home = File(dir, "temurin-$major-jre")
        File(home, "bin").mkdirs()
        File(home, "bin/javaw.exe").writeText("exe")
        return JavaRuntime("temurin-$major-jre", home, "$major.0.1", major, "Windows", "amd64")
    }

    private fun plan(cp: Int = 2, java: Int? = 17) = LaunchPlan(
        mainClass = "net.minecraft.client.main.Main",
        classpath = emptyList(),
        jvmArguments = listOf("-Djava.library.path=C:\\Users\\Steve Smith\\natives", "-cp", (1..cp).joinToString(";") { "C:\\libs\\lib-$it.jar" }),
        gameArguments = listOf("--username", "Steve", "--accessToken", "TOKEN123"),
        requiredJavaMajor = java,
        missingFiles = emptyList()
    )

    @Test
    fun commandOrderAndEnvironment() {
        TempDir().use { tmp ->
            val java = runtime(tmp.dir, 17)
            val c = GameCommandBuilder.command(plan(), java, tmp.paths.gameDir, 4096, userJvm = listOf("-Xmx6G"))
            assertEquals("javaw.exe", c.executable.name)
            assertEquals(listOf("-Xmx4096m", "-Xms1024m", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8", "-Xmx6G"), c.arguments.take(5))
            assertEquals("net.minecraft.client.main.Main", c.arguments[c.arguments.indexOf("--username") - 1])
            assertEquals(java.home.path, c.environment["JAVA_HOME"])
            assertTrue("JAVA_TOOL_OPTIONS" in c.removedEnvironment && "_JAVA_OPTIONS" in c.removedEnvironment)
            assertFalse(c.redacted(listOf("TOKEN123")).contains("TOKEN123"))
        }
    }

    @Test
    fun javaAndFilesAreChecked() {
        TempDir().use { tmp ->
            assertEquals(GameCommandException.JavaTooOld(21, 17),
                runCatching { GameCommandBuilder.command(plan(java = 21), runtime(tmp.dir, 17), tmp.dir, 2048) }.exceptionOrNull())
            val missing = plan().copy(missingFiles = listOf(File("a.jar")))
            assertTrue(runCatching { GameCommandBuilder.command(missing, runtime(tmp.dir, 17), tmp.dir, 2048) }.exceptionOrNull() is GameCommandException.MissingFiles)
        }
    }

    @Test
    fun longCommandLinesUseAnArgFile() {
        TempDir().use { tmp ->
            val argFile = File(tmp.dir, "versions/x/voxelium-jvm-args.txt")
            val c = GameCommandBuilder.command(plan(cp = 400), runtime(tmp.dir, 21), tmp.dir, 2048, argFile = argFile, maxCommandLine = 8000)
            assertEquals("@" + argFile.path, c.arguments[0])
            assertEquals("net.minecraft.client.main.Main", c.arguments[1])
            assertTrue(c.commandLineLength < 8000)
            val text = argFile.readText()
            assertTrue(text.contains("\"-Djava.library.path=C:\\\\Users\\\\Steve Smith\\\\natives\""))
            // The token stays out of the file.
            assertFalse(text.contains("TOKEN123"))
            // Java 8 can't read @argfiles.
            assertTrue(runCatching { GameCommandBuilder.command(plan(cp = 400, java = 8), runtime(tmp.dir, 8), tmp.dir, 2048, argFile = argFile, maxCommandLine = 8000) }
                .exceptionOrNull() is GameCommandException.TooLong)
        }
    }

    @Test
    fun argFileQuoting() {
        assertEquals("\"a b\"\n\"C:\\\\x\"\n\"say \\\"hi\\\"\"\n", ArgFile.format(listOf("a b", "C:\\x", "say \"hi\"")))
    }
}

class GameProcessTests {
    /** The JDK running the tests stands in for the game's Java. */
    private val hostJava: JavaRuntime get() {
        val home = File(System.getProperty("java.home"))
        return JavaRuntime("host", home, System.getProperty("java.version"), Runtime.version().feature(), null, null)
    }

    @Test
    fun capturesOutputAndExitCode() = runBlocking {
        TempDir().use { tmp ->
            val cmd = GameCommand(hostJava.executable, listOf("-XshowSettings:properties", "-version"), emptyMap(), tmp.dir)
            val log = File(tmp.dir, "logs/game.log")
            val lines = mutableListOf<String>()
            val game = GameProcess(cmd, log)
            game.start { synchronized(lines) { lines.add(it) } }
            assertEquals(0, game.waitForExit())
            assertTrue(game.recentLines.any { it.contains("java.version") })
            assertTrue(synchronized(lines) { lines.any { it.contains("java.version") } })
            assertTrue(log.readText().contains("java.home"))
            assertFalse(game.isRunning)
        }
    }

    @Test
    fun hidesTheAccessTokenInTheGameLog() = runBlocking {
        TempDir().use { tmp ->
            val token = "eyJhbGciOiJSUzI1NiJ9.secret-token-value"
            // -Dtoken=… shows up in -XshowSettings:properties, as an old version's "(Session ID is token:…)" would.
            val cmd = GameCommand(hostJava.executable, listOf("-Dvxl.session=token:$token:0123", "-XshowSettings:properties", "-version"), emptyMap(), tmp.dir)
            val log = File(tmp.dir, "game.log")
            val game = GameProcess(cmd, log, secrets = listOf(token))
            game.start()
            assertEquals(0, game.waitForExit())
            val text = log.readText()
            assertTrue(text.contains("vxl.session = token:<hidden>:0123"))
            assertFalse(text.contains(token))
            assertFalse(game.recentLines.any { it.contains(token) })
        }
    }

    @Test
    fun terminateStopsTheGame() = runBlocking {
        TempDir().use { tmp ->
            val src = File(tmp.dir, "src/Sleep.java").apply { parentFile.mkdirs(); writeText("public class Sleep { public static void main(String[] a) throws Exception { System.out.println(\"up\"); Thread.sleep(60000); } }") }
            val classes = File(tmp.dir, "classes").apply { mkdirs() }
            assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "-d", classes.path, src.path))
            val game = GameProcess(GameCommand(hostJava.executable, listOf("-cp", classes.path, "Sleep"), emptyMap(), tmp.dir), File(tmp.dir, "g.log"))
            game.start()
            Thread.sleep(500)
            assertTrue(game.isRunning)
            game.terminate()
            assertTrue(game.waitForExit() != 0)
        }
    }
}

class ForgeProcessorsTests {
    /** A processor jar whose Main copies args[0] to args[1]. */
    private fun tool(dir: File): File {
        val src = File(dir, "src/Copy.java").apply { parentFile.mkdirs(); writeText(
            "import java.nio.file.*; public class Copy { public static void main(String[] a) throws Exception { if (a[0].equals(\"fail\")) System.exit(3); Files.copy(Paths.get(a[0]), Paths.get(a[1]), StandardCopyOption.REPLACE_EXISTING); } }"
        ) }
        val classes = File(dir, "classes").apply { mkdirs() }
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "-d", classes.path, src.path))
        val manifest = Manifest().apply { mainAttributes[Attributes.Name.MANIFEST_VERSION] = "1.0"; mainAttributes[Attributes.Name.MAIN_CLASS] = "Copy" }
        val jar = File(dir, "tool.jar")
        JarOutputStream(jar.outputStream(), manifest).use { j ->
            j.putNextEntry(JarEntry("Copy.class"))
            j.write(File(classes, "Copy.class").readBytes())
            j.closeEntry()
        }
        return jar
    }

    private val hostJava = JavaRuntime("host", File(System.getProperty("java.home")), System.getProperty("java.version"), Runtime.version().feature(), null, null)

    @Test
    fun runsEachStepOnceAndChecksOutputs() = runBlocking {
        TempDir().use { tmp ->
            val jar = tool(tmp.dir)
            val input = File(tmp.dir, "in.bin").apply { writeText("patched") }
            val output = File(tmp.dir, "out dir/patched.jar")
            output.parentFile.mkdirs()
            val plan = File(tmp.dir, "voxelium-processors.txt")
            plan.writeText("processor copy\njar ${jar.path}\narg ${input.path}\narg ${output.path}\nout ${output.path} ${FileHash.sha1("patched".toByteArray())}\nend\n")
            val steps = mutableListOf<String>()
            ForgeProcessors.run(plan, hostJava, File(tmp.dir, "logs/setup.log")) { i, n, name -> steps.add("$i/$n $name") }
            assertEquals("patched", output.readText())
            assertEquals(listOf("1/1 copy"), steps)
            assertTrue(ForgeInstaller.processorsDone(plan))
            // A second run sees the output in place.
            ForgeProcessors.run(plan, hostJava, File(tmp.dir, "logs/setup.log"))
            assertTrue(File(tmp.dir, "logs/setup.log").readText().contains("already done"))
        }
    }

    @Test
    fun failuresNameTheStep() = runBlocking {
        TempDir().use { tmp ->
            val jar = tool(tmp.dir)
            val plan = File(tmp.dir, "plan.txt").apply { writeText("processor binpatch\njar ${jar.path}\narg fail\narg x\nend\n") }
            try {
                ForgeProcessors.run(plan, hostJava, File(tmp.dir, "setup.log"))
                fail("expected Failed")
            } catch (e: ForgeProcessors.Failure.Failed) {
                assertEquals("binpatch", e.name)
                assertEquals(3, e.status)
            }
            assertFalse(ForgeInstaller.processorsDone(plan))
        }
    }
}

class GameLauncherTests {
    private fun zip(file: File, entries: Map<String, String>) {
        file.parentFile.mkdirs()
        ZipOutputStream(file.outputStream()).use { z ->
            for ((n, t) in entries) { z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() }
        }
    }

    @Test
    fun preparesALegacyVersion() = runBlocking {
        TempDir().use { tmp ->
            val paths = tmp.paths
            paths.versionDir("1.12.2").mkdirs()
            paths.versionJson("1.12.2").writeText(Fixture.text("1.12.2"))
            val launcher = GameLauncher(paths, log = Logger())
            // Every file the version needs is "installed".
            val v = VersionResolver(paths).resolve("1.12.2").info
            val files = GameFilePlanner(paths)
            for (item in files.installItems(v)) {
                if (item.destination.name.endsWith("-natives-windows.jar")) zip(item.destination, mapOf("lwjgl64.dll" to "dll", "META-INF/MANIFEST.MF" to "m"))
                else item.destination.apply { parentFile.mkdirs(); writeText("x") }
            }
            // Java 8, installed.
            File(paths.runtimesDir, "temurin-8-jre/bin").mkdirs()
            File(paths.runtimesDir, "temurin-8-jre/release").writeText("JAVA_VERSION=\"1.8.0_472\"\n")
            File(paths.runtimesDir, "temurin-8-jre/bin/javaw.exe").writeText("exe")

            val identity = LaunchIdentity("Steve", "0123", "TOKEN123", "msa", "1")
            val prepared = launcher.prepare("1.12.2", identity, 2048, installJava = false)
            assertEquals("javaw.exe", prepared.command.executable.name)
            assertEquals(8, prepared.java.majorVersion)
            assertEquals("net.minecraft.client.main.Main", prepared.plan.mainClass)
            assertTrue(prepared.command.arguments.contains("-Djava.library.path=" + paths.nativesDir("1.12.2").path))
            assertEquals("dll", File(paths.nativesDir("1.12.2"), "lwjgl64.dll").readText())
            assertEquals(paths.gameDir, prepared.command.workingDirectory)
            assertFalse(prepared.command.redacted(prepared.secrets).contains("TOKEN123"))
        }
    }
}
