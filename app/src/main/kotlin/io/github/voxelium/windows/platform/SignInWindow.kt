/*
 * Voxelium for Windows
 * Copyright (C) 2026 Voxelium contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package io.github.voxelium.windows.platform

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.future.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.WebSocket
import java.nio.file.Files
import java.util.Base64
import java.util.concurrent.CompletionStage
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * The Microsoft sign-in in a window of its own, the way the Mac uses ASWebAuthenticationSession.
 *
 * Microsoft ends the Live sign-in by sending the browser to `ms-xal-00000000402b5328://…?code=…`,
 * an address no browser on Windows can open: in the default browser the page just keeps loading.
 * So Voxelium opens Edge (on every Windows 10 and 11 PC) or Chrome as an app window with a fresh,
 * empty profile, watches it over the browser's DevTools connection (127.0.0.1 only, a port the
 * browser picks), and takes that address the moment Microsoft sends it. The window is private
 * (InPrivate in Edge, Incognito in Chrome): Edge otherwise signs itself in with the Windows
 * account and Microsoft's page uses that account without asking. The player types their
 * password only on Microsoft's own page; Voxelium reads nothing but page addresses. The profile is
 * deleted afterwards.
 */
class SignInWindow(
    private val browser: File,
    private val isCallback: (String) -> Boolean,
    private val headless: Boolean = false,
    private val private: Boolean = true,
    private val log: (String) -> Unit = {},
) {
    sealed class Outcome {
        /** The address Microsoft sent the window to, with `code=` (or `error=`). */
        data class Callback(val url: String) : Outcome()
        /** The player closed the window. */
        data object Closed : Outcome()
    }

    class Unavailable(message: String) : Exception(message)

    private val json = Json { ignoreUnknownKeys = true }
    private val nextId = AtomicInteger(1)
    private val pending = java.util.concurrent.ConcurrentHashMap<Int, CompletableDeferred<JsonObject>>()
    private val result = CompletableDeferred<Outcome>()
    private val watched = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private var socket: WebSocket? = null

    /** Opens the window at [url] and waits until Microsoft sends it to the callback, or the player closes it. */
    suspend fun run(url: String): Outcome = withContext(Dispatchers.IO) {
        val profile = Files.createTempDirectory("voxelium-signin-").toFile()
        val args = buildList {
            add(browser.path)
            add("--user-data-dir=${profile.path}")
            add("--remote-debugging-port=0")
            add("--remote-debugging-address=127.0.0.1")
            addAll(listOf("--no-first-run", "--no-default-browser-check", "--disable-extensions", "--disable-sync", "--disable-default-apps"))
            add("--window-size=520,720")
            if (headless) add("--headless=new")
            if (private) add(if ("edge" in browser.path.lowercase()) "--inprivate" else "--incognito")
            add("--app=$BLANK_PAGE")
        }
        val process = ProcessBuilder(args).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        try {
            val endpoint = withTimeout(30_000) { debuggerAddress(profile, process) }
            val ws = HttpClient.newHttpClient().newWebSocketBuilder().buildAsync(URI(endpoint), Listener()).await()
            socket = ws
            process.onExit().thenRun { result.complete(Outcome.Closed) }

            val page = withTimeout(15_000) {
                var found: String? = null
                while (found == null) {
                    val targets = send("Target.getTargets")["targetInfos"] as? JsonArray ?: JsonArray(emptyList())
                    found = targets.map { it.jsonObject }.firstOrNull { it.str("type") == "page" }?.str("targetId")
                    if (found == null) delay(100)
                }
                found
            }
            val session = watch(page) ?: throw Unavailable("Couldn't attach to the sign-in window.")
            // Windows Microsoft opens later are watched too (targetCreated); the first one already is.
            send("Target.setDiscoverTargets", buildJsonObject { put("discover", true) })
            send("Page.navigate", buildJsonObject { put("url", url) }, session)
            log("Sign-in window open (${browser.name})")
            result.await()
        } finally {
            withContext(NonCancellable) {
                runCatching { socket?.let { send("Browser.close", timeoutMillis = 2000) } }
                runCatching { socket?.abort() }
                if (!process.waitFor(3, TimeUnit.SECONDS)) process.destroyForcibly()
                process.waitFor(3, TimeUnit.SECONDS)
                deleteProfile(profile)
            }
        }
    }

    /** Attaches to a page and pauses its document responses, so a redirect's Location can be read. */
    private suspend fun watch(targetId: String): String? {
        if (!watched.add(targetId)) return null
        val session = send("Target.attachToTarget", buildJsonObject {
            put("targetId", targetId)
            put("flatten", true)
        }).str("sessionId") ?: throw Unavailable("Couldn't attach to the sign-in window.")
        send("Fetch.enable", buildJsonObject {
            put("patterns", buildJsonArray {
                add(buildJsonObject { put("urlPattern", "*"); put("resourceType", "Document"); put("requestStage", "Response") })
            })
        }, session)
        send("Network.enable", sessionId = session)
        send("Page.enable", sessionId = session)
        return session
    }

    private fun onEvent(method: String, params: JsonObject, sessionId: String?) {
        when (method) {
            "Fetch.requestPaused" -> {
                val requestId = params.str("requestId") ?: return
                val status = params["responseStatusCode"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
                val location = (params["responseHeaders"] as? JsonArray)?.map { it.jsonObject }
                    ?.firstOrNull { it.str("name")?.equals("location", ignoreCase = true) == true }?.str("value")
                val requested = params["request"]?.jsonObject?.str("url")
                val callback = listOfNotNull(location.takeIf { status in 300..399 }, requested).firstOrNull(isCallback)
                if (callback != null) {
                    // Show a short note in place of the address the browser can't open, then finish.
                    fire("Fetch.fulfillRequest", buildJsonObject {
                        put("requestId", requestId)
                        put("responseCode", 200)
                        put("responseHeaders", buildJsonArray { add(buildJsonObject { put("name", "Content-Type"); put("value", "text/html; charset=utf-8") }) })
                        put("body", Base64.getEncoder().encodeToString(DONE_PAGE.toByteArray()))
                    }, sessionId)
                    result.complete(Outcome.Callback(callback))
                } else {
                    fire("Fetch.continueRequest", buildJsonObject { put("requestId", requestId) }, sessionId)
                }
            }
            "Network.requestWillBeSent" -> {
                val url = params["request"]?.jsonObject?.str("url")
                val location = params["redirectResponse"]?.jsonObject?.get("headers")?.jsonObject
                    ?.entries?.firstOrNull { it.key.equals("location", ignoreCase = true) }?.value?.jsonPrimitive?.contentOrNull
                listOfNotNull(url, location).firstOrNull(isCallback)?.let { result.complete(Outcome.Callback(it)) }
            }
            // A page script sending the window to the callback (no HTTP redirect to read).
            "Page.frameRequestedNavigation", "Page.frameScheduledNavigation" ->
                params.str("url")?.takeIf(isCallback)?.let { result.complete(Outcome.Callback(it)) }
            "Target.targetInfoChanged" ->
                params["targetInfo"]?.jsonObject?.str("url")?.takeIf(isCallback)?.let { result.complete(Outcome.Callback(it)) }
            // A page Microsoft opens in a new window is watched too.
            "Target.targetCreated" -> {
                val info = params["targetInfo"]?.jsonObject ?: return
                val id = info.str("targetId") ?: return
                // onEvent runs on a thread of its own, so waiting here holds up nothing else.
                if (info.str("type") == "page") runBlocking { watch(id) }
            }
        }
    }

    // DevTools protocol over the WebSocket.

    private suspend fun send(method: String, params: JsonObject = JsonObject(emptyMap()), sessionId: String? = null, timeoutMillis: Long = 15_000): JsonObject {
        val id = nextId.getAndIncrement()
        val reply = CompletableDeferred<JsonObject>()
        pending[id] = reply
        write(id, method, params, sessionId)
        val message = try { withTimeout(timeoutMillis) { reply.await() } } finally { pending.remove(id) }
        message["error"]?.let { throw Unavailable("$method failed: ${it.jsonObject.str("message") ?: it}") }
        return message["result"]?.jsonObject ?: JsonObject(emptyMap())
    }

    /** Sends without waiting for the reply (from the socket's own thread). */
    private fun fire(method: String, params: JsonObject, sessionId: String?) {
        write(nextId.getAndIncrement(), method, params, sessionId)
    }

    private val writeLock = Any()

    private fun write(id: Int, method: String, params: JsonObject, sessionId: String?) {
        val text = buildJsonObject {
            put("id", id)
            put("method", method)
            put("params", params)
            sessionId?.let { put("sessionId", it) }
        }.toString()
        val ws = socket ?: throw Unavailable("Not connected to the sign-in window.")
        // One message at a time: WebSocket.sendText must not overlap.
        synchronized(writeLock) { ws.sendText(text, true).join() }
    }

    private inner class Listener : WebSocket.Listener {
        private val buffer = StringBuilder()

        override fun onText(webSocket: WebSocket, data: CharSequence, last: Boolean): CompletionStage<*>? {
            buffer.append(data)
            if (last) {
                val text = buffer.toString()
                buffer.setLength(0)
                runCatching { handle(json.parseToJsonElement(text).jsonObject) }
            }
            webSocket.request(1)
            return null
        }

        override fun onClose(webSocket: WebSocket, statusCode: Int, reason: String?): CompletionStage<*>? {
            result.complete(Outcome.Closed)
            return null
        }

        override fun onError(webSocket: WebSocket, error: Throwable) {
            result.complete(Outcome.Closed)
        }
    }

    private fun handle(message: JsonObject) {
        val id = message["id"]?.jsonPrimitive?.int
        if (id != null) {
            pending[id]?.complete(message)
            return
        }
        val method = message.str("method") ?: return
        val params = message["params"] as? JsonObject ?: JsonObject(emptyMap())
        // The handler sends replies itself; keep the socket's thread free for them.
        Thread({ runCatching { onEvent(method, params, message.str("sessionId")) } }, "signin-event").start()
    }

    /** The browser writes its DevTools port and path to DevToolsActivePort in the profile once it is listening. */
    private suspend fun debuggerAddress(profile: File, process: Process): String {
        val file = File(profile, "DevToolsActivePort")
        while (true) {
            if (!process.isAlive) throw Unavailable("The browser closed before the sign-in window opened (exit ${process.exitValue()}).")
            val lines = runCatching { file.readLines() }.getOrNull()
            if (lines != null && lines.size >= 2 && lines[0].toIntOrNull() != null) return "ws://127.0.0.1:${lines[0].trim()}${lines[1].trim()}"
            delay(100)
        }
    }

    private fun deleteProfile(profile: File) {
        // The browser may hold files for a moment after it exits (Windows locks open files).
        repeat(10) {
            if (!profile.exists() || profile.deleteRecursively()) return
            Thread.sleep(300)
        }
        log("Couldn't delete the sign-in profile at ${profile.path}; it will be removed next time")
    }

    companion object {
        private const val BLANK_PAGE = "data:text/html,<title>Microsoft sign-in</title>"
        private val DONE_PAGE = """
            <!doctype html><title>Signed in</title>
            <body style="font:15px 'Segoe UI',system-ui,sans-serif;display:grid;place-items:center;height:90vh;color:#444">
            <p>Signed in. You can go back to Voxelium.</p></body>
        """.trimIndent()

        /** Profiles left behind by a sign-in that couldn't clean up (a crash, a locked file). */
        fun deleteOldProfiles() {
            val tmp = File(System.getProperty("java.io.tmpdir") ?: return)
            tmp.listFiles { f -> f.isDirectory && f.name.startsWith("voxelium-signin-") }?.forEach { runCatching { it.deleteRecursively() } }
        }

        /** Edge, then Chrome, at their usual install places; null if neither is installed. */
        fun findBrowser(env: Map<String, String> = System.getenv(), osName: String = System.getProperty("os.name") ?: ""): File? {
            val candidates = if (osName.lowercase().startsWith("windows")) {
                val roots = listOfNotNull(env["ProgramFiles(x86)"], env["ProgramFiles"], env["LOCALAPPDATA"])
                roots.map { "$it\\Microsoft\\Edge\\Application\\msedge.exe" } + roots.map { "$it\\Google\\Chrome\\Application\\chrome.exe" }
            } else {
                // Working on the UI on a Mac.
                listOf(
                    "/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge",
                    "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
                )
            }
            return candidates.map(::File).firstOrNull { it.isFile }
        }
    }
}

private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
