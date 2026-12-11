package app.pdfcutter.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Berechnet aus einer Graustufen-Rasterung (0 = schwarz, 255 = weiß) die Spaltenprofile,
 * mit denen der Bundsteg gefunden wird.
 */
object PageMeasurer {

    /** Zielbreite der Analyse-Rasterung (Pixel). */
    const val DEFAULT_ANALYSIS_WIDTH = 800

    /** Breite des verkleinerten Bildes für Ränder und Leerseiten. */
    const val SMALL_WIDTH = 320

    fun measure(
        index: Int,
        displayW: Float,
        displayH: Float,
        lum: ByteArray,
        w: Int,
        h: Int,
    ): PageMeasure {
        require(lum.size >= w * h) { "Pixelpuffer zu klein" }
        val y0 = (h * 0.03).toInt()
        val y1 = max(y0 + 1, (h * 0.97).toInt())
        val rows = y1 - y0

        // 1) 80. Perzentil je Spalte über ein Histogramm
        val bg = FloatArray(w)
        val hist = IntArray(256)
        val target = (rows * 0.8).toInt()
        for (x in 0 until w) {
            hist.fill(0)
            var idx = y0 * w + x
            for (y in y0 until y1) {
                hist[lum[idx].toInt() and 0xFF]++
                idx += w
            }
            var acc = 0
            var v = 0
            while (v < 255) {
                acc += hist[v]
                if (acc > target) break
                v++
            }
            bg[x] = v.toFloat()
        }
        val paper = percentile(bg, 0.90f)
        val inkThr = min(140f, paper * 0.55f)

        // 2) Linien-Konsistenz und Tintenanteil
        val d = max(2, w / 250)
        val lineCnt = IntArray(w)
        val inkCnt = IntArray(w)
        for (y in y0 until y1) {
            val off = y * w
            for (x in 0 until w) {
                val v = lum[off + x].toInt() and 0xFF
                if (v < inkThr) inkCnt[x]++
                if (x >= d && x < w - d) {
                    val l = lum[off + x - d].toInt() and 0xFF
                    val r = lum[off + x + d].toInt() and 0xFF
                    if (v < min(l, r) - 5) lineCnt[x]++
                }
            }
        }
        val line = FloatArray(w) { lineCnt[it].toFloat() / rows }
        val ink = FloatArray(w) { inkCnt[it].toFloat() / rows }

        // 3) Verkleinertes Bild (Boxfilter)
        val sw = min(SMALL_WIDTH, w)
        val sh = max(1, (h.toFloat() * sw / w).roundToInt())
        val small = downscale(lum, w, h, sw, sh)

        return PageMeasure(index, displayW, displayH, w, bg, line, ink, paper, sw, sh, small)
    }

    /** Messwerte ohne Bild (z. B. wenn die Rasterung fehlschlägt): nur das Seitenformat ist bekannt. */
    fun formatOnly(index: Int, displayW: Float, displayH: Float) =
        PageMeasure(index, displayW, displayH, 0, null, null, null, 255f, 0, 0, null)

    fun downscale(src: ByteArray, w: Int, h: Int, sw: Int, sh: Int): ByteArray {
        val out = ByteArray(sw * sh)
        for (sy in 0 until sh) {
            val ya = sy * h / sh
            val yb = max(ya + 1, (sy + 1) * h / sh)
            for (sx in 0 until sw) {
                val xa = sx * w / sw
                val xb = max(xa + 1, (sx + 1) * w / sw)
                var sum = 0L
                var n = 0
                for (y in ya until yb) {
                    val off = y * w
                    for (x in xa until xb) {
                        sum += src[off + x].toInt() and 0xFF
                        n++
                    }
                }
                out[sy * sw + sx] = (sum / max(1, n)).toInt().toByte()
            }
        }
        return out
    }

    fun percentile(values: FloatArray, q: Float): Float {
        if (values.isEmpty()) return 0f
        val s = values.copyOf()
        s.sort()
        val pos = (q * (s.size - 1)).coerceIn(0f, (s.size - 1).toFloat())
        val lo = pos.toInt()
        val hi = min(s.size - 1, lo + 1)
        val f = pos - lo
        return s[lo] * (1 - f) + s[hi] * f
    }
}
