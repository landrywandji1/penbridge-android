package ca.huprinsystems.penbridge.ui.screens

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import ca.huprinsystems.penbridge.vm.ConnectionViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

/**
 * Full-screen whiteboard. The user draws with the S Pen (pressure captured via pointer events);
 * every stroke is rendered locally AND streamed to the PC. A "document mode" lets the user open a
 * PDF or image and annotate it — pages are rendered locally and sent once as images, while ink
 * keeps streaming live. Stroke coordinates are normalized within the displayed page/board rect.
 */
@Composable
fun WhiteboardScreen(vm: ConnectionViewModel) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()

    // --- tool state ---
    var tool by remember { mutableStateOf(Tool.PEN) }
    var colorArgb by remember { mutableIntStateOf(PaletteColors[0]) }
    var widthDp by remember { mutableFloatStateOf(6f) }

    // --- per-page ink + redo stacks (index == page) ---
    val pages = remember { mutableStateListOf<SnapshotStateList<StrokeData>>(mutableStateListOf()) }
    val redoStacks = remember { mutableStateListOf<SnapshotStateList<StrokeData>>(mutableStateListOf()) }
    var currentPage by remember { mutableIntStateOf(0) }
    var tick by remember { mutableIntStateOf(0) } // bumped per point to invalidate the ink canvas

    // --- document state ---
    var doc by remember { mutableStateOf<LoadedDocument?>(null) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pageImage by remember { mutableStateOf<ImageBitmap?>(null) }
    val sentPages = remember { mutableStateListOf<Int>() }

    // --- transient laser dot (screen px) ---
    var laserPos by remember { mutableStateOf<Offset?>(null) }

    // --- palm rejection bookkeeping ---
    var sawStylus by remember { mutableStateOf(false) }

    val idGen = remember { AtomicLong(1L) }

    fun ensurePages(n: Int) {
        pages.clear(); redoStacks.clear()
        repeat(n.coerceAtLeast(1)) {
            pages.add(mutableStateListOf()); redoStacks.add(mutableStateListOf())
        }
    }

    // Document picker (PDF + images).
    val openLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    runCatching { LoadedDocument.open(context, uri) }.getOrNull()
                }
                if (loaded != null) {
                    doc?.close()
                    doc = loaded
                    ensurePages(loaded.pageCount)
                    currentPage = 0
                    sentPages.clear()
                    vm.docOpen(loaded.name, loaded.pageCount) // doc_open before any doc_page
                    tick++
                } else {
                    Toast.makeText(context, "Couldn't open that file", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun closeDocument() {
        doc?.close(); doc = null
        pageBitmap = null; pageImage = null
        sentPages.clear()
        ensurePages(1); currentPage = 0
        vm.docClose()
        tick++
    }

    // Render the current document page and send it to the PC the first time it's shown.
    LaunchedEffect(doc, currentPage) {
        val d = doc
        if (d == null) { pageBitmap = null; pageImage = null; return@LaunchedEffect }
        val rp = withContext(Dispatchers.IO) { runCatching { d.renderPage(currentPage) }.getOrNull() }
        if (rp != null) {
            pageBitmap = rp.bitmap
            pageImage = rp.bitmap.asImageBitmap()
            if (currentPage !in sentPages) {
                vm.docPage(currentPage, rp.width, rp.height, "jpeg", rp.jpegBase64)
                sentPages.add(currentPage)
            }
        }
    }

    // ---- actions ----
    fun goToPage(p: Int) {
        if (p < 0 || p >= pages.size) return
        currentPage = p
        vm.switchPage(p)
        tick++
    }

    fun addPage() {
        pages.add(mutableStateListOf()); redoStacks.add(mutableStateListOf())
        goToPage(pages.lastIndex)
    }

    fun undo() {
        val st = pages[currentPage]
        if (st.isNotEmpty()) {
            redoStacks[currentPage].add(st.removeAt(st.lastIndex))
            vm.undo()
            tick++
        }
    }

    fun redo() {
        val rs = redoStacks[currentPage]
        if (rs.isNotEmpty()) {
            val s = rs.removeAt(rs.lastIndex)
            pages[currentPage].add(s)
            // Protocol has no redo frame, so replay the stroke to keep the PC in sync.
            vm.strokeStart(s.id, s.tool.wire ?: "pen", hexColor(s.colorArgb), currentPage)
            s.points.forEachIndexed { i, pt ->
                vm.strokePoint(pt.x, pt.y, s.pressures.getOrElse(i) { 1f })
            }
            vm.strokeEnd(s.id)
            tick++
        }
    }

    fun clearPage() {
        pages[currentPage].clear(); redoStacks[currentPage].clear()
        vm.clearPage(currentPage)
        tick++
    }

    fun export() {
        val snapshot = pages[currentPage].toList()
        val bg = pageBitmap
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                runCatching { Exporter.exportPage(context, bg, snapshot, density) }.getOrNull()
            }
            Toast.makeText(
                context,
                if (file != null) "Saved ${file.name}" else "Export failed",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    // ---- layout ----
    Column(Modifier.fillMaxSize().background(Color(0xFF2A2F37))) {
        WhiteboardTopBar(
            pageLabel = "Page ${currentPage + 1} / ${pages.size}",
            docName = doc?.name,
            onBack = { vm.onBack() }
        )

        Box(Modifier.weight(1f).fillMaxWidth()) {
            var sizePx by remember { mutableStateOf(IntSize.Zero) }

            // page/board background
            Canvas(
                Modifier
                    .fillMaxSize()
                    .onSizeChanged { sizePx = it }
            ) {
                val img = pageImage
                if (img == null) {
                    drawRect(Color.White) // blank board
                } else {
                    drawRect(Color(0xFF2A2F37)) // letterbox behind the page
                    val r = pageRect(size.width, size.height, img.width.toFloat(), img.height.toFloat())
                    drawImage(
                        image = img,
                        dstOffset = IntOffset(r.left.toInt(), r.top.toInt()),
                        dstSize = IntSize(r.width.toInt(), r.height.toInt())
                    )
                }
            }

            // ink overlay (offscreen so the eraser can clear ink without touching the page)
            Canvas(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .pointerInput(tool, colorArgb, widthDp, currentPage, doc, sizePx) {
                        awaitEachGesture {
                            val rect = pageRect(
                                size.width.toFloat(), size.height.toFloat(),
                                pageImage?.width?.toFloat(), pageImage?.height?.toFloat()
                            )
                            fun norm(pos: Offset): Offset = Offset(
                                ((pos.x - rect.left) / rect.width).coerceIn(0f, 1f),
                                ((pos.y - rect.top) / rect.height).coerceIn(0f, 1f)
                            )

                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (down.type == PointerType.Stylus) sawStylus = true

                            // Palm rejection: once a stylus has been used, drop stray finger input.
                            if (vm.prefs.palmRejection && down.type == PointerType.Touch && sawStylus) {
                                return@awaitEachGesture
                            }

                            val startN = norm(down.position)
                            if (tool == Tool.LASER) {
                                laserPos = down.position
                                vm.laser(startN.x, startN.y)
                                down.consume()
                                var active = true
                                while (active) {
                                    val e = awaitPointerEvent()
                                    val ch = e.changes.firstOrNull { it.id == down.id }
                                    if (ch == null || !ch.pressed) active = false else {
                                        laserPos = ch.position
                                        val n = norm(ch.position)
                                        vm.laser(n.x, n.y)
                                        ch.consume()
                                    }
                                }
                                laserPos = null
                                vm.laserOff()
                            } else {
                                val id = idGen.getAndIncrement()
                                val stroke = StrokeData(id, tool, colorArgb, widthDp)
                                stroke.add(startN, down.pressure.coerceIn(0f, 1f))
                                pages[currentPage].add(stroke)
                                redoStacks[currentPage].clear()
                                vm.strokeStart(id, tool.wire ?: "pen", hexColor(colorArgb), currentPage)
                                vm.strokePoint(startN.x, startN.y, down.pressure.coerceIn(0f, 1f))
                                tick++
                                down.consume()
                                var active = true
                                while (active) {
                                    val e = awaitPointerEvent()
                                    val ch = e.changes.firstOrNull { it.id == down.id }
                                    if (ch == null || !ch.pressed) active = false else {
                                        val n = norm(ch.position)
                                        val pr = ch.pressure.coerceIn(0f, 1f)
                                        stroke.add(n, pr)
                                        vm.strokePoint(n.x, n.y, pr)
                                        tick++
                                        ch.consume()
                                    }
                                }
                                vm.strokeEnd(id)
                            }
                        }
                    }
            ) {
                @Suppress("UNUSED_EXPRESSION") tick // read to invalidate on each new point
                val rect = pageRect(
                    size.width, size.height,
                    pageImage?.width?.toFloat(), pageImage?.height?.toFloat()
                )
                drawStrokes(pages.getOrNull(currentPage) ?: emptyList(), rect, density)
                laserPos?.let { drawLaser(it) }
            }

            // "Live on PC" badge
            LiveBadge(Modifier.align(Alignment.TopEnd).padding(12.dp))

            // document page navigation (only when a doc is open)
            if (doc != null) {
                PageNav(
                    canPrev = currentPage > 0,
                    canNext = currentPage < pages.size - 1,
                    onPrev = { goToPage(currentPage - 1) },
                    onNext = { goToPage(currentPage + 1) },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp)
                )
            }
        }

        WhiteboardToolbar(
            tool = tool, onTool = { tool = it },
            colorArgb = colorArgb, onColor = { colorArgb = it },
            widthDp = widthDp, onWidth = { widthDp = it }
        )

        WhiteboardBottomBar(
            onUndo = ::undo,
            onRedo = ::redo,
            onClear = ::clearPage,
            onAddPage = ::addPage,
            onExport = ::export,
            onOpenDoc = { openLauncher.launch(arrayOf("application/pdf", "image/*")) },
            onBlankBoard = ::closeDocument
        )
    }
}

/** Computes the on-screen rectangle the page/board occupies (fit-inside, centered). */
internal fun pageRect(w: Float, h: Float, bmpW: Float?, bmpH: Float?): Rect {
    if (bmpW == null || bmpH == null || bmpW <= 0f || bmpH <= 0f) {
        return Rect(0f, 0f, w, h)
    }
    val scale = minOf(w / bmpW, h / bmpH)
    val pw = bmpW * scale
    val ph = bmpH * scale
    val left = (w - pw) / 2f
    val top = (h - ph) / 2f
    return Rect(left, top, left + pw, top + ph)
}

/** Draws all strokes of a page, converting normalized points back to screen pixels. */
private fun DrawScope.drawStrokes(strokes: List<StrokeData>, rect: Rect, density: Float) {
    for (s in strokes) {
        val eraser = s.tool == Tool.ERASER
        val color = if (eraser) Color.Transparent else composeColor(s.colorArgb, s.tool)
        val blend = if (eraser) BlendMode.Clear else BlendMode.SrcOver
        val base = s.baseWidthDp * density * Exporter.toolWidthFactor(s.tool)
        val pts = s.points
        if (pts.size == 1) {
            val p = toPx(pts[0], rect)
            drawCircle(color, radius = base / 2f, center = p, blendMode = blend)
        } else {
            for (i in 1 until pts.size) {
                val pr = (s.pressures.getOrElse(i) { 1f } + s.pressures.getOrElse(i - 1) { 1f }) / 2f
                val wpx = (base * (0.35f + 0.65f * pr)).coerceAtLeast(1f)
                drawLine(
                    color = color,
                    start = toPx(pts[i - 1], rect),
                    end = toPx(pts[i], rect),
                    strokeWidth = wpx,
                    cap = StrokeCap.Round,
                    blendMode = blend
                )
            }
        }
    }
}

private fun DrawScope.drawLaser(pos: Offset) {
    drawCircle(Color(0x55FF3B30), radius = 22f, center = pos)
    drawCircle(Color(0xFFFF3B30), radius = 9f, center = pos)
}

private fun toPx(n: Offset, rect: Rect): Offset =
    Offset(rect.left + n.x * rect.width, rect.top + n.y * rect.height)

private fun composeColor(argb: Int, tool: Tool): Color = Color(Exporter.applyAlpha(argb, tool))

/** "#RRGGBB" for the wire protocol. */
fun hexColor(argb: Int): String = String.format("#%06X", 0xFFFFFF and argb)
