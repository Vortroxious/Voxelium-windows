/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Ported from Voxelium for Mac, Sources/LauncherCore/Launch/JVMArguments.swift.
 */

package io.github.voxelium.core.launch

/**
 * Extra Java options typed for one version, such as `-XX:+UseZGC -Dfml.ignorePatchDiscrepancies=true`.
 * They go after Voxelium's memory options and before Minecraft's own, so an `-Xmx` here wins over
 * Settings → Game's memory (Java uses the last one).
 */
object JvmArguments {
    sealed class Problem(message: String) : Exception(message) {
        /** A quote was opened and not closed. */
        data object UnclosedQuote : Problem("A quote is not closed.") { private fun readResolve(): Any = UnclosedQuote }
        /** Not an option (doesn't start with "-"), so Java would take it for the main class. */
        data class NotAnOption(val arg: String) : Problem("\"$arg\" is not a Java option (options start with -).")
        /** Changes what Java runs, which would stop Minecraft from starting. */
        data class NotAllowed(val arg: String) : Problem("$arg can't be changed here: Voxelium sets it to start Minecraft.")
    }

    /** Options that pick what Java runs; Voxelium builds them from the version. */
    internal val RESERVED = setOf(
        "-cp", "-classpath", "--class-path", "-jar", "-m", "--module",
        "-p", "--module-path", "--add-modules", "-version", "--version", "-help", "-h", "-?"
    )

    /**
     * Splits [text] like a shell does for plain words: spaces separate, "double" or 'single' quotes
     * keep spaces in one argument, and a backslash escapes the next character (inside double
     * quotes only before `"` or `\`, so Windows paths like "C:\Program Files\x" stay as typed).
     */
    fun split(text: String): List<String> {
        val out = mutableListOf<String>()
        val current = StringBuilder()
        var inWord = false
        var quote: Char? = null
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            val q = quote
            if (q != null) {
                when {
                    ch == q -> quote = null
                    ch == '\\' && q == '"' && i + 1 < text.length && text[i + 1] in "\"\\" -> { current.append(text[i + 1]); i++ }
                    else -> current.append(ch)
                }
            } else when (ch) {
                '"', '\'' -> { quote = ch; inWord = true }
                ' ', '\t', '\n', '\r' -> if (inWord) { out.add(current.toString()); current.clear(); inWord = false }
                else -> { current.append(ch); inWord = true }
            }
            i++
        }
        if (quote != null) throw Problem.UnclosedQuote
        if (inWord) out.add(current.toString())
        return out
    }

    /** The arguments in [text], or the first problem with them. */
    fun parse(text: String): List<String> {
        val args = split(text)
        for (a in args) {
            if (!a.startsWith("-")) throw Problem.NotAnOption(a)
            val name = a.substringBefore('=')
            if (name in RESERVED) throw Problem.NotAllowed(name)
        }
        return args
    }

    /** The arguments to start with: none when the text has a problem, so a typo never stops the game. */
    fun forLaunch(text: String?): List<String> = runCatching { parse(text ?: "") }.getOrDefault(emptyList())
}
