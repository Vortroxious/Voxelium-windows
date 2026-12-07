/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Ported from Voxelium for Mac, Sources/LauncherCore/Launch/GameProcess.swift. Windows: the game
 * runs on `javaw.exe` (no console window), and a command line longer than Windows allows has its
 * Java options moved into an @argfile (Java 9+).
 */

package io.github.voxelium.core.launch

import io.github.voxelium.core.logging.Log4jLines
import io.github.voxelium.core.runtime.JavaRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/** The exact command that starts Minecraft: `javaw <jvm args> <main class> <game args>`. */
data class GameCommand(
    val executable: File,
    val arguments: List<String>,
    val environment: Map<String, String>,
    val workingDirectory: File,
    /** Environment variables to remove from the inherited environment. */
    val removedEnvironment: Set<String> = emptySet()
) {
    /** The command line with the access token hidden, for logs and the Logs page. */
    fun redacted(secrets: List<String>): String {
        val hide = secrets.filter { it.isNotEmpty() && it != "0" }
        return (listOf(executable.path) + arguments).joinToString(" ") { arg -> hide.fold(arg) { a, s -> a.replace(s, "<hidden>") } }
    }

    /** About how long the Windows command line is (CreateProcess allows 32,767 characters). */
    val commandLineLength: Int get() = executable.path.length + 3 + arguments.sumOf { it.length + 3 }
}

sealed class GameCommandException(message: String) : Exception(message) {
    data class MissingFiles(val files: List<File>) :
        GameCommandException("${files.size} game files are missing (first: ${files.firstOrNull()?.name ?: "?"}). Install the version again.")
    data class JavaTooOld(val needed: Int, val found: Int) : GameCommandException("This version needs Java $needed, but Java $found was chosen.")
    data class TooLong(val length: Int) :
        GameCommandException("The game's command line is too long for Windows ($length characters). Move Voxelium's data to a shorter folder.")
}

object GameCommandBuilder {
    /** CreateProcess's limit is 32,767 characters; stay well under it. */
    const val MAX_COMMAND_LINE = 30_000

    /**
     * Builds the launch command for [plan] on [java]. [maxMemoryMB] becomes -Xmx (and a quarter of it
     * -Xms). [userJvm] is the version's own Java arguments: after Voxelium's (so `-Xmx` there wins) and
     * before Minecraft's. When the command line would be too long for Windows, the Java options
     * (classpath included; never the token, which is a game argument) go into [argFile].
     */
    fun command(
        plan: LaunchPlan,
        java: JavaRuntime,
        gameDirectory: File,
        maxMemoryMB: Int,
        userJvm: List<String> = emptyList(),
        argFile: File? = null,
        maxCommandLine: Int = MAX_COMMAND_LINE
    ): GameCommand {
        if (plan.missingFiles.isNotEmpty()) throw GameCommandException.MissingFiles(plan.missingFiles)
        val need = plan.requiredJavaMajor
        if (need != null && java.majorVersion < need) throw GameCommandException.JavaTooOld(need, java.majorVersion)
        val memory = listOf("-Xmx${maxMemoryMB}m", "-Xms${maxOf(512, maxMemoryMB / 4)}m")
        // Without a console, Java 18+ writes System.out in the PC's ANSI code page; ask for UTF-8 so
        // the Logs page shows every character (older Java ignores these properties).
        val encoding = listOf("-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8")
        val jvm = memory + encoding + userJvm + plan.jvmArguments
        var command = GameCommand(
            executable = java.executable,
            arguments = jvm + plan.mainClass + plan.gameArguments,
            // A JAVA_TOOL_OPTIONS or _JAVA_OPTIONS set on the PC would change the game's JVM silently.
            environment = mapOf("JAVA_HOME" to java.home.path),
            workingDirectory = gameDirectory,
            removedEnvironment = setOf("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS")
        )
        if (command.commandLineLength > maxCommandLine) {
            // Java 8's launcher has no @argfiles.
            if (argFile == null || java.majorVersion < 9) throw GameCommandException.TooLong(command.commandLineLength)
            argFile.parentFile?.mkdirs()
            argFile.writeText(ArgFile.format(jvm))
            command = command.copy(arguments = listOf("@${argFile.path}", plan.mainClass) + plan.gameArguments)
            if (command.commandLineLength > maxCommandLine) throw GameCommandException.TooLong(command.commandLineLength)
        }
        return command
    }
}

/** Java's @argfile format (JDK 9+): one argument per line, quoted, with `\` and `"` escaped. */
object ArgFile {
    fun format(args: List<String>): String = args.joinToString("\n", postfix = "\n") { arg ->
        "\"" + arg.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r") + "\""
    }
}

/**
 * A running game: its raw output goes to [logFile]; readable lines (log4j XML turned into
 * "[LEVEL] thread: message") go to `onLine` and [recentLines]. Each of [secrets] (the access
 * token) is replaced with `<hidden>` first: older versions print their session ID, and the
 * log is a file players share when they ask for help.
 */
class GameProcess(val command: GameCommand, val logFile: File, private val secrets: List<String> = emptyList()) {
    private val hide = secrets.filter { it.length >= 8 }

    private val lock = Any()
    private val log4j = Log4jLines()
    private val tail = ArrayDeque<String>()
    private var process: Process? = null
    private var reader: Thread? = null

    /** The last [TAIL_LINES] lines of output (for the game-ended sheet and the Logs page). */
    val recentLines: List<String> get() = synchronized(lock) { tail.toList() }

    val pid: Long? get() = process?.pid()

    val isRunning: Boolean get() = process?.isAlive == true

    fun start(onLine: ((String) -> Unit)? = null) {
        logFile.parentFile?.mkdirs()
        command.workingDirectory.mkdirs()
        val builder = ProcessBuilder(listOf(command.executable.path) + command.arguments)
            .directory(command.workingDirectory)
            .redirectErrorStream(true)
            .redirectInput(ProcessBuilder.Redirect.from(File(if (File.separatorChar == '\\') "NUL" else "/dev/null")))
        val env = builder.environment()
        command.removedEnvironment.forEach { env.remove(it) }
        env.putAll(command.environment)
        val p = builder.start()
        process = p
        val out = logFile.outputStream()
        reader = Thread({
            out.use { file ->
                p.inputStream.bufferedReader(Charsets.UTF_8).use { input ->
                    // Read raw lines so the log file keeps them as Java wrote them.
                    while (true) {
                        val line = hideSecrets(input.readLine() ?: break)
                        file.write((line + "\n").toByteArray(Charsets.UTF_8))
                        val shown = synchronized(lock) { log4j.feed(line).also { remember(it) } }
                        shown.forEach { onLine?.invoke(it) }
                    }
                }
            }
        }, "game-output").apply { isDaemon = true; start() }
    }

    /** Waits for the game to exit (and its output to be read) and returns the exit code. */
    suspend fun waitForExit(): Int = withContext(Dispatchers.IO) {
        val p = process ?: error("not started")
        val code = p.waitFor()
        reader?.join(5000)
        code
    }

    /**
     * Stops the game. Windows has no gentle signal for a windowless process: Java's destroy() ends it
     * at once (TerminateProcess), so the world may lose its last unsaved seconds; the game's own
     * Save and Quit is the gentle way.
     */
    fun terminate(graceMillis: Long = 3000) {
        val p = process ?: return
        if (!p.isAlive) return
        p.destroy()
        if (!p.waitFor(graceMillis, TimeUnit.MILLISECONDS)) p.destroyForcibly()
    }

    private fun hideSecrets(line: String): String = hide.fold(line) { text, secret -> text.replace(secret, "<hidden>") }

    private fun remember(lines: List<String>) {
        tail.addAll(lines)
        while (tail.size > TAIL_LINES) tail.removeFirst()
    }

    companion object {
        const val TAIL_LINES = 400
    }
}
