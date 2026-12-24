package ca.huprinsystems.penbridge.ui.screens

import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.huprinsystems.penbridge.vm.ConnectionViewModel

/**
 * Mirror mode: shows the PC desktop (JPEG frames decoded from the 7789 video channel) scaled to
 * fit, and lets the user drive the mirrored monitor with the S Pen. Pen events are streamed on the
 * CONTROL channel (7788), normalized 0..1 within the displayed desktop rect (the letterboxed image
 * area — NOT the whole screen).
 *
 * Pen capture lives on a dedicated transparent overlay placed ABOVE the image. The image is drawn
 * with a Canvas, which never consumes pointer input, but a separate capture layer makes the intent
 * explicit and guarantees the gesture detector sees every stylus event (hover/down/move/up).
 */
@Composable
fun MirrorScreen(vm: ConnectionViewModel) {
    val frame by vm.mirrorFrame.collectAsStateWithLifecycle()
    var sizePx by remember { mutableStateOf(IntSize.Zero) }

    // On-screen debug readout (toggled by the Debug button) so we can confirm, on the device, that
    // pen events are actually being emitted from the tablet.
    var debug by remember { mutableStateOf(false) }
    var penCount by remember { mutableIntStateOf(0) }
    var lastPen by remember { mutableStateOf("—") }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { sizePx = it }
    ) {
        // --- Desktop image (bottom layer) ---
        val img = frame
        if (img != null) {
            Canvas(Modifier.fillMaxSize()) {
                val r = pageRect(size.width, size.height, img.width.toFloat(), img.height.toFloat())
                drawImage(
                    image = img,
                    dstOffset = IntOffset(r.left.toInt(), r.top.toInt()),
                    dstSize = IntSize(r.width.toInt(), r.height.toInt())
                )
            }
        } else {
            Row(
                Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(strokeWidth = 2.dp, color = Color.White)
                Spacer(Modifier.width(12.dp))
                Text("Connecting to ${vm.pcName}…", color = Color.White)
            }
        }

        // --- Pen-capture overlay (ABOVE the image) ---
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(sizePx, frame?.width, frame?.height) {
                    if (sizePx == IntSize.Zero) return@pointerInput
                    awaitPointerEventScope {
                        var lastPressed = false
                        while (true) {
                            val event = awaitPointerEvent()
                            // Prefer a stylus pointer if one is present; otherwise use the first.
                            val ch = event.changes.firstOrNull { it.type == PointerType.Stylus }
                                ?: event.changes.firstOrNull()
                                ?: continue

                            // Normalize within the displayed desktop rect (letterboxed area).
                            val rect = pageRect(
                                sizePx.width.toFloat(), sizePx.height.toFloat(),
                                frame?.width?.toFloat(), frame?.height?.toFloat()
                            )
                            val nx = ((ch.position.x - rect.left) / rect.width).coerceIn(0f, 1f)
                            val ny = ((ch.position.y - rect.top) / rect.height).coerceIn(0f, 1f)
                            val pressed = ch.pressed
                            val pr = if (pressed) ch.pressure.coerceIn(0f, 1f) else 0f
                            val phase = when {
                                pressed && !lastPressed -> "down"
                                pressed && lastPressed -> "move"
                                !pressed && lastPressed -> "up"
                                else -> "hover"
                            }
                            // Send on the control channel. Do NOT consume, so hover keeps flowing.
                            vm.penEvent(phase, nx, ny, pr)

                            penCount++
                            lastPen = "pen: $phase ${ch.type} x=${"%.3f".format(nx)} " +
                                "y=${"%.3f".format(ny)} p=${"%.2f".format(pr)}"
                            // Log down/up always; throttle moves/hover to keep logcat readable.
                            if (phase == "down" || phase == "up" || penCount % 20 == 0) {
                                Log.d("PenBridge", "mirror $lastPen (#$penCount)")
                            }
                            lastPressed = pressed
                        }
                    }
                }
        )

        // --- Debug readout ---
        if (debug) {
            Text(
                text = "$lastPen\nsent #$penCount",
                color = Color(0xFF8BFF9A),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(start = 12.dp, bottom = 12.dp)
                    .background(Color(0xAA000000), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }

        // --- Floating toolbar (top) ---
        Row(
            Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 10.dp)
                .background(Color(0xCC1A1E24), RoundedCornerShape(50))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MirrorButton(Icons.Filled.Keyboard, "Keyboard") { /* TODO: on-screen keyboard (v1 stub) */ }
            // Quality is driven automatically by the PC (adaptive); shown as "Auto" here.
            MirrorButton(Icons.Filled.HighQuality, "Auto") { /* PC controls quality automatically */ }
            MirrorButton(
                Icons.Filled.BugReport,
                if (debug) "Debug ✓" else "Debug",
                tint = if (debug) Color(0xFF8BFF9A) else Color.White
            ) { debug = !debug }
            MirrorButton(Icons.Filled.Close, "Disconnect", tint = Color(0xFFFF6B6B)) { vm.leaveMirror() }
        }
    }
}

@Composable
private fun MirrorButton(
    icon: ImageVector,
    label: String,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .background(Color(0x22FFFFFF), RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = tint)
        Spacer(Modifier.width(6.dp))
        Text(label, color = tint, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
    }
}
