package ca.huprinsystems.penbridge.net

import org.json.JSONArray
import org.json.JSONObject

/**
 * PenBridge wire protocol (v1).
 *
 * Transport: plain TCP, the Windows app is the SERVER on port 7788, Android is the CLIENT.
 * Framing: newline-delimited compact JSON — one object per line, UTF-8, terminated by '\n'.
 * Coordinates are normalized floats 0.0..1.0 (x left→right, y top→bottom).
 *
 * This object only *builds* and *parses* frames; the actual socket I/O lives in [PenBridgeClient].
 * Every builder returns a compact single-line JSON string WITHOUT the trailing newline — the
 * client appends it. Keeping the format here in one place makes it easy to keep the Android and
 * Windows sides byte-for-byte compatible.
 */
object Protocol {

    const val DEFAULT_PORT = 7788

    /** Protocol version advertised in the hello frame (independent of the app's own version). */
    const val PROTOCOL_VERSION = "1.0.0"

    // ---- Field / type names ---------------------------------------------------------------
    const val T = "t"

    const val T_HELLO = "hello"
    const val T_WELCOME = "welcome"
    const val T_DENY = "deny"
    const val T_MODE = "mode"
    const val T_STROKE_START = "stroke_start"
    const val T_PTS = "pts"
    const val T_STROKE_END = "stroke_end"
    const val T_CLEAR = "clear"
    const val T_PAGE = "page"
    const val T_UNDO = "undo"
    const val T_LASER = "laser"
    const val T_LASER_OFF = "laser_off"
    const val T_PEN = "pen"
    const val T_PING = "ping"
    const val T_PONG = "pong"
    const val T_DOC_OPEN = "doc_open"
    const val T_DOC_PAGE = "doc_page"
    const val T_DOC_CLOSE = "doc_close"

    // ---- Android → PC builders ------------------------------------------------------------

    fun hello(code: String, device: String, ver: String = PROTOCOL_VERSION): String =
        JSONObject()
            .put(T, T_HELLO)
            .put("code", code)
            .put("device", device)
            .put("ver", ver)
            .toString()

    fun mode(mode: String): String =
        JSONObject().put(T, T_MODE).put("mode", mode).toString()

    fun strokeStart(id: Long, tool: String, color: String, page: Int): String =
        JSONObject()
            .put(T, T_STROKE_START)
            .put("id", id)
            .put("tool", tool)
            .put("color", color)
            .put("page", page)
            .toString()

    /**
     * A batch of stroke points. [pts] is a flat list of [x, y, pressure] triples that gets
     * encoded as a JSON array of 3-element arrays, e.g. "p":[[0.12,0.34,0.8],[0.13,0.35,0.9]].
     */
    fun pts(id: Long, pts: List<FloatArray>): String {
        val arr = JSONArray()
        for (p in pts) {
            val triple = JSONArray()
            triple.put(round(p[0]))
            triple.put(round(p[1]))
            triple.put(round(p[2]))
            arr.put(triple)
        }
        return JSONObject().put(T, T_PTS).put("id", id).put("p", arr).toString()
    }

    fun strokeEnd(id: Long): String =
        JSONObject().put(T, T_STROKE_END).put("id", id).toString()

    fun clear(page: Int): String =
        JSONObject().put(T, T_CLEAR).put("page", page).toString()

    fun page(page: Int): String =
        JSONObject().put(T, T_PAGE).put("page", page).toString()

    fun undo(): String =
        JSONObject().put(T, T_UNDO).toString()

    fun laser(x: Float, y: Float): String =
        JSONObject().put(T, T_LASER).put("x", round(x)).put("y", round(y)).toString()

    fun laserOff(): String =
        JSONObject().put(T, T_LASER_OFF).toString()

    /** Graphics-tablet pen event. phase: hover|down|move|up. */
    fun pen(
        phase: String,
        x: Float,
        y: Float,
        pr: Float,
        tilt: Int = 0,
        btn: Int = 0
    ): String =
        JSONObject()
            .put(T, T_PEN)
            .put("phase", phase)
            .put("x", round(x))
            .put("y", round(y))
            .put("pr", round(pr))
            .put("tilt", tilt)
            .put("btn", btn)
            .toString()

    // ---- Document mode (PDF / image) ------------------------------------------------------

    /** Announces that a document (PDF or image) has been opened, with its total page count. */
    fun docOpen(name: String, pages: Int): String =
        JSONObject().put(T, T_DOC_OPEN).put("name", name).put("pages", pages).toString()

    /**
     * Sends a rendered page image to the PC. [img] is base64-encoded JPEG bytes; [w]/[h] are the
     * pixel dimensions of that image. Sent on open and the first time each page is shown.
     */
    fun docPage(page: Int, w: Int, h: Int, fmt: String, imgBase64: String): String =
        JSONObject()
            .put(T, T_DOC_PAGE)
            .put("page", page)
            .put("w", w)
            .put("h", h)
            .put("fmt", fmt)
            .put("img", imgBase64)
            .toString()

    /** Closes the document, returning the PC to a blank whiteboard. */
    fun docClose(): String =
        JSONObject().put(T, T_DOC_CLOSE).toString()

    fun ping(ts: Long): String =
        JSONObject().put(T, T_PING).put("ts", ts).toString()

    fun pong(ts: Long): String =
        JSONObject().put(T, T_PONG).put("ts", ts).toString()

    /** Round to 4 decimals so frames stay compact without losing meaningful precision. */
    private fun round(v: Float): Double = (Math.round(v * 10000.0) / 10000.0)
}

/** A frame received from the PC, already parsed from a single JSON line. */
data class InboundFrame(val type: String, val json: JSONObject)
