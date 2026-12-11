import app.pdfcutter.core.*
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/** Liest einen Plan (TSV aus dem Desktop-Test) und teilt mit PDFBox-Android. */
fun main(args: Array<String>) {
    val input = File(args[0]); val planFile = File(args[1]); val output = File(args[2])
    val pages = planFile.readLines().drop(1).map { line ->
        val c = line.split('\t')
        val parts = if (c[7].isBlank()) emptyList() else c[7].split(';').map { r ->
            val v = r.split(',').map { it.toFloat() }; NormRect(v[0], v[1], v[2], v[3])
        }
        PagePlan(c[0].toInt() - 1, c[1] == "true", c[2].toFloatOrNull(), GutterMethod.valueOf(c[3]), c[4].toFloat(), parts, c[6].toInt())
    }
    val splitter = PdfSplitter { }
    val doc = splitter.open(FileInputStream(input).channel, File("/tmp"))
    doc.use {
        val n = splitter.apply(doc, DocPlan(pages, 0.5f))
        var bytes = 0L
        FileOutputStream(output).use { os -> bytes = splitter.save(doc, os, { false }) { } }
        println("PDFBox-Android: ${pages.size} → $n Seiten, $bytes Bytes")
    }
}
