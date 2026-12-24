package ca.huprinsystems.penbridge.net

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket

/** High-level connection state surfaced to the UI. */
sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data object Connecting : ConnectionState
    data class Connected(val pcName: String) : ConnectionState
    data class Failed(val reason: String) : ConnectionState
}

/**
 * TCP client for the PenBridge Windows server.
 *
 * Responsibilities:
 *  - open the socket and perform the hello/welcome handshake,
 *  - serialize all outbound frames through a [Channel] so the UI thread never blocks on I/O,
 *  - read inbound frames line-by-line (pong for latency, plus anything the PC sends),
 *  - run a keepalive ping loop and expose the measured round-trip latency.
 *
 * One instance is owned by the ViewModel for the lifetime of the app; [connect] can be called
 * again after a [disconnect].
 */
class PenBridgeClient {

    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    /** Last measured round-trip latency in milliseconds, or null until the first pong. */
    private val _latencyMs = MutableStateFlow<Long?>(null)
    val latencyMs: StateFlow<Long?> = _latencyMs.asStateFlow()

    private var socket: Socket? = null
    private var output: OutputStream? = null
    private var ioScope: CoroutineScope? = null

    // Outbound frames are queued here and drained by a single writer coroutine.
    private var outbox: Channel<String>? = null

    /**
     * Connect and handshake. Runs on IO. Returns true on a welcome, false on deny/failure;
     * [state] is updated to match. Safe to call from a coroutine on any dispatcher.
     */
    suspend fun connect(
        host: String,
        port: Int,
        code: String,
        deviceModel: String
    ): Boolean = withContext(Dispatchers.IO) {
        disconnect() // tear down any previous connection first
        _state.value = ConnectionState.Connecting
        _latencyMs.value = null
        try {
            val s = Socket()
            s.tcpNoDelay = true // low-latency: send small pen frames immediately
            s.connect(InetSocketAddress(host, port), 6000)
            val out = s.getOutputStream()
            val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))

            // Handshake: send hello, wait for welcome or deny.
            writeLine(out, Protocol.hello(code, deviceModel))
            val firstLine = reader.readLine()
                ?: throw IllegalStateException("No response from PC")
            val first = JSONObject(firstLine)
            when (first.optString(Protocol.T)) {
                Protocol.T_WELCOME -> {
                    val pcName = first.optString("pc", host)
                    socket = s
                    output = out
                    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
                    ioScope = scope
                    val box = Channel<String>(Channel.UNLIMITED)
                    outbox = box
                    _state.value = ConnectionState.Connected(pcName)
                    startWriter(scope, out, box)
                    startReader(scope, reader)
                    startPingLoop(scope)
                    true
                }
                Protocol.T_DENY -> {
                    val reason = first.optString("reason", "denied")
                    s.closeQuietly()
                    _state.value = ConnectionState.Failed(reason)
                    false
                }
                else -> {
                    s.closeQuietly()
                    _state.value = ConnectionState.Failed("unexpected_response")
                    false
                }
            }
        } catch (e: Exception) {
            _state.value = ConnectionState.Failed(e.message ?: "connect_failed")
            false
        }
    }

    /** Queue a single JSON frame for sending. Non-blocking; drops silently if disconnected. */
    fun send(line: String) {
        val box = outbox ?: return
        box.trySend(line)
    }

    fun disconnect() {
        ioScope?.cancel()
        ioScope = null
        outbox?.close()
        outbox = null
        output = null
        socket?.closeQuietly()
        socket = null
        if (_state.value !is ConnectionState.Failed) {
            _state.value = ConnectionState.Disconnected
        }
        _latencyMs.value = null
    }

    val isConnected: Boolean get() = _state.value is ConnectionState.Connected

    // ---- internal coroutines --------------------------------------------------------------

    private fun startWriter(scope: CoroutineScope, out: OutputStream, box: Channel<String>) {
        scope.launch {
            try {
                for (line in box) {
                    writeLine(out, line)
                }
            } catch (_: Exception) {
                onConnectionLost()
            }
        }
    }

    private fun startReader(scope: CoroutineScope, reader: BufferedReader) {
        scope.launch {
            try {
                while (isActive) {
                    val line = reader.readLine() ?: break // null = peer closed the socket
                    handleInbound(line)
                }
                onConnectionLost()
            } catch (_: Exception) {
                onConnectionLost()
            }
        }
    }

    private fun startPingLoop(scope: CoroutineScope) {
        scope.launch {
            while (isActive) {
                send(Protocol.ping(System.currentTimeMillis()))
                delay(2000)
            }
        }
    }

    private fun handleInbound(line: String) {
        val obj = try {
            JSONObject(line)
        } catch (_: Exception) {
            return
        }
        when (obj.optString(Protocol.T)) {
            Protocol.T_PONG -> {
                val ts = obj.optLong("ts", 0L)
                if (ts > 0) _latencyMs.value = (System.currentTimeMillis() - ts).coerceAtLeast(0)
            }
            Protocol.T_PING -> {
                // Respond so either side can measure latency symmetrically.
                send(Protocol.pong(obj.optLong("ts", System.currentTimeMillis())))
            }
            // Other inbound frame types (future PC → Android messages) are ignored for v1.
        }
    }

    private fun onConnectionLost() {
        if (_state.value is ConnectionState.Connected) {
            _state.value = ConnectionState.Failed("connection_lost")
        }
    }

    private fun writeLine(out: OutputStream, line: String) {
        out.write((line + "\n").toByteArray(Charsets.UTF_8))
        out.flush()
    }

    private fun Socket.closeQuietly() = try { close() } catch (_: Exception) {}
}
