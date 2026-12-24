package ca.huprinsystems.penbridge.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Renders the current page (optional document background + ink strokes) to a PNG in the app's
 * external files dir and returns the file. Strokes are stored normalized, so they are scaled to
 * the output bitmap here.
 */
object Exporter {

    fun exportPage(
        context: Context,
        background: Bitmap?,
        strokes: List<StrokeData>,
        density: Float
    ): File {
        val w = background?.width ?: 1240
        val h = background?.height ?: 1754
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        if (background != null) canvas.drawBitmap(background, 0f, 0f, null)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        for (s in strokes) {
            if (s.tool == Tool.ERASER) {
                paint.color = Color.WHITE
            } else {
                paint.color = applyAlpha(s.colorArgb, s.tool)
            }
            val widthPx = s.baseWidthDp * density * toolWidthFactor(s.tool)
            val pts = s.points
            if (pts.size == 1) {
                paint.style = Paint.Style.FILL
                canvas.drawCircle(pts[0].x * w, pts[0].y * h, widthPx / 2f, paint)
                paint.style = Paint.Style.STROKE
            } else {
                for (i in 1 until pts.size) {
                    val pr = (s.pressures.getOrElse(i) { 1f } + s.pressures.getOrElse(i - 1) { 1f }) / 2f
                    paint.strokeWidth = (widthPx * (0.35f + 0.65f * pr)).coerceAtLeast(1f)
                    canvas.drawLine(
                        pts[i - 1].x * w, pts[i - 1].y * h,
                        pts[i].x * w, pts[i].y * h,
                        paint
                    )
                }
            }
        }

        val dir = File(context.getExternalFilesDir(null), "exports")
        if (!dir.exists()) dir.mkdirs()
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val file = File(dir, "penbridge-$stamp.png")
        file.outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        out.recycle()
        return file
    }

    fun toolWidthFactor(tool: Tool): Float = when (tool) {
        Tool.PEN -> 1f
        Tool.MARKER -> 1.8f
        Tool.HIGHLIGHTER -> 4f
        Tool.ERASER -> 3f
        Tool.LASER -> 1f
    }

    fun applyAlpha(argb: Int, tool: Tool): Int = when (tool) {
        Tool.HIGHLIGHTER -> (argb and 0x00FFFFFF) or (0x66 shl 24) // ~40% alpha
        Tool.MARKER -> (argb and 0x00FFFFFF) or (0xDD shl 24)
        else -> argb or (0xFF shl 24)
    }
}
