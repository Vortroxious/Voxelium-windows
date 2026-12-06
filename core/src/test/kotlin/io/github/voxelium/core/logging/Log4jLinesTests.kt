/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.voxelium.core.logging

import org.junit.Assert.assertEquals
import org.junit.Test

class Log4jLinesTests {
    private fun feed(text: String): List<String> {
        val l = Log4jLines()
        return text.split("\n").flatMap { l.feed(it) }
    }

    @Test
    fun eventsBecomeReadableLines() {
        val out = feed(
            """
            <log4j:Event logger="ewu" timestamp="1" level="WARN" thread="Render thread">
              <log4j:Message><![CDATA[Missing sound for event: minecraft:item.goat_horn.play]]></log4j:Message>
            </log4j:Event>
            Exception in thread "main" java.lang.Error
            """.trimIndent()
        )
        assertEquals(listOf("[WARN] Render thread: Missing sound for event: minecraft:item.goat_horn.play", "Exception in thread \"main\" java.lang.Error"), out)
    }

    @Test
    fun throwablesFollowTheirEvent() {
        val out = feed(
            "<log4j:Event level=\"ERROR\" thread=\"main\">\r\n<log4j:Message><![CDATA[Crash]]></log4j:Message>\r\n" +
                "<log4j:Throwable><![CDATA[java.lang.RuntimeException: boom\r\n\tat a.b(c.java:1)\r\n]]></log4j:Throwable>\r\n</log4j:Event>"
        )
        assertEquals(listOf("[ERROR] main: Crash", "java.lang.RuntimeException: boom", "\tat a.b(c.java:1)", ""), out)
    }
}
