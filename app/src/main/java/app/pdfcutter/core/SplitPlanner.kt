package app.pdfcutter.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Entscheidet für jede Seite, ob und wo sie geteilt wird.
 *
 * Bundsteg-Erkennung in zwei Durchgängen:
 *  1. Je Seite wird im Bereich 35–65 % der Breite die beste Kandidatenspalte gesucht
 *     (senkrechte Falzlinie, Schattental der Papierhelligkeit, kein Text).
 *  2. Aus allen sicheren Treffern ergibt sich die typische Bundsteg-Lage des Dokuments
 *     (Median). Unsichere Seiten werden in der Nähe dieser Lage nachgesucht, über die
 *     textfreie Gasse bestimmt oder übernehmen die Dokumentlage.
 */
object SplitPlanner {

    private const val CONFIDENT = 0.25f
    private const val STRONG = 0.45f

    private class Prepared(val m: PageMeasure) {
        val w = m.w
        val ls = smooth(m.line!!, 3)
        val inks = smooth(m.ink!!, 3)
        val bs = smooth(m.bg!!, 3)
    }

    data class Candidate(val x: Float, val score: Float)

    fun plan(
        measures: List<PageMeasure>,
        opt: SplitOptions,
        overrides: Map<Int, PageOverride> = emptyMap(),
        log: ((String) -> Unit)? = null,
    ): DocPlan {
        val n = measures.size
        val never = PageRanges.parse(opt.neverSplit, n)
        val always = PageRanges.parse(opt.alwaysSplit, n)

        // 1) Teilen ja/nein
        val split = BooleanArray(n) { i ->
            val m = measures[i]
            val o = overrides[i]?.split
            when {
                o != null -> o
                (i + 1) in always -> true
                (i + 1) in never -> false
                opt.mode == SplitMode.ALL -> true
                else -> m.aspect >= opt.landscapeThreshold
            }
        }

        // 2) Bundsteg suchen
        val prepared = HashMap<Int, Prepared>()
        for (i in 0 until n) if (split[i] && measures[i].hasImage && measures[i].w >= 40) {
            prepared[i] = Prepared(measures[i])
        }
        val first = HashMap<Int, Candidate>()
        if (opt.gutter == GutterMode.DETECT) {
            for ((i, p) in prepared) first[i] = candidate(p, 0.5f, 0.15f, 0.6f)
        }
        val confident = first.values.filter { it.score >= CONFIDENT }.map { it.x }.sorted()
        val prior = if (confident.size >= 3) median(confident) else 0.5f
        log?.invoke("Bundsteg: ${confident.size} sichere Treffer, Dokumentlage = ${"%.4f".format(prior)}")

        val pages = ArrayList<PagePlan>(n)
        for (i in 0 until n) {
            val m = measures[i]
            if (!split[i]) {
                pages += finishPage(i, m, false, null, GutterMethod.NONE, 0f, opt)
                continue
            }
            val manual = overrides[i]?.gutter
            var gx: Float
            var method: GutterMethod
            var score = 0f
            if (manual != null) {
                gx = manual; method = GutterMethod.MANUAL
            } else if (opt.gutter == GutterMode.CENTER) {
                gx = 0.5f; method = GutterMethod.CENTER
            } else {
                val p = prepared[i]
                val c = first[i]
                if (p == null || c == null) {
                    gx = prior; method = GutterMethod.PRIOR
                } else if (c.score >= CONFIDENT && (confident.size < 3 || abs(c.x - prior) <= 0.04f)) {
                    gx = c.x; method = GutterMethod.LINE; score = c.score
                } else {
                    val near = candidate(p, prior, 0.04f, 1.0f)
                    val gap = corridor(p, prior, 0.06f)
                    when {
                        near.score >= CONFIDENT -> { gx = near.x; method = GutterMethod.LINE_NEAR; score = near.score }
                        gap != null -> { gx = gap; method = GutterMethod.GAP; score = near.score }
                        c.score >= STRONG -> { gx = c.x; method = GutterMethod.LINE_FAR; score = c.score }
                        else -> { gx = prior; method = GutterMethod.PRIOR; score = c.score }
                    }
                }
            }
            gx = gx.coerceIn(0.05f, 0.95f)
            pages += finishPage(i, m, true, gx, method, score, opt)
        }

        // Nie das gesamte Dokument entfernen
        if (pages.all { it.parts.isEmpty() }) {
            val fixed = pages.map { it.copy(parts = it.allParts.let { all -> if (opt.rightToLeft) all.reversed() else all }, removedParts = 0) }
            return DocPlan(fixed, prior)
        }
        return DocPlan(pages, prior)
    }

    private fun finishPage(
        i: Int, m: PageMeasure, split: Boolean, gx: Float?, method: GutterMethod, score: Float, opt: SplitOptions,
    ): PagePlan {
        val raw: List<NormRect> = if (split && gx != null) {
            val ov = (opt.overlapPercent / 100f).coerceIn(0f, 0.05f)
            listOf(
                NormRect(0f, 0f, min(1f, gx + ov), 1f),
                NormRect(max(0f, gx - ov), 0f, 1f, 1f),
            )
        } else listOf(NormRect.FULL)

        val trimmed = if (opt.trimBorders && m.small != null) {
            raw.mapIndexed { k, r ->
                val outerLeft = !split || k == 0
                val outerRight = !split || k == 1
                trim(m, r, outerLeft, outerRight)
            }
        } else raw

        val blank = if (opt.removeBlank && m.small != null) trimmed.map { isBlank(m, it) } else trimmed.map { false }
        val kept = trimmed.filterIndexed { k, _ -> !blank[k] }
        val ordered = if (opt.rightToLeft) kept.reversed() else kept
        return PagePlan(
            index = i, split = split, gutter = gx, method = method, score = score,
            parts = ordered, removedParts = trimmed.size - kept.size,
            allParts = trimmed, blankFlags = blank,
        )
    }

    // ---------------------------------------------------------------- Bundsteg

    private fun candidate(p: Prepared, prior: Float, halfWin: Float, penalty: Float): Candidate {
        val w = p.w
        val r = max(1, (w * 0.05f).toInt())
        val lo = max(1, ((prior - halfWin) * w).toInt())
        val hi = min(w - 1, ((prior + halfWin) * w).toInt())
        val paper = max(p.m.paper, 1f)
        var bestS = -9f
        var bestX = (prior * w).toInt()
        for (x in lo until hi) {
            var l = 0f
            for (k in max(0, x - r)..x) l = max(l, p.bs[k])
            var rr = 0f
            for (k in x..min(w - 1, x + r)) rr = max(rr, p.bs[k])
            val depth = (min(l, rr) - p.bs[x]) / paper
            val s = p.ls[x] + 3f * depth - 1.5f * p.inks[x] - penalty * abs((x + 0.5f) / w - prior)
            if (s > bestS) { bestS = s; bestX = x }
        }
        return Candidate((bestX + 0.5f) / w, bestS)
    }

    /** Längste textfreie Gasse in der Nähe der Dokumentlage. */
    private fun corridor(p: Prepared, prior: Float, halfWin: Float): Float? {
        val w = p.w
        val lo = max(1, ((prior - halfWin) * w).toInt())
        val hi = min(w - 1, ((prior + halfWin) * w).toInt())
        val px = prior * w
        var best: IntArray? = null
        var bestKey = Float.NEGATIVE_INFINITY
        var start = -1
        for (x in lo..hi) {
            val free = x < hi && p.inks[x] < 0.004f
            if (free && start < 0) start = x
            if (!free && start >= 0) {
                val a = start; val b = x
                val dist = if (px >= a && px <= b) 0f else min(abs(px - a), abs(px - b))
                val key = (b - a) - 2f * dist
                if (key > bestKey) { bestKey = key; best = intArrayOf(a, b) }
                start = -1
            }
        }
        val run = best ?: return null
        if (run[1] - run[0] < w * 0.01f) return null
        return if (px >= run[0] && px <= run[1]) prior else (run[0] + run[1]) / 2f / w
    }

    // ---------------------------------------------------------------- Ränder

    /**
     * Schneidet gleichmäßig dunkle Streifen (Scannerdeckel, Scannerglas) an den Außenkanten ab.
     * Höchstens 10 % je Kante. Die Bundsteg-Kante wird nie beschnitten.
     */
    private fun trim(m: PageMeasure, r: NormRect, outerLeft: Boolean, outerRight: Boolean): NormRect {
        val sw = m.smallW; val sh = m.smallH; val img = m.small ?: return r
        val x0 = (r.u0 * sw).toInt().coerceIn(0, sw - 1)
        val x1 = (r.u1 * sw).toInt().coerceIn(x0 + 1, sw)
        val y0 = (r.v0 * sh).toInt().coerceIn(0, sh - 1)
        val y1 = (r.v1 * sh).toInt().coerceIn(y0 + 1, sh)
        val pw = x1 - x0; val ph = y1 - y0
        if (pw < 20 || ph < 20) return r
        val paper = partPaper(img, sw, x0, x1, y0, y1)

        fun colStat(x: Int): Pair<Float, Float> {
            var s = 0.0; var s2 = 0.0
            for (y in y0 until y1) { val v = (img[y * sw + x].toInt() and 0xFF).toDouble(); s += v; s2 += v * v }
            val mean = s / ph; return mean.toFloat() to sqrt(max(0.0, s2 / ph - mean * mean)).toFloat()
        }
        fun rowStat(y: Int, xa: Int, xb: Int): Pair<Float, Float> {
            var s = 0.0; var s2 = 0.0; val n = xb - xa
            for (x in xa until xb) { val v = (img[y * sw + x].toInt() and 0xFF).toDouble(); s += v; s2 += v * v }
            val mean = s / n; return mean.toFloat() to sqrt(max(0.0, s2 / n - mean * mean)).toFloat()
        }
        fun isBorder(st: Pair<Float, Float>) = (st.first < paper - 20f && st.second < 22f) || st.first < paper * 0.45f

        fun depth(count: Int, stat: (Int) -> Pair<Float, Float>): Int {
            val maxDepth = max(1, (count * 0.10f).toInt())
            var last = -1; var borders = 0
            for (k in 0 until maxDepth) {
                if (isBorder(stat(k))) { borders++; last = k }
            }
            if (last < 0) return 0
            // Anteil der Randzeilen bis zur letzten Randzeile muss überwiegen
            var c = 0
            for (k in 0..last) if (isBorder(stat(k))) c++
            return if (c >= (last + 1) * 0.6f) last + 2 else 0
        }

        val cutL = if (outerLeft) depth(pw) { k -> colStat(x0 + k) } else 0
        val cutR = if (outerRight) depth(pw) { k -> colStat(x1 - 1 - k) } else 0
        val xa = x0 + cutL; val xb = max(xa + 1, x1 - cutR)
        val cutT = depth(ph) { k -> rowStat(y0 + k, xa, xb) }
        val cutB = depth(ph) { k -> rowStat(y1 - 1 - k, xa, xb) }

        val nu0 = r.u0 + cutL.toFloat() / sw
        val nu1 = r.u1 - cutR.toFloat() / sw
        val nv0 = r.v0 + cutT.toFloat() / sh
        val nv1 = r.v1 - cutB.toFloat() / sh
        if (nu1 - nu0 < r.width * 0.6f || nv1 - nv0 < r.height * 0.6f) return r
        return NormRect(nu0, nv0, nu1, nv1)
    }

    private fun partPaper(img: ByteArray, sw: Int, x0: Int, x1: Int, y0: Int, y1: Int): Float {
        val hist = IntArray(256)
        var n = 0
        for (y in y0 until y1) for (x in x0 until x1) { hist[img[y * sw + x].toInt() and 0xFF]++; n++ }
        val target = (n * 0.9).toInt()
        var acc = 0; var v = 0
        while (v < 255) { acc += hist[v]; if (acc > target) break; v++ }
        return v.toFloat()
    }

    // ---------------------------------------------------------------- Leerseiten

    /** Eine Hälfte gilt als leer, wenn innerhalb von 7 % Randabstand praktisch keine dunklen Pixel vorkommen. */
    fun isBlank(m: PageMeasure, r: NormRect): Boolean {
        val sw = m.smallW; val sh = m.smallH; val img = m.small ?: return false
        val mu = r.width * 0.07f; val mv = r.height * 0.07f
        val x0 = ((r.u0 + mu) * sw).toInt().coerceIn(0, sw - 1)
        val x1 = ((r.u1 - mu) * sw).toInt().coerceIn(x0 + 1, sw)
        val y0 = ((r.v0 + mv) * sh).toInt().coerceIn(0, sh - 1)
        val y1 = ((r.v1 - mv) * sh).toInt().coerceIn(y0 + 1, sh)
        val paper = partPaper(img, sw, x0, x1, y0, y1)
        if (paper < 120f) return false
        val thr = paper * 0.72f
        var dark = 0; var n = 0
        for (y in y0 until y1) for (x in x0 until x1) {
            if ((img[y * sw + x].toInt() and 0xFF) < thr) dark++
            n++
        }
        return n > 0 && dark.toFloat() / n < 0.0012f
    }

    // ---------------------------------------------------------------- Hilfen

    fun smooth(v: FloatArray, k: Int): FloatArray {
        if (k <= 1) return v.copyOf()
        val h = k / 2
        val out = FloatArray(v.size)
        for (i in v.indices) {
            var s = 0f
            for (j in i - h..i + h) s += v[j.coerceIn(0, v.size - 1)]
            out[i] = s / k
        }
        return out
    }

    private fun median(sorted: List<Float>): Float {
        val n = sorted.size
        return if (n % 2 == 1) sorted[n / 2] else (sorted[n / 2 - 1] + sorted[n / 2]) / 2f
    }
}
