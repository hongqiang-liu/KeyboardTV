package com.keyboardtv.ime.lan

import android.content.Context
import android.os.Handler
import android.os.Looper
import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoHTTPD.IHTTPSession
import fi.iki.elonen.NanoHTTPD.Response
import fi.iki.elonen.NanoWSD
import fi.iki.elonen.NanoWSD.WebSocket
import fi.iki.elonen.NanoWSD.WebSocketFrame
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Single-port HTTP + WebSocket server.
 *
 * GET /?t=token       built-in phone page (token required)
 * GET /style.css      static asset
 * GET /app.js         static asset
 * GET /health         liveness probe
 * WS  /ws?t=token     text/action protocol (token required)
 */
class TvHttpServer(
    private val appContext: Context,
    port: Int,
    private val token: String,
    private val sink: InputSink,
    private val listener: Listener
) : NanoWSD(port) {

    interface Listener {
        fun onClientsChanged(count: Int)
        fun onTextPreview(text: String)
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val clients = Collections.synchronizedSet(mutableSetOf<WsClient>())
    private val indexHtml = readAsset("web/index.html")
    private val styleCss = readAsset("web/style.css")
    private val appJs = readAsset("web/app.js")

    override fun serve(session: IHTTPSession): Response {
        val path = session.uri.substringBefore('?')
        return when (path) {
            "/ws" -> {
                if (!isTokenValid(session)) {
                    forbidden()
                } else {
                    super.serve(session)
                }
            }
            "/", "/index.html" -> {
                if (!isTokenValid(session)) {
                    forbidden()
                } else {
                    response(
                        Response.Status.OK,
                        "text/html; charset=utf-8",
                        indexHtml.ifBlank { fallbackPage() }
                    ).also { addSecurityHeaders(it, html = true) }
                }
            }
            "/style.css" -> response(
                Response.Status.OK, "text/css; charset=utf-8", styleCss
            ).also { addSecurityHeaders(it, html = false) }
            "/app.js" -> response(
                Response.Status.OK, "application/javascript; charset=utf-8", appJs
            ).also { addSecurityHeaders(it, html = false) }
            "/health" -> response(
                Response.Status.OK,
                "application/json; charset=utf-8",
                """{"ok":true,"version":"0.2.0"}"""
            )
            "/favicon.ico" -> NanoHTTPD.newFixedLengthResponse(
                Response.Status.NO_CONTENT, "text/plain", ""
            )
            else -> response(Response.Status.NOT_FOUND, "text/plain; charset=utf-8", "Not found")
        }
    }

    override fun openWebSocket(handshake: IHTTPSession): WebSocket = WsClient(handshake)

    override fun stop() {
        val snapshot = synchronized(clients) { clients.toList() }
        snapshot.forEach { client ->
            try {
                client.close(WebSocketFrame.CloseCode.GoingAway, "server stopping", false)
            } catch (_: IOException) {
            }
        }
        synchronized(clients) { clients.clear() }
        super.stop()
    }

    private fun isTokenValid(session: IHTTPSession): Boolean {
        val provided = session.parms["t"] ?: return false
        return MessageDigest.isEqual(
            token.toByteArray(Charsets.UTF_8),
            provided.toByteArray(Charsets.UTF_8)
        )
    }

    private fun forbidden(): Response =
        response(Response.Status.FORBIDDEN, "text/plain; charset=utf-8", "Forbidden")

    private fun response(status: Response.Status, mime: String, body: String): Response {
        val response = NanoHTTPD.newFixedLengthResponse(status, mime, body)
        response.addHeader("Cache-Control", "no-store")
        response.addHeader("Referrer-Policy", "no-referrer")
        response.addHeader("X-Content-Type-Options", "nosniff")
        return response
    }

    private fun addSecurityHeaders(response: Response, html: Boolean) {
        if (html) {
            response.addHeader(
                "Content-Security-Policy",
                "default-src 'self'; base-uri 'none'; form-action 'none'; " +
                    "frame-ancestors 'none'; connect-src 'self' ws:; " +
                    "img-src 'self' data:; style-src 'self'; script-src 'self'"
            )
        }
    }

    private fun readAsset(path: String): String {
        return try {
            appContext.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Exception) {
            ""
        }
    }

    private fun fallbackPage(): String =
        "<!doctype html><meta charset=utf-8><title>KeyboardTV</title>" +
            "<body style=\"background:#0e0e10;color:#fff;font:16px sans-serif;padding:24px\">" +
            "<h1>KeyboardTV</h1><p>Web assets are missing from this build.</p></body>"

    private inner class WsClient(handshake: IHTTPSession) : WebSocket(handshake) {

        private var windowStart = 0L
        private var windowCount = 0

        override fun onOpen() {
            val accepted = synchronized(clients) {
                if (clients.size >= MAX_CLIENTS) {
                    false
                } else {
                    clients.add(this)
                    true
                }
            }
            if (!accepted) {
                close(WebSocketFrame.CloseCode.PolicyViolation, "too many clients", false)
                return
            }
            sendJson(
                JSONObject()
                    .put("v", 1)
                    .put("type", "hello")
                    .put("serverVersion", "0.2.0")
            )
            broadcastState()
            mainHandler.post { listener.onClientsChanged(clients.size) }
        }

        override fun onClose(code: WebSocketFrame.CloseCode, reason: String?, remote: Boolean) {
            clients.remove(this)
            broadcastState()
            mainHandler.post { listener.onClientsChanged(clients.size) }
        }

        override fun onMessage(message: WebSocketFrame) {
            if (message.opCode != WebSocketFrame.OpCode.Text) {
                close(WebSocketFrame.CloseCode.UnsupportedData, "text only", false)
                return
            }
            val payload = message.textPayload ?: return
            if (payload.length > MAX_MESSAGE_CHARS) {
                close(WebSocketFrame.CloseCode.MessageTooBig, "message too large", false)
                return
            }
            if (!allowMessage()) {
                close(WebSocketFrame.CloseCode.PolicyViolation, "rate limited", false)
                return
            }
            handle(payload)
        }

        override fun onPong(pong: WebSocketFrame) {
            // heartbeat response; nothing to do
        }

        override fun onException(exception: IOException) {
            try {
                close(WebSocketFrame.CloseCode.InternalServerError, exception.message, false)
            } catch (_: IOException) {
            }
        }

        private fun handle(payload: String) {
            val json = try {
                JSONObject(payload)
            } catch (_: Exception) {
                sendError("BAD_REQUEST", "invalid json")
                return
            }
            if (json.optInt("v", 0) != 1) {
                sendError("UNSUPPORTED_VERSION", "unsupported protocol")
                return
            }
            val id = json.optString("id").takeIf { it.isNotBlank() }
            when (json.optString("type")) {
                "text" -> {
                    val text = json.optString("text")
                    if (text.isBlank()) {
                        sendError("BAD_REQUEST", "empty text", id)
                        return
                    }
                    if (text.length > MAX_TEXT_CHARS) {
                        sendError("TOO_LARGE", "text too large", id)
                        return
                    }
                    val ok = runOnMain { sink.commitText(text) }
                    if (ok) {
                        mainHandler.post { listener.onTextPreview(text) }
                        sendAck(id, true)
                    } else {
                        sendError("NO_INPUT_CONNECTION", "no active input", id)
                    }
                }
                "key" -> {
                    val key = json.optString("key")
                    val repeat = json.optInt("repeat", 1).coerceIn(1, MAX_REPEAT)
                    val ok = runOnMain {
                        when (key) {
                            "BACKSPACE" -> sink.backspace(repeat)
                            "LEFT" -> sink.moveCursor(left = true, count = repeat)
                            "RIGHT" -> sink.moveCursor(left = false, count = repeat)
                            "ENTER" -> sink.enter()
                            "UP", "DOWN", "HOME", "END" -> false
                            else -> false
                        }
                    }
                    if (ok) sendAck(id, true) else sendError("BAD_REQUEST", "unknown key", id)
                }
                "action" -> {
                    val ok = runOnMain {
                        when (json.optString("action")) {
                            "ENTER" -> sink.enter()
                            "HIDE" -> sink.hide()
                            "CLEAR" -> sink.clear()
                            else -> false
                        }
                    }
                    if (ok) sendAck(id, true) else sendError("BAD_REQUEST", "unknown action", id)
                }
                "ping" -> sendJson(
                    JSONObject()
                        .put("v", 1)
                        .put("type", "pong")
                        .put("ts", json.optLong("ts"))
                )
                else -> sendError("BAD_REQUEST", "unknown type", id)
            }
        }

        private fun allowMessage(): Boolean {
            val now = System.currentTimeMillis()
            if (now - windowStart > 1000L) {
                windowStart = now
                windowCount = 0
            }
            windowCount += 1
            return windowCount <= MAX_MESSAGES_PER_SECOND
        }

        private fun sendAck(id: String?, ok: Boolean, error: String? = null) {
            val message = JSONObject()
                .put("v", 1)
                .put("type", "ack")
                .put("ok", ok)
            if (id != null) message.put("id", id)
            if (error != null) message.put("error", error)
            sendJson(message)
        }

        private fun sendError(code: String, message: String, id: String? = null) {
            val json = JSONObject()
                .put("v", 1)
                .put("type", "error")
                .put("code", code)
                .put("message", message)
            if (id != null) json.put("id", id)
            sendJson(json)
        }

        fun sendRaw(payload: String) {
            try {
                send(payload)
            } catch (_: IOException) {
            }
        }

        private fun sendJson(json: JSONObject) {
            sendRaw(json.toString())
        }
    }

    private fun broadcastState() {
        val payload = JSONObject()
            .put("v", 1)
            .put("type", "state")
            .put("clients", clients.size)
            .put("imeVisible", true)
            .toString()
        synchronized(clients) {
            clients.toList().forEach { it.sendRaw(payload) }
        }
    }

    private fun runOnMain(block: () -> Boolean): Boolean {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            return try {
                block()
            } catch (_: Exception) {
                false
            }
        }
        val latch = CountDownLatch(1)
        var result = false
        mainHandler.post {
            result = try {
                block()
            } catch (_: Exception) {
                false
            } finally {
                latch.countDown()
            }
        }
        return try {
            latch.await(1, TimeUnit.SECONDS)
            result
        } catch (_: InterruptedException) {
            false
        }
    }

    companion object {
        private const val MAX_CLIENTS = 3
        private const val MAX_TEXT_CHARS = 16000
        private const val MAX_MESSAGE_CHARS = 16384
        private const val MAX_REPEAT = 20
        private const val MAX_MESSAGES_PER_SECOND = 30
    }
}
