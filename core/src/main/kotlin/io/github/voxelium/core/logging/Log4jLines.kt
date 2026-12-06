/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Ported from Voxelium for Mac, Sources/LauncherCore/Logging/Log4jLines.swift.
 */

package io.github.voxelium.core.logging

/**
 * Turns Minecraft's log4j XML output (the launcher layout in Mojang's `client-*.xml` log config)
 * into readable lines: "[WARN] Render thread: message". Lines that are not part of an event (JVM
 * output, crash dumps) pass through. Feed it one line at a time; it returns the lines to show.
 */
class Log4jLines {
    private var level = ""
    private var thread = ""
    private var inEvent = false
    private var message: String? = null
    private var throwable = mutableListOf<String>()
    private var inThrowable = false

    fun feed(raw: String): List<String> {
        val line = raw.trim(' ', '\t', '\r')
        if (line.startsWith("<log4j:Event")) {
            inEvent = true
            level = attribute("level", line) ?: ""
            thread = attribute("thread", line) ?: ""
            message = null
            throwable = mutableListOf()
            return emptyList()
        }
        if (!inEvent) {
            val plain = raw.trimEnd('\r')
            return if (plain.isEmpty()) emptyList() else listOf(plain)
        }
        if (line.startsWith("</log4j:Event>")) {
            inEvent = false
            return listOf("[$level] ${if (thread.isEmpty()) "" else "$thread: "}${message ?: ""}") + throwable
        }
        if (line.startsWith("<log4j:Message>")) {
            message = cdata(line)
            return emptyList()
        }
        if (line.startsWith("<log4j:Throwable>")) {
            inThrowable = true
            cdataStart(line)?.let { throwable.add(it) }
            if (line.endsWith(THROWABLE_END)) inThrowable = false
            return emptyList()
        }
        if (inThrowable) {
            val plain = raw.trimEnd('\r')
            if (line.endsWith(THROWABLE_END)) {
                inThrowable = false
                throwable.add(plain.removeSuffix(THROWABLE_END))
            } else {
                throwable.add(plain)
            }
        }
        return emptyList()
    }

    companion object {
        private const val THROWABLE_END = "]]></log4j:Throwable>"

        internal fun attribute(name: String, line: String): String? {
            val start = line.indexOf("$name=\"").takeIf { it >= 0 } ?: return null
            val from = start + name.length + 2
            val end = line.indexOf('"', from).takeIf { it >= 0 } ?: return null
            return line.substring(from, end)
        }

        internal fun cdata(line: String): String? {
            val a = line.indexOf("<![CDATA[").takeIf { it >= 0 } ?: return null
            val b = line.lastIndexOf("]]>")
            val from = a + "<![CDATA[".length
            return if (b >= from) line.substring(from, b) else null
        }

        internal fun cdataStart(line: String): String? {
            val a = line.indexOf("<![CDATA[").takeIf { it >= 0 } ?: return null
            return line.substring(a + "<![CDATA[".length).removeSuffix(THROWABLE_END)
        }
    }
}
