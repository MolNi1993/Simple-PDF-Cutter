import app.pdfcutter.core.MarkdownList
import app.pdfcutter.core.PageRanges

/** Kleine Prüfungen der Hilfsparser. */
fun selfTest() {
    fun check(name: String, ok: Boolean) { println((if (ok) "OK   " else "FEHL ") + name); if (!ok) error(name) }
    check("Bereiche", PageRanges.parse("1-2, 5; 10-12, 58-", 60) == setOf(1, 2, 5, 10, 11, 12, 58, 59, 60))
    check("Bereiche offen vorn", PageRanges.parse("-3", 10) == setOf(1, 2, 3))
    check("Bereiche letzte", PageRanges.parse("letzte", 7) == setOf(7))
    check("Bereiche Gedankenstrich", PageRanges.parse("3–4", 10) == setOf(3, 4))
    check("Bereiche ungültig", PageRanges.invalidTokens("1-2, x, 5-") == listOf("x"))
    check("Bereiche außerhalb", PageRanges.parse("0, 99, 4", 10) == setOf(4))
    val md = """
        # Bücher
        - Buch.pdf
        * [Atlas](Scans/Atlas%202024.pdf)
        1. [x] Anhang.PDF
        - [ ] Erledigt.pdf
        <!-- - Kommentar.pdf -->
        - notiz.txt
        - `Code Name.pdf`
        - /storage/emulated/0/Download/Abs.pdf
        - <Ordner/Spitz.pdf>
    """.trimIndent()
    val e = MarkdownList.parse(md).map { it.path }
    println(e)
    check("Markdown", e == listOf("Buch.pdf", "Scans/Atlas 2024.pdf", "Anhang.PDF", "Code Name.pdf", "/storage/emulated/0/Download/Abs.pdf", "Ordner/Spitz.pdf"))
}
