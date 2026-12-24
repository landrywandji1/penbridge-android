package ca.huprinsystems.penbridge.vm

import android.app.Application
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.compose.ui.graphics.ImageBitmap
import ca.huprinsystems.penbridge.net.ConnectionState
import ca.huprinsystems.penbridge.net.PenBridgeClient
import ca.huprinsystems.penbridge.net.Protocol
import ca.huprinsystems.penbridge.net.VideoClient
import ca.huprinsystems.penbridge.prefs.AppPrefs
import ca.huprinsystems.penbridge.ui.Screen
import ca.huprinsystems.penbridge.update.Updater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Owns the single [PenBridgeClient] for the app's lifetime and drives top-level navigation.
 *
 * All stream helpers (strokes, pen events, document frames) funnel through here so the screens
 * stay declarative: they compute normalized coordinates and call these methods, and the VM takes
 * care of batching points and serializing frames onto the socket.
 */
class ConnectionViewModel(app: Application) : AndroidViewModel(app) {

    val prefs = AppPrefs(app)
    val updater = Updater(app)
    private val client = PenBridgeClient()
    private val video = VideoClient()

    val deviceModel: String = "${Build.MANUFACTURER} ${Build.MODEL}".trim()

    val connectionState: StateFlow<ConnectionState> = client.state
    val latencyMs: StateFlow<Long?> = client.latencyMs

    /** Latest mirror-mode desktop frame (decoded JPEG), or null when not mirroring. */
    val mirrorFrame: StateFlow<ImageBitmap?> = video.frame

    private val _screen = MutableStateFlow<Screen>(Screen.Connect)
    val screen: StateFlow<Screen> = _screen.asStateFlow()

    init {
        // If the link drops while the user is in a mode, fall back to the Connect screen.
        viewModelScope.launch {
            connectionState.collect { s ->
                if (s is ConnectionState.Disconnected || s is ConnectionState.Failed) {
                    video.stop()
                    if (_screen.value != Screen.Connect) _screen.value = Screen.Connect
                }
            }
        }
    }

    // ---- navigation -----------------------------------------------------------------------

    fun navigate(target: Screen) {
        _screen.value = target
    }

    /** Back behaviour: modes/settings return Home when connected, else Connect. Returns true if handled. */
    fun onBack(): Boolean = when (_screen.value) {
        Screen.Mirror -> {
            leaveMirror()
            true
        }
        Screen.Whiteboard, Screen.Graphics, Screen.Settings -> {
            _screen.value = if (client.isConnected) Screen.Home else Screen.Connect
            true
        }
        else -> false
    }

    // ---- connection -----------------------------------------------------------------------

    fun connect(address: String, code: String) {
        val host = address.trim()
        val cleanCode = code.trim()
        viewModelScope.launch {
            val ok = client.connect(host, Protocol.DEFAULT_PORT, cleanCode, deviceModel)
            if (ok) {
                prefs.lastAddress = host
                prefs.lastCode = cleanCode
                val st = connectionState.value
                if (st is ConnectionState.Connected) prefs.lastPcName = st.pcName
                _screen.value = Screen.Home
            }
        }
    }

    fun disconnect() {
        video.stop()
        client.disconnect()
        _screen.value = Screen.Connect
    }

    val pcName: String
        get() = (connectionState.value as? ConnectionState.Connected)?.pcName
            ?: prefs.lastPcName.ifBlank { "PC" }

    // ---- mode selection -------------------------------------------------------------------

    fun enterMode(mode: String, screen: Screen) {
        client.send(Protocol.mode(mode))
        _screen.value = screen
    }

    /** Mirror mode: tell the PC, then open the video channel (7789) to the same host. */
    fun enterMirror() {
        client.send(Protocol.mode("mirror"))
        val host = (connectionState.value as? ConnectionState.Connected)?.let { prefs.lastAddress }
            ?: prefs.lastAddress
        if (host.isNotBlank()) video.start(host)
        _screen.value = Screen.Mirror
    }

    /** Leaves mirror mode: stop reading video, close the 7789 socket, and return Home. */
    fun leaveMirror() {
        video.stop()
        client.send(Protocol.mode("home"))
        _screen.value = if (client.isConnected) Screen.Home else Screen.Connect
    }

    // ---- whiteboard stroke streaming (with point batching) --------------------------------
    // Called from the UI thread only; a plain buffer is therefore safe without extra locking.

    private val pointBuffer = ArrayList<FloatArray>(16)
    private var activeStrokeId: Long = -1L
    private val batchSize = 4

    fun strokeStart(id: Long, tool: String, color: String, page: Int) {
        flushPoints() // flush any leftovers from a previous stroke
        activeStrokeId = id
        pointBuffer.clear()
        client.send(Protocol.strokeStart(id, tool, color, page))
    }

    fun strokePoint(x: Float, y: Float, pressure: Float) {
        if (activeStrokeId < 0) return
        pointBuffer.add(floatArrayOf(x, y, pressure))
        if (pointBuffer.size >= batchSize) flushPoints()
    }

    fun strokeEnd(id: Long) {
        flushPoints()
        client.send(Protocol.strokeEnd(id))
        activeStrokeId = -1L
    }

    private fun flushPoints() {
        if (activeStrokeId < 0 || pointBuffer.isEmpty()) return
        client.send(Protocol.pts(activeStrokeId, ArrayList(pointBuffer)))
        pointBuffer.clear()
    }

    fun clearPage(page: Int) = client.send(Protocol.clear(page))
    fun switchPage(page: Int) = client.send(Protocol.page(page))
    fun undo() = client.send(Protocol.undo())
    fun laser(x: Float, y: Float) = client.send(Protocol.laser(x, y))
    fun laserOff() = client.send(Protocol.laserOff())

    // ---- document mode --------------------------------------------------------------------

    fun docOpen(name: String, pages: Int) = client.send(Protocol.docOpen(name, pages))
    fun docPage(page: Int, w: Int, h: Int, fmt: String, imgBase64: String) =
        client.send(Protocol.docPage(page, w, h, fmt, imgBase64))
    fun docClose() = client.send(Protocol.docClose())

    // ---- graphics-tablet pen events -------------------------------------------------------

    fun penEvent(phase: String, x: Float, y: Float, pr: Float, tilt: Int = 0, btn: Int = 0) =
        client.send(Protocol.pen(phase, x, y, pr, tilt, btn))

    override fun onCleared() {
        super.onCleared()
        video.stop()
        client.disconnect()
    }
}
