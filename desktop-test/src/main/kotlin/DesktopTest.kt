import app.pdfcutter.core.*
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.rendering.ImageType
import org.apache.pdfbox.rendering.PDFRenderer
import java.awt.image.DataBufferByte
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.math.roundToInt

/**
 * Aufruf: DesktopTest <eingabe.pdf> <ausgabe.pdf> [optionen…]
 * Optionen: all, center, rtl, trim, blank, overlap=1.0, never=1-2, always=5
 * Schreibt zusätzlich <ausgabe>.plan.tsv mit dem Plan je Seite.
 */
fun main(args: Array<String>) {
    if (args.firstOrNull() == "selftest") { selfTest(); return }
    val input = File(args[0]); val output = File(args[1])
    var opt = SplitOptions()
    for (a in args.drop(2)) {
        opt = when {
            a == "all" -> opt.copy(mode = SplitMode.ALL)
            a == "center" -> opt.copy(gutter = GutterMode.CENTER)
            a == "rtl" -> opt.copy(rightToLeft = true)
            a == "trim" -> opt.copy(trimBorders = true)
            a == "blank" -> opt.copy(removeBlank = true)
            a.startsWith("overlap=") -> opt.copy(overlapPercent = a.substringAfter('=').toFloat())
            a.startsWith("never=") -> opt.copy(neverSplit = a.substringAfter('='))
            a.startsWith("always=") -> opt.copy(alwaysSplit = a.substringAfter('='))
            else -> error("Unbekannte Option $a")
        }
    }
    val t0 = System.currentTimeMillis()
    val measures = ArrayList<PageMeasure>()
    PDDocument.load(input).use { doc ->
        val renderer = PDFRenderer(doc)
        val splitter = PdfSplitter()
        val infos = splitter.pageInfos(doc)
        for (i in 0 until doc.numberOfPages) {
            val info = infos[i]
            val scale = PageMeasurer.DEFAULT_ANALYSIS_WIDTH / info.displayW
            val img = renderer.renderImage(i, scale, ImageType.GRAY)
            val w = img.width; val h = img.height
            val raster = (img.raster.dataBuffer as DataBufferByte).data
            measures += PageMeasurer.measure(i, info.displayW, info.displayH, raster, w, h)
        }
    }
    val t1 = System.currentTimeMillis()
    val plan = SplitPlanner.plan(measures, opt, log = { println(it) })
    File(output.path + ".plan.tsv").printWriter().use { pw ->
        pw.println("page\tsplit\tgutter\tmethod\tscore\tparts\tremoved\trects")
        for (p in plan.pages) pw.println(
            "${p.index + 1}\t${p.split}\t${p.gutter?.let { "%.4f".format(it) } ?: "-"}\t${p.method}\t${"%.3f".format(p.score)}\t${p.parts.size}\t${p.removedParts}\t" +
                p.parts.joinToString(";") { "%.4f,%.4f,%.4f,%.4f".format(it.u0, it.v0, it.u1, it.v1) }
        )
    }
    val splitter = PdfSplitter { println(it) }
    val doc = splitter.open(FileInputStream(input).channel, null)
    doc.use {
        val n = splitter.apply(doc, plan)
        FileOutputStream(output).use { os -> splitter.save(doc, os, { false }) { } }
        val t2 = System.currentTimeMillis()
        println("Eingabe: ${measures.size} Seiten, Ausgabe: $n Seiten (${plan.splitCount} geteilt, ${plan.removedCount} leer entfernt)")
        println("Analyse ${t1 - t0} ms, Schreiben ${t2 - t1} ms, Größe ${input.length()} → ${output.length()} Bytes")
    }
}
