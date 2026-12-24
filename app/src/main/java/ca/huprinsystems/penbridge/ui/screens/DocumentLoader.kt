package ca.huprinsystems.penbridge.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Base64
import java.io.ByteArrayOutputStream

/**
 * A loaded document the user annotates on top of — either a PDF (rendered page-by-page with the
 * platform [PdfRenderer]) or a single image (png / jpg / webp). No third-party libraries are used.
 *
 * Rendering is not thread-safe for PDF (PdfRenderer allows only one open page at a time), so all
 * [renderPage] calls must happen from a single background coroutine.
 */
class LoadedDocument private constructor(
    val name: String,
    val pageCount: Int,
    private val pdf: PdfRenderer?,
    private val pfd: ParcelFileDescriptor?,
    private val image: Bitmap?
) {
    /** A rendered page plus its JPEG-for-streaming (base64) and pixel size. */
    data class RenderedPage(
        val bitmap: Bitmap,
        val width: Int,
        val height: Int,
        val jpegBase64: String
    )

    /**
     * Renders page [index] so its longest side is about [longestSidePx] pixels, and also encodes
     * a JPEG (quality ~70) for transmission to the PC.
     */
    fun renderPage(index: Int, longestSidePx: Int = 1600, jpegQuality: Int = 70): RenderedPage {
        val bmp: Bitmap = when {
            image != null -> scaleToLongest(image, longestSidePx)
            pdf != null -> renderPdfPage(index, longestSidePx)
            else -> throw IllegalStateException("Empty document")
        }
        val jpeg = ByteArrayOutputStream().use { bos ->
            bmp.compress(Bitmap.CompressFormat.JPEG, jpegQuality, bos)
            Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
        }
        return RenderedPage(bmp, bmp.width, bmp.height, jpeg)
    }

    private fun renderPdfPage(index: Int, longestSidePx: Int): Bitmap {
        val page = pdf!!.openPage(index)
        try {
            val longest = maxOf(page.width, page.height).coerceAtLeast(1)
            val scale = longestSidePx.toFloat() / longest
            val w = (page.width * scale).toInt().coerceAtLeast(1)
            val h = (page.height * scale).toInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.WHITE) // PDF pages may be transparent; paper is white
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            return bmp
        } finally {
            page.close()
        }
    }

    fun close() {
        try { pdf?.close() } catch (_: Exception) {}
        try { pfd?.close() } catch (_: Exception) {}
        try { image?.recycle() } catch (_: Exception) {}
    }

    companion object {
        private fun scaleToLongest(src: Bitmap, longestSidePx: Int): Bitmap {
            val longest = maxOf(src.width, src.height).coerceAtLeast(1)
            if (longest <= longestSidePx) return src
            val scale = longestSidePx.toFloat() / longest
            val w = (src.width * scale).toInt().coerceAtLeast(1)
            val h = (src.height * scale).toInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(src, w, h, true)
        }

        /** Opens the content [uri] as either a PDF or an image, based on its mime type. */
        fun open(context: Context, uri: Uri): LoadedDocument {
            val resolver = context.contentResolver
            val mime = resolver.getType(uri) ?: ""
            val name = displayName(context, uri)
            return if (mime == "application/pdf" || name.endsWith(".pdf", ignoreCase = true)) {
                val pfd = resolver.openFileDescriptor(uri, "r")
                    ?: throw IllegalStateException("Can't open file")
                val renderer = PdfRenderer(pfd)
                LoadedDocument(name, renderer.pageCount, renderer, pfd, null)
            } else {
                val bmp = resolver.openInputStream(uri).use { input ->
                    BitmapFactory.decodeStream(input)
                } ?: throw IllegalStateException("Can't decode image")
                LoadedDocument(name, 1, null, null, bmp)
            }
        }

        private fun displayName(context: Context, uri: Uri): String {
            var result = "document"
            try {
                context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && c.moveToFirst()) {
                        c.getString(idx)?.let { result = it }
                    }
                }
            } catch (_: Exception) { /* fall back to default */ }
            return result
        }
    }
}
