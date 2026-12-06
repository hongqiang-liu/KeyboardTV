package com.keyboardtv.ime.lan

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.io.IOException
import java.security.SecureRandom

/**
 * Owns the LAN server lifecycle and the per-service pairing token.
 * The token is stable for the lifetime of the IME service, so the phone page
 * can reconnect without scanning again.
 */
class LanBridge(
    private val context: Context,
    private val sink: InputSink,
    private val listener: Listener
) {

    enum class State {
        STOPPED, STARTING, RUNNING, NO_NETWORK, ERROR
    }

    interface Listener {
        fun onState(state: State, url: String?, message: String?)
        fun onClientsChanged(count: Int)
        fun onTextPreview(text: String)
    }

    val token: String = newToken()

    var state: State = State.STOPPED
        private set

    var url: String? = null
        private set

    var clientCount: Int = 0
        private set

    private var server: TvHttpServer? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private val serverListener = object : TvHttpServer.Listener {
        override fun onClientsChanged(count: Int) {
            clientCount = count
            mainHandler.post { listener.onClientsChanged(count) }
        }

        override fun onTextPreview(text: String) {
            mainHandler.post { listener.onTextPreview(text) }
        }
    }

    fun start() {
        if (state == State.RUNNING && server != null) return

        stopInternal()

        val ip = NetworkAddress.primaryIpv4(context)
        if (ip == null) {
            setState(State.NO_NETWORK, null, null)
            return
        }

        setState(State.STARTING, null, null)

        for (port in MIN_PORT..MAX_PORT) {
            val candidate = TvHttpServer(context, port, token, sink, serverListener)
            try {
                candidate.start(5000, false)
                server = candidate
                val newUrl = "http://$ip:$port/?t=$token"
                setState(State.RUNNING, newUrl, null)
                return
            } catch (_: IOException) {
                try {
                    candidate.stop()
                } catch (_: Exception) {
                }
            }
        }

        setState(State.ERROR, null, "端口 ${MIN_PORT}-${MAX_PORT} 均被占用")
    }

    fun stop() {
        stopInternal()
        setState(State.STOPPED, null, null)
    }

    private fun stopInternal() {
        try {
            server?.stop()
        } catch (_: Exception) {
        }
        server = null
        url = null
        clientCount = 0
    }

    private fun setState(newState: State, newUrl: String?, message: String?) {
        state = newState
        url = newUrl
        mainHandler.post { listener.onState(newState, newUrl, message) }
    }

    private fun newToken(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val MIN_PORT = 38001
        private const val MAX_PORT = 38100
    }
}
