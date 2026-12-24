package ca.huprinsystems.penbridge.ui.screens

import androidx.compose.ui.geometry.Offset

/** The drawing tools offered on the whiteboard. */
enum class Tool(val wire: String?, val label: String) {
    // wire = the "tool" value sent in stroke_start. Pen/Marker/Highlighter per the protocol;
    // Eraser also streams as a stroke (tool="eraser") so the PC can erase too. Laser is not a
    // stroke — it is streamed via the dedicated laser / laser_off frames.
    PEN("pen", "Pen"),
    MARKER("marker", "Marker"),
    HIGHLIGHTER("highlighter", "Highlighter"),
    ERASER("eraser", "Eraser"),
    LASER(null, "Laser");

    val isStroke: Boolean get() = this != LASER
}

/**
 * A single stroke. Points are stored NORMALIZED (0..1) within the displayed page/board rect, so
 * they survive resizes and line up with what the PC draws. Pressure is kept per point.
 */
class StrokeData(
    val id: Long,
    val tool: Tool,
    val colorArgb: Int,
    val baseWidthDp: Float
) {
    val points = ArrayList<Offset>(64)
    val pressures = ArrayList<Float>(64)

    fun add(p: Offset, pressure: Float) {
        points.add(p)
        pressures.add(pressure)
    }
}

/** The four quick-pick ink colors. */
val PaletteColors = listOf(
    0xFF111111.toInt(), // near-black
    0xFFE5484D.toInt(), // red
    0xFF3D7EFF.toInt(), // blue
    0xFF30A46C.toInt()  // green
)
