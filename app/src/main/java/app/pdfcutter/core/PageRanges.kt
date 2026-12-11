package app.pdfcutter.core

/**
 * Liest Seitenangaben wie "1-2, 5; 10-12, 40-" (1-basiert).
 * "-3" = Seiten 1 bis 3, "40-" = ab Seite 40 bis zum Ende, "letzte" / "last" / "end" = letzte Seite.
 */
object PageRanges {

    fun parse(text: String, pageCount: Int): Set<Int> {
        val out = HashSet<Int>()
        if (text.isBlank() || pageCount <= 0) return out
        for (rawToken in text.split(',', ';', ' ', '\n', '\t')) {
            val t = rawToken.trim().lowercase()
            if (t.isEmpty()) continue
            val token = t.replace('–', '-').replace('—', '-')
            val dash = token.indexOf('-')
            if (dash < 0) {
                num(token, pageCount)?.let { if (it in 1..pageCount) out += it }
            } else {
                val a = token.substring(0, dash).trim()
                val b = token.substring(dash + 1).trim()
                val from = if (a.isEmpty()) 1 else num(a, pageCount) ?: continue
                val to = if (b.isEmpty()) pageCount else num(b, pageCount) ?: continue
                val lo = minOf(from, to).coerceAtLeast(1)
                val hi = maxOf(from, to).coerceAtMost(pageCount)
                for (p in lo..hi) out += p
            }
        }
        return out
    }

    /** Prüft die Syntax; gibt die ungültigen Bestandteile zurück. */
    fun invalidTokens(text: String): List<String> {
        val bad = ArrayList<String>()
        for (rawToken in text.split(',', ';', ' ', '\n', '\t')) {
            val t = rawToken.trim().lowercase().replace('–', '-').replace('—', '-')
            if (t.isEmpty()) continue
            val ok = Regex("""^(\d+|last|end|letzte)?-?(\d+|last|end|letzte)?$""").matches(t) && t != "-"
            if (!ok) bad += rawToken.trim()
        }
        return bad
    }

    private fun num(s: String, pageCount: Int): Int? = when (s) {
        "last", "end", "letzte" -> pageCount
        else -> s.toIntOrNull()
    }
}
