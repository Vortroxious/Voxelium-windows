/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.voxelium.windows.platform

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.net.InetSocketAddress

/**
 * The sign-in window against a local stand-in for login.live.com, in a headless Edge or Chrome.
 * Skipped where neither is installed. Each way Microsoft can send the window to the
 * `ms-xal-…://` callback must be caught.
 */
class SignInWindowTests {
    private lateinit var server: HttpServer
    private lateinit var base: String
    private var browser: File? = null

    private val callback = "ms-xal-00000000402b5328://auth/?code="
    private fun isCallback(url: String) = url.startsWith("ms-xal-00000000402b5328:")

    @Before
    fun start() {
        browser = SignInWindow.findBrowser()
        assumeTrue("Edge or Chrome is needed", browser != null)
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        fun page(path: String, status: Int, body: String = "", location: String? = null) = server.createContext(path) { ex ->
            location?.let { ex.responseHeaders.add("Location", it) }
            ex.responseHeaders.add("Content-Type", "text/html")
            val bytes = body.toByteArray()
            ex.sendResponseHeaders(status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
            if (bytes.isNotEmpty()) ex.responseBody.use { it.write(bytes) } else ex.close()
        }
        page("/redirect", 302, location = "${callback}FROM-REDIRECT")
        page("/script", 200, "<script>setTimeout(function(){location.href='${callback}FROM-SCRIPT'},200)</script>")
        page("/form", 200, "<form method=post action=/post></form><script>document.forms[0].submit()</script>")
        page("/post", 302, location = "${callback}FROM-FORM")
        page("/two-hops", 302, location = "/redirect")
        page("/never", 200, "<p>Waiting</p>")
        server.start()
        base = "http://127.0.0.1:${server.address.port}"
    }

    @After
    fun stop() {
        if (::server.isInitialized) server.stop(0)
    }

    private fun signIn(path: String): SignInWindow.Outcome = runBlocking {
        withTimeout(60_000) { SignInWindow(browser!!, ::isCallback, headless = true).run(base + path) }
    }

    @Test fun catchesAnHttpRedirect() = assertEquals(SignInWindow.Outcome.Callback("${callback}FROM-REDIRECT"), signIn("/redirect"))

    @Test fun catchesARedirectAfterAnotherRedirect() = assertEquals(SignInWindow.Outcome.Callback("${callback}FROM-REDIRECT"), signIn("/two-hops"))

    @Test fun catchesAPageScript() = assertEquals(SignInWindow.Outcome.Callback("${callback}FROM-SCRIPT"), signIn("/script"))

    @Test fun catchesARedirectAfterAFormPost() = assertEquals(SignInWindow.Outcome.Callback("${callback}FROM-FORM"), signIn("/form"))

    @Test
    fun cancellingClosesTheWindow() {
        val outcome = runBlocking { withTimeoutOrNull(5_000) { SignInWindow(browser!!, ::isCallback, headless = true).run("$base/never") } }
        assertEquals(null, outcome)
        val tmp = File(System.getProperty("java.io.tmpdir"))
        assertEquals(emptyList<String>(), tmp.list { _, n -> n.startsWith("voxelium-signin-") }?.toList() ?: emptyList<String>())
    }

    @Test
    fun leavesNoProfileBehind() {
        signIn("/redirect")
        val tmp = File(System.getProperty("java.io.tmpdir"))
        assertEquals(emptyList<String>(), tmp.list { _, n -> n.startsWith("voxelium-signin-") }?.toList() ?: emptyList<String>())
    }
}
