package app.pdfcutter.work

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import app.pdfcutter.core.PageMeasure
import app.pdfcutter.core.PageMeasurer
import app.pdfcutter.data.InputItem
import app.pdfcutter.data.Storage
import app.pdfcutter.log.DebugLog
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Rastert jede Seite mit dem Android-PDF-Renderer (pdfium) und misst die Spaltenprofile. */
object PageAnalyzer {
    private const val TAG = "Analyse"

    fun pageCount(context: Context, item: InputItem): Int = try {
        PdfRenderer(Storage.openRead(context, item)).use { it.pageCount }
    } catch (e: Exception) {
        DebugLog.w(TAG, "Seitenzahl nicht lesbar (${item.name}): ${e.message}")
        -1
    }

    /**
     * @param onPage Fortschritt (Seite 1-basiert, Seitenzahl)
     * @throws Exception wenn der Renderer die Datei nicht öffnen kann
     */
    fun analyze(
        context: Context,
        item: InputItem,
        width: Int,
        cancel: () -> Boolean,
        onPage: (Int, Int) -> Unit,
    ): List<PageMeasure> {
        val t0 = System.currentTimeMillis()
        val out = ArrayList<PageMeasure>()
        PdfRenderer(Storage.openRead(context, item)).use { renderer ->
            val n = renderer.pageCount
            DebugLog.i(TAG, "${item.name}: $n Seiten, Analysebreite $width px")
            var bmp: Bitmap? = null
            var pixels = IntArray(0)
            var lum = ByteArray(0)
            for (i in 0 until n) {
                if (cancel()) throw PdfCancel()
                renderer.openPage(i).use { page ->
                    val pw = page.width.toFloat()
                    val ph = page.height.toFloat()
                    if (pw <= 0f || ph <= 0f) {
                        out += PageMeasurer.formatOnly(i, max(pw, 1f), max(ph, 1f))
                    } else {
                        val w = width
                        val h = min(width * 4, max(8, (width * ph / pw).roundToInt()))
                        if (bmp == null || bmp!!.width != w || bmp!!.height != h) {
                            bmp?.recycle()
                            bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        }
                        val b = bmp!!
                        b.eraseColor(Color.WHITE)
                        page.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        if (pixels.size < w * h) { pixels = IntArray(w * h); lum = ByteArray(w * h) }
                        b.getPixels(pixels, 0, w, 0, 0, w, h)
                        toLuminance(pixels, lum, w * h)
                        out += PageMeasurer.measure(i, pw, ph, lum, w, h)
                    }
                }
                onPage(i + 1, n)
            }
            bmp?.recycle()
        }
        DebugLog.i(TAG, "${item.name}: Analyse in ${System.currentTimeMillis() - t0} ms")
        return out
    }

    fun toLuminance(px: IntArray, out: ByteArray, n: Int) {
        for (k in 0 until n) {
            val c = px[k]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            out[k] = ((r * 299 + g * 587 + b * 114) / 1000).toByte()
        }
    }
}

class PdfCancel : RuntimeException("Abgebrochen")
