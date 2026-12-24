package ca.huprinsystems.penbridge.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import ca.huprinsystems.penbridge.vm.ConnectionViewModel

/**
 * Graphics-tablet mode: the whole screen is a pen pad that controls the pointer on the PC. Hover,
 * down, move and up are streamed with pressure, normalized 0..1 within the pad. Nothing is drawn
 * on the tablet except a faint cursor dot — the user watches the PC.
 */
@Composable
fun GraphicsScreen(vm: ConnectionViewModel) {
    var sizePx by remember { mutableStateOf(IntSize.Zero) }
    var cursor by remember { mutableStateOf<Offset?>(null) }
    var pressing by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(Color(0xFF14181E))) {

        // The pad surface.
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { sizePx = it }
                .pointerInput(sizePx) {
                    if (sizePx == IntSize.Zero) return@pointerInput
                    val w = sizePx.width.toFloat()
                    val h = sizePx.height.toFloat()
                    awaitPointerEventScope {
                        var lastPressed = false
                        while (true) {
                            val event = awaitPointerEvent()
                            val ch = event.changes.firstOrNull() ?: continue
                            val pos = ch.position
                            val nx = (pos.x / w).coerceIn(0f, 1f)
                            val ny = (pos.y / h).coerceIn(0f, 1f)
                            val pressed = ch.pressed
                            val pr = if (pressed) ch.pressure.coerceIn(0f, 1f) else 0f
                            val phase = when {
                                pressed && !lastPressed -> "down"
                                pressed && lastPressed -> "move"
                                !pressed && lastPressed -> "up"
                                else -> "hover"
                            }
                            vm.penEvent(phase, nx, ny, pr)
                            cursor = pos
                            pressing = pressed
                            lastPressed = pressed
                            // Don't consume: allow the system to keep delivering hover events.
                        }
                    }
                }
        ) {
            // Faint cursor dot so the user has a little local feedback.
            Canvas(Modifier.fillMaxSize()) {
                cursor?.let { c ->
                    drawCircle(Color(0x33FFFFFF), radius = if (pressing) 16f else 10f, center = c)
                    drawCircle(Color(0x88FFFFFF), radius = 3f, center = c)
                }
            }
        }

        // Status strip (top).
        Row(
            Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .background(Color(0xCC1A1E24))
                .statusBarsPadding()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { vm.onBack() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
            }
            Spacer(Modifier.width(4.dp))
            Box(Modifier.size(8.dp).background(Color(0xFF3DDC84), CircleShape))
            Spacer(Modifier.width(8.dp))
            Text(
                "Controlling ${vm.pcName} · Pressure on",
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium
            )
        }

        // Edge shortcut buttons (placeholders for v1).
        Column(
            Modifier
                .align(Alignment.CenterEnd)
                .navigationBarsPadding()
                .padding(end = 10.dp)
                .background(Color(0xCC1A1E24), RoundedCornerShape(50))
                .padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            ShortcutButton(Icons.AutoMirrored.Filled.Undo, "Undo")
            ShortcutButton(Icons.AutoMirrored.Filled.Redo, "Redo")
            ShortcutButton(Icons.Filled.Brush, "Brush")
            ShortcutButton(Icons.Filled.Edit, "Erase")
            ShortcutButton(Icons.Filled.OpenWith, "Pan")
        }

        Text(
            "Move the S Pen over the pad to control ${vm.pcName}",
            color = Color.White.copy(alpha = 0.4f),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        )
    }
}

@Composable
private fun ShortcutButton(icon: ImageVector, label: String) {
    // Placeholder shortcuts — wired to real actions in a later version.
    IconButton(onClick = { /* TODO: map to PC shortcut keys */ }) {
        Icon(icon, contentDescription = label, tint = Color.White)
    }
}
