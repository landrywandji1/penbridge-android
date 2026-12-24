package ca.huprinsystems.penbridge.net

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Mirror-mode video channel client.
 *
 * Connects to the PC on the video port (7789) and reads a continuous stream of JPEG frames, each
 * framed as:  [uint32 BIG-ENDIAN length][jpeg bytes].  Each frame is decoded off the UI thread and
 * posted to [frame]; because the flow only keeps the latest value, stale frames are naturally
 * dropped so the view never falls behind. Android only DECODES here — it never encodes video.
 */
class VideoClient {

    private val _frame = MutableStateFlow<ImageBitmap?>(null)
    val frame: StateFlow<ImageBitmap?> = _frame.asStateFlow()

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private var socket: Socket? = null
    private var scope: CoroutineScope? = null

    fun start(host: String, port: Int = VIDEO_PORT) {
        stop()
        val s = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope = s
        s.launch { readLoop(host, port) }
    }

    fun stop() {
        scope?.cancel()
        scope = null
        try { socket?.close() } catch (_: Exception) {}
        socket = null
        _connected.value = false
        _frame.value = null
    }

    private suspend fun readLoop(host: String, port: Int) {
        try {
            val s = Socket()
            s.tcpNoDelay = true
            s.connect(InetSocketAddress(host, port), 6000)
            socket = s
            _connected.value = true
            val input = DataInputStream(BufferedInputStream(s.getInputStream()))
            val currentScope = scope
            while (currentScope?.isActive == true) {
                // Big-endian uint32 length prefix.
                val length = input.readInt()
                if (length <= 0 || length > MAX_FRAME_BYTES) break // framing error / sanity guard
                val buf = ByteArray(length)
                input.readFully(buf)
                val bmp = BitmapFactory.decodeByteArray(buf, 0, length) ?: continue
                _frame.value = bmp.asImageBitmap()
            }
        } catch (_: Exception) {
            // Socket closed or stream error — fall through to mark disconnected.
        } finally {
            _connected.value = false
        }
    }

    companion object {
        const val VIDEO_PORT = 7789
        private const val MAX_FRAME_BYTES = 50 * 1024 * 1024 // 50 MB sanity cap
    }
}
