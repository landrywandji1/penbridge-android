package ca.huprinsystems.penbridge.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val BarColor = Color(0xFF1A1E24)
private val BarContent = Color(0xFFE6EAF2)

/** Top bar: back, page indicator (and document name when annotating), and the live badge area. */
@Composable
fun WhiteboardTopBar(pageLabel: String, docName: String?, onBack: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(BarColor)
            .statusBarsPadding() // keep the bar below the status bar
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = BarContent)
        }
        Column(Modifier.weight(1f)) {
            Text(pageLabel, color = BarContent, style = MaterialTheme.typography.titleSmall)
            if (docName != null) {
                Text(
                    docName,
                    color = BarContent.copy(alpha = 0.6f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.width(96.dp)) // leaves room for the overlaid live badge
    }
}

/** Green "Live on PC" pill overlaid on the canvas. */
@Composable
fun LiveBadge(modifier: Modifier = Modifier) {
    Row(
        modifier
            .background(Color(0xFF17643A), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(8.dp).background(Color(0xFF3DDC84), CircleShape))
        Spacer(Modifier.width(6.dp))
        Text("Live on PC", color = Color.White, style = MaterialTheme.typography.labelMedium)
    }
}

/** Prev/next page control shown while a document is open. */
@Composable
fun PageNav(
    canPrev: Boolean,
    canNext: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier
            .background(Color(0xCC1A1E24), RoundedCornerShape(50))
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onPrev, enabled = canPrev) {
            Icon(
                Icons.Filled.ChevronLeft, "Previous page",
                tint = if (canPrev) BarContent else BarContent.copy(alpha = 0.3f)
            )
        }
        IconButton(onClick = onNext, enabled = canNext) {
            Icon(
                Icons.Filled.ChevronRight, "Next page",
                tint = if (canNext) BarContent else BarContent.copy(alpha = 0.3f)
            )
        }
    }
}

/** Tools + colors + width slider. */
@Composable
fun WhiteboardToolbar(
    tool: Tool,
    onTool: (Tool) -> Unit,
    colorArgb: Int,
    onColor: (Int) -> Unit,
    widthDp: Float,
    onWidth: (Float) -> Unit
) {
    Column(Modifier.fillMaxWidth().background(BarColor).padding(8.dp)) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (t in Tool.entries) {
                ToolChip(t.label, selected = tool == t) { onTool(t) }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            for (c in PaletteColors) {
                val selected = colorArgb == c
                Box(
                    Modifier
                        .padding(end = 10.dp)
                        .size(30.dp)
                        .background(Color(c), CircleShape)
                        .border(
                            width = if (selected) 3.dp else 1.dp,
                            color = if (selected) Color.White else Color.White.copy(alpha = 0.3f),
                            shape = CircleShape
                        )
                        .clickable { onColor(c) }
                )
            }
            Spacer(Modifier.width(8.dp))
            Text("Width", color = BarContent, style = MaterialTheme.typography.labelMedium)
            Slider(
                value = widthDp,
                onValueChange = onWidth,
                valueRange = 1f..40f,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
            )
        }
    }
}

@Composable
private fun ToolChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .background(
                if (selected) MaterialTheme.colorScheme.primary else Color(0xFF2A2F37),
                RoundedCornerShape(50)
            )
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            label,
            color = if (selected) Color.White else BarContent,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

/** Bottom bar: undo / redo / clear / add page / export / open document / blank board. */
@Composable
fun WhiteboardBottomBar(
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClear: () -> Unit,
    onAddPage: () -> Unit,
    onExport: () -> Unit,
    onOpenDoc: () -> Unit,
    onBlankBoard: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(BarColor)
            .navigationBarsPadding() // lift controls above the system navigation bar
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BottomAction("Undo", Icons.AutoMirrored.Filled.Undo, onUndo)
        BottomAction("Redo", Icons.AutoMirrored.Filled.Redo, onRedo)
        BottomAction("Clear", Icons.Filled.DeleteSweep, onClear)
        BottomAction("Add page", Icons.Filled.Add, onAddPage)
        BottomAction("Export", Icons.Filled.IosShare, onExport)
        BottomAction("Open document", Icons.Filled.FileOpen, onOpenDoc)
        BottomAction("Blank board", Icons.Filled.Dashboard, onBlankBoard)
    }
}

@Composable
private fun BottomAction(label: String, icon: ImageVector, onClick: () -> Unit) {
    Column(
        Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = BarContent)
        Spacer(Modifier.height(2.dp))
        Text(label, color = BarContent, style = MaterialTheme.typography.labelSmall)
    }
}
