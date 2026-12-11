package app.pdfcutter.core

import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.io.RandomAccessRead
import com.tom_roush.pdfbox.io.ScratchFile
import com.tom_roush.pdfbox.pdfparser.PDFParser
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotation
import java.io.BufferedOutputStream
import java.io.EOFException
import java.io.File
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InterruptedIOException
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.max
import kotlin.math.min

/**
 * Verlustfreie Teilung: Die Seiteninhalte (eingebettete Scan-Bilder) werden nicht neu
 * kodiert. Jede Doppelseite erhält zwei Seitenobjekte, die denselben Inhalt verwenden und
 * sich nur im sichtbaren Ausschnitt (MediaBox/CropBox) unterscheiden. Das Bild wird in der
 * Ausgabedatei nur einmal gespeichert.
 *
 * Diese Datei wird vom Desktop-Testprogramm mit org.apache.pdfbox übersetzt
 * (gleiche API, anderer Paketname).
 */
class PdfSplitter(private val log: (String) -> Unit = {}) {

    class Cancelled : InterruptedIOException("Abgebrochen")

    data class PageInfo(val displayW: Float, val displayH: Float, val rotation: Int)

    data class Result(val inputPages: Int, val outputPages: Int, val bytesWritten: Long)

    /** Öffnet ein PDF über einen FileChannel (positionsbasiertes Lesen, kein erneutes Öffnen nötig). */
    fun open(channel: FileChannel, tempDir: File?, password: String = ""): PDDocument {
        val mem = MemoryUsageSetting.setupMixed(48L * 1024 * 1024)
        if (tempDir != null) mem.setTempDir(tempDir)
        val source = ChannelRandomAccessRead(channel)
        try {
            val parser = PDFParser(source, password, ScratchFile(mem))
            parser.parse()
            val doc = parser.pdDocument
            if (doc.isEncrypted) {
                log("PDF ist verschlüsselt (Rechte-Passwort) – Schutz wird für die Ausgabe entfernt")
                doc.isAllSecurityToBeRemoved = true
            }
            return doc
        } catch (e: Throwable) {
            try { source.close() } catch (_: Exception) {}
            throw e
        }
    }

    fun pageInfos(doc: PDDocument): List<PageInfo> = doc.pages.map { p ->
        val box = p.cropBox
        val rot = norm(p.rotation)
        if (rot == 90 || rot == 270) PageInfo(box.height, box.width, rot) else PageInfo(box.width, box.height, rot)
    }

    /** Wendet den Plan auf das geöffnete Dokument an (verändert nur die Seitenstruktur im Speicher). */
    fun apply(doc: PDDocument, plan: DocPlan, cancel: () -> Boolean = { false }): Int {
        val tree = doc.pages
        val originals = ArrayList<PDPage>()
        for (p in tree) originals += p
        require(originals.size == plan.pages.size) {
            "Seitenzahl abweichend: PDF ${originals.size}, Plan ${plan.pages.size}"
        }
        var out = 0
        for ((i, page) in originals.withIndex()) {
            if (cancel()) throw Cancelled()
            val pp = plan.pages[i]
            if (pp.parts.isEmpty()) {
                tree.remove(page)
                log("Seite ${i + 1}: entfernt (leer)")
                continue
            }
            val rot = norm(page.rotation)
            val box = page.cropBox
            // Vererbte Attribute direkt an der Seite festhalten, bevor Kopien entstehen
            page.resources = page.resources
            page.rotation = rot

            val rects = pp.parts.map { toUser(box, rot, it) }
            val targets = ArrayList<PDPage>(rects.size)
            var prev = page
            for ((k, r) in rects.withIndex()) {
                val target = if (k == 0) page else {
                    val dict = COSDictionary(page.cosObject)
                    dict.removeItem(COSName.STRUCT_PARENTS)
                    dict.removeItem(COSName.getPDFName("Thumb"))
                    dict.removeItem(COSName.getPDFName("B"))
                    dict.removeItem(COSName.ANNOTS)
                    val clone = PDPage(dict)
                    tree.insertAfter(clone, prev)
                    prev = clone
                    clone
                }
                target.mediaBox = r
                target.cropBox = r
                target.cosObject.removeItem(COSName.TRIM_BOX)
                target.cosObject.removeItem(COSName.BLEED_BOX)
                target.cosObject.removeItem(COSName.ART_BOX)
                targets += target
            }
            if (targets.size > 1) distributeAnnotations(page, targets, rects)
            out += targets.size
            if (pp.split) {
                log(
                    "Seite ${i + 1}: geteilt bei ${"%.4f".format(pp.gutter ?: 0f)} (${pp.method}, " +
                        "Wert ${"%.2f".format(pp.score)}) → ${targets.size} Seite(n)" +
                        (if (pp.removedParts > 0) ", ${pp.removedParts} leere Hälfte(n) entfernt" else "")
                )
            }
        }
        // Seitenbeschriftungen passen nach dem Teilen nicht mehr
        doc.documentCatalog.cosObject.removeItem(COSName.PAGE_LABELS)
        return out
    }

    /** Speichert das Dokument. Fortschritt über die geschriebenen Bytes. */
    fun save(
        doc: PDDocument,
        output: OutputStream,
        cancel: () -> Boolean,
        onBytes: (Long) -> Unit,
    ): Long {
        val counting = CountingOutputStream(output, cancel, onBytes)
        val buffered = BufferedOutputStream(counting, 256 * 1024)
        doc.save(buffered) // PDFBox schließt den Datenstrom dabei selbst
        try { buffered.flush() } catch (_: IOException) {}
        return counting.count
    }

    private fun distributeAnnotations(page: PDPage, targets: List<PDPage>, rects: List<PDRectangle>) {
        val annots: List<PDAnnotation> = try { page.annotations } catch (e: IOException) { return }
        if (annots.isEmpty()) return
        val lists = List(targets.size) { ArrayList<PDAnnotation>() }
        for (a in annots) {
            val r = a.rectangle
            val k = if (r == null) 0 else {
                val cx = r.lowerLeftX + r.width / 2f
                val cy = r.lowerLeftY + r.height / 2f
                rects.indexOfFirst { cx >= it.lowerLeftX && cx <= it.upperRightX && cy >= it.lowerLeftY && cy <= it.upperRightY }
                    .let { if (it < 0) 0 else it }
            }
            lists[k] += a
        }
        for ((k, t) in targets.withIndex()) {
            if (lists[k].isEmpty()) {
                t.cosObject.removeItem(COSName.ANNOTS)
            } else {
                val arr = COSArray()
                for (a in lists[k]) {
                    arr.add(a.cosObject)
                    if (a.cosObject.containsKey(COSName.P)) a.page = t
                }
                t.cosObject.setItem(COSName.ANNOTS, arr)
            }
        }
        log("  ${annots.size} Anmerkung(en) auf ${targets.size} Seiten verteilt")
    }

    companion object {
        fun norm(rotation: Int) = ((rotation % 360) + 360) % 360

        /** Normiertes Anzeigerechteck → Rechteck im PDF-Benutzerraum der Seite. */
        fun toUser(box: PDRectangle, rot: Int, r: NormRect): PDRectangle {
            val llx = box.lowerLeftX; val lly = box.lowerLeftY
            val urx = box.upperRightX; val ury = box.upperRightY
            val w = urx - llx; val h = ury - lly
            val xs: Pair<Float, Float>
            val ys: Pair<Float, Float>
            when (rot) {
                0 -> { xs = (llx + r.u0 * w) to (llx + r.u1 * w); ys = (ury - r.v1 * h) to (ury - r.v0 * h) }
                90 -> { ys = (lly + r.u0 * h) to (lly + r.u1 * h); xs = (llx + r.v0 * w) to (llx + r.v1 * w) }
                180 -> { xs = (urx - r.u1 * w) to (urx - r.u0 * w); ys = (lly + r.v0 * h) to (lly + r.v1 * h) }
                else -> { ys = (ury - r.u1 * h) to (ury - r.u0 * h); xs = (urx - r.v1 * w) to (urx - r.v0 * w) }
            }
            val out = PDRectangle()
            out.lowerLeftX = min(xs.first, xs.second)
            out.upperRightX = max(xs.first, xs.second)
            out.lowerLeftY = min(ys.first, ys.second)
            out.upperRightY = max(ys.first, ys.second)
            return out
        }
    }

    private class CountingOutputStream(
        out: OutputStream,
        private val cancel: () -> Boolean,
        private val onBytes: (Long) -> Unit,
    ) : FilterOutputStream(out) {
        var count = 0L
        private var lastReport = 0L
        override fun write(b: Int) {
            out.write(b); count++; report()
        }
        override fun write(b: ByteArray, off: Int, len: Int) {
            out.write(b, off, len); count += len; report()
        }
        private fun report() {
            if (count - lastReport >= 256 * 1024) {
                lastReport = count
                if (cancel()) throw Cancelled()
                onBytes(count)
            }
        }
    }
}

/** RandomAccessRead über einen FileChannel mit 64-KiB-Puffer. */
class ChannelRandomAccessRead(private val channel: FileChannel) : RandomAccessRead {
    private val size = channel.size()
    private val buf = ByteBuffer.allocate(64 * 1024)
    private var bufStart = 0L
    private var bufLen = 0
    private var pos = 0L
    private var closed = false

    private fun fill(): Boolean {
        if (pos >= size) return false
        if (pos >= bufStart && pos < bufStart + bufLen) return true
        buf.clear()
        var total = 0
        while (buf.hasRemaining()) {
            val n = channel.read(buf, pos + total)
            if (n <= 0) break
            total += n
        }
        bufStart = pos
        bufLen = total
        return total > 0
    }

    override fun read(): Int {
        if (!fill()) return -1
        val b = buf.array()[(pos - bufStart).toInt()].toInt() and 0xFF
        pos++
        return b
    }

    override fun read(b: ByteArray): Int = read(b, 0, b.size)

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        if (pos >= size) return -1
        var done = 0
        while (done < len && pos < size) {
            if (len - done >= buf.capacity() && !(pos >= bufStart && pos < bufStart + bufLen)) {
                // große Lesevorgänge direkt
                val bb = ByteBuffer.wrap(b, off + done, len - done)
                val n = channel.read(bb, pos)
                if (n <= 0) break
                pos += n; done += n
            } else {
                if (!fill()) break
                val avail = (bufStart + bufLen - pos).toInt()
                val n = min(avail, len - done)
                System.arraycopy(buf.array(), (pos - bufStart).toInt(), b, off + done, n)
                pos += n; done += n
            }
        }
        return if (done == 0) -1 else done
    }

    override fun getPosition(): Long = pos

    override fun seek(position: Long) {
        if (position < 0) throw IOException("Ungültige Position $position")
        pos = position
    }

    override fun length(): Long = size

    override fun isClosed(): Boolean = closed

    override fun peek(): Int {
        val r = read()
        if (r != -1) pos--
        return r
    }

    override fun rewind(bytes: Int) {
        pos = max(0L, pos - bytes)
    }

    override fun readFully(length: Int): ByteArray {
        val b = ByteArray(length)
        var off = 0
        while (off < length) {
            val n = read(b, off, length - off)
            if (n < 0) throw EOFException()
            off += n
        }
        return b
    }

    override fun isEOF(): Boolean = pos >= size

    override fun available(): Int = min(Int.MAX_VALUE.toLong(), max(0L, size - pos)).toInt()

    override fun close() {
        if (!closed) {
            closed = true
            channel.close()
        }
    }
}
