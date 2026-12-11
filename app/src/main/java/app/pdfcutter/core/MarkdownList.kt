package app.pdfcutter.core

import java.net.URLDecoder

/**
 * Liest eine Markdown-Liste mit PDF-Pfaden.
 *
 * Unterstützt:
 *  - Aufzählungen "- datei.pdf", "* datei.pdf", "+ datei.pdf", "1. datei.pdf"
 *  - Links "[Titel](Ordner/Datei%20Name.pdf)" und "<Ordner/Datei.pdf>" – maßgeblich ist das Linkziel
 *  - Aufgabenlisten "- [x] datei.pdf" (wird übernommen) und "- [ ] datei.pdf" (wird übersprungen)
 *  - Code-Formatierung `datei.pdf`, Kommentare (<!-- … -->), Überschriften und Leerzeilen werden ignoriert
 *  - Absolute Pfade (/storage/emulated/0/…) und relative Pfade (bezogen auf einen Basisordner)
 */
object MarkdownList {

    data class Entry(val path: String, val line: Int)

    private val linkRegex = Regex("""\[[^\]]*]\(([^)]+)\)""")
    private val angleRegex = Regex("""<([^>]+\.pdf)>""", RegexOption.IGNORE_CASE)
    private val listPrefix = Regex("""^\s*(?:[-*+]|\d+[.)])\s+""")
    private val taskPrefix = Regex("""^\[([ xX])]\s*""")

    fun parse(text: String): List<Entry> {
        val out = ArrayList<Entry>()
        var inComment = false
        var inFence = false
        text.lines().forEachIndexed { idx, raw ->
            var line = raw.trim()
            if (line.startsWith("```")) { inFence = !inFence; return@forEachIndexed }
            if (inComment) {
                if (line.contains("-->")) { inComment = false; line = line.substringAfter("-->").trim() } else return@forEachIndexed
            }
            if (line.contains("<!--")) {
                val before = line.substringBefore("<!--")
                inComment = !line.substringAfter("<!--").contains("-->")
                line = before.trim()
            }
            if (line.isEmpty() || line.startsWith("#") || line.startsWith(">")) return@forEachIndexed
            line = line.replace(listPrefix, "")
            val task = taskPrefix.find(line)
            if (task != null) {
                if (task.groupValues[1] == " ") return@forEachIndexed
                line = line.substring(task.range.last + 1).trim()
            }
            val link = linkRegex.find(line)
            var path = when {
                link != null -> link.groupValues[1].trim().substringBefore(" \"")
                angleRegex.find(line) != null -> angleRegex.find(line)!!.groupValues[1]
                else -> line
            }
            path = path.trim().trim('`', '"', '\'', '*', '_').trim()
            if (path.startsWith("file://")) path = path.removePrefix("file://")
            if (path.contains('%')) {
                path = try { URLDecoder.decode(path.replace("+", "%2B"), "UTF-8") } catch (_: Exception) { path }
            }
            if (path.isEmpty()) return@forEachIndexed
            if (!path.lowercase().endsWith(".pdf")) return@forEachIndexed
            out += Entry(path, idx + 1)
        }
        return out.distinctBy { it.path }
    }
}
