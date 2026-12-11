package app.pdfcutter.work

import android.content.Context
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import app.pdfcutter.R
import app.pdfcutter.core.DocPlan
import app.pdfcutter.core.EtaEstimator
import app.pdfcutter.core.PageMeasure
import app.pdfcutter.core.PageMeasurer
import app.pdfcutter.core.PdfSplitter
import app.pdfcutter.core.SplitPlanner
import app.pdfcutter.data.AppSettings
import app.pdfcutter.data.InputItem
import app.pdfcutter.data.Storage
import app.pdfcutter.log.DebugLog
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Verarbeitet einen Stapel: Analyse → Plan → verlustfreie Teilung → Speichern.
 * Läuft im Vordergrunddienst; Fortschritt über [JobState.progress].
 */
class Processor(
    private val ctx: Context,
    private val job: JobState.Job,
    private val settings: AppSettings,
    private val onProgress: (Progress) -> Unit,
) {
    private val tag = "Verarbeitung"
    private val startWall = System.currentTimeMillis()
    private val startMono = SystemClock.elapsedRealtime()
    private var totalUnits = 1.0
    private var doneUnits = 0.0
    private var lastEmit = 0L
    /** Geglättete Restzeit (V3): keine Sprünge bei unterschiedlich großen Dateien. */
    private val eta = EtaEstimator()
    private var progress = Progress(running = true, phase = Phase.PREPARE, startedAt = startWall, fileCount = job.items.size)

    private fun cancelled() = JobState.cancelRequested

    fun run() {
        val items = job.items
        val opt = settings.splitOptions()
        DebugLog.i(tag, "Start: ${items.size} Datei(en), Optionen $opt, Analysebreite ${settings.analysisWidth}")
        emit(force = true)

        // Seitenzahlen vorab → Gesamtumfang für Prozent und Restzeit
        val counts = items.map { PageAnalyzer.pageCount(ctx, it) }
        val cachedFlags = items.map { AnalysisCache.get(it.id, settings.analysisWidth) != null }
        totalUnits = items.indices.sumOf { i ->
            val p = max(1, if (counts[i] > 0) counts[i] else 50).toDouble()
            (if (cachedFlags[i]) 0.0 else p) + writeUnits(p)
        }.coerceAtLeast(1.0)
        DebugLog.i(tag, "Seitenzahlen: $counts, Einheiten gesamt ${"%.1f".format(totalUnits)}")

        var ok = 0; var fail = 0
        for ((idx, item) in items.withIndex()) {
            if (cancelled()) break
            val pages = max(1, if (counts[idx] > 0) counts[idx] else 50).toDouble()
            val fileStartUnits = doneUnits
            val fileUnits = (if (cachedFlags[idx]) 0.0 else pages) + writeUnits(pages)
            progress = progress.copy(fileIndex = idx + 1, fileName = item.name, phase = Phase.ANALYZE, page = 0, pageCount = counts[idx].coerceAtLeast(0), bytes = 0)
            emit(force = true)
            val ok1 = try {
                processOne(item, pages, cachedFlags[idx], opt)
                true
            } catch (e: PdfCancel) {
                JobState.setResult(item.id, ItemResult(ItemStatus.CANCELLED))
                DebugLog.i(tag, "${item.name}: abgebrochen")
                null
            } catch (e: PdfSplitter.Cancelled) {
                JobState.setResult(item.id, ItemResult(ItemStatus.CANCELLED))
                DebugLog.i(tag, "${item.name}: abgebrochen")
                null
            } catch (e: Throwable) {
                val msg = message(e)
                DebugLog.e(tag, "${item.name}: Fehler – $msg", e)
                JobState.setResult(item.id, ItemResult(ItemStatus.FAILED, message = msg))
                false
            }
            when (ok1) { true -> ok++; false -> fail++; null -> {} }
            doneUnits = fileStartUnits + fileUnits
            progress = progress.copy(okCount = ok, failCount = fail)
            emit(force = true)
        }
        val wasCancelled = cancelled()
        progress = progress.copy(
            running = false,
            phase = if (wasCancelled) Phase.CANCELLED else Phase.DONE,
            fraction = if (wasCancelled) progress.fraction else 1f,
            remainingMs = if (wasCancelled) null else 0L,
            okCount = ok, failCount = fail,
        )
        emit(force = true)
        DebugLog.i(tag, "Ende: $ok erfolgreich, $fail Fehler, abgebrochen=$wasCancelled, Dauer ${SystemClock.elapsedRealtime() - startMono} ms")
    }

    private fun writeUnits(pages: Double) = max(1.0, pages * 0.25)

    private fun processOne(item: InputItem, pagesEst: Double, cached: Boolean, opt: app.pdfcutter.core.SplitOptions) {
        val base = doneUnits
        val t0 = SystemClock.elapsedRealtime()
        DebugLog.i(tag, "Datei: ${item.name} (${item.size} Bytes) uri=${item.uri}")

        // 1) Analyse
        JobState.setResult(item.id, ItemResult(ItemStatus.ANALYZING))
        val measures: List<PageMeasure> = AnalysisCache.get(item.id, settings.analysisWidth)?.measures ?: try {
            val m = PageAnalyzer.analyze(ctx, item, settings.analysisWidth, ::cancelled) { p, n ->
                doneUnits = base + p.toDouble() / n * pagesEst
                progress = progress.copy(phase = Phase.ANALYZE, page = p, pageCount = n)
                emit()
            }
            AnalysisCache.put(item.id, AnalysisCache.Entry(m, settings.analysisWidth))
            m
        } catch (e: PdfCancel) {
            throw e
        } catch (e: Exception) {
            DebugLog.w(tag, "Renderer konnte ${item.name} nicht rastern (${e.message}) – Teilung nur nach Seitenformat, Mitte")
            emptyList()
        }
        val analysisUnits = if (cached) 0.0 else pagesEst
        doneUnits = base + analysisUnits
        if (cancelled()) throw PdfCancel()

        // 2) Schreiben
        JobState.setResult(item.id, ItemResult(ItemStatus.WRITING))
        progress = progress.copy(phase = Phase.WRITE, bytes = 0)
        emit(force = true)
        val target = job.targets[item.id] ?: throw IllegalStateException(ctx.getString(R.string.err_no_access))
        val splitter = PdfSplitter { DebugLog.d("PDF", it) }
        val pfd = Storage.openRead(ctx, item)
        val channel = ParcelFileDescriptor.AutoCloseInputStream(pfd).channel
        val inputSize = channel.size()
        val doc = splitter.open(channel, ctx.cacheDir)
        var created: Storage.Created? = null
        try {
            val infos = splitter.pageInfos(doc)
            val ms = if (measures.size == infos.size) measures else {
                if (measures.isNotEmpty()) DebugLog.w(tag, "Seitenzahl Renderer ${measures.size} ≠ PDFBox ${infos.size} – nur Seitenformat")
                infos.mapIndexed { i, p -> PageMeasurer.formatOnly(i, p.displayW, p.displayH) }
            }
            var mismatch = 0
            for (i in infos.indices) {
                val a = infos[i].displayW / max(1f, infos[i].displayH)
                val b = ms[i].aspect
                if (abs(a - 1f) > 0.05f && abs(b - 1f) > 0.05f && (a > 1f) != (b > 1f)) mismatch++
            }
            if (mismatch > 0) DebugLog.w(tag, "$mismatch Seite(n) mit abweichender Ausrichtung zwischen Renderer und PDF-Struktur")
            val overrides = AnalysisCache.overridesFor(item.id)
            val plan: DocPlan = SplitPlanner.plan(ms, opt, overrides) { DebugLog.i("Plan", it) }
            DebugLog.i(tag, "Plan: ${infos.size} → ${plan.outputPageCount} Seiten, ${plan.splitCount} geteilt, ${plan.removedCount} leer entfernt, ${overrides.size} Korrektur(en)")
            val outPages = splitter.apply(doc, plan, ::cancelled)

            if (job.targets[item.id] is Storage.OutTarget.Dir) {
                val dir = (target as Storage.OutTarget.Dir).dir
                if (dir.usableSpace in 0 until (inputSize * 11 / 10)) throw java.io.IOException(ctx.getString(R.string.err_space))
            }
            val outName = item.name.replace(Regex("(?i)\\.pdf$"), "") + settings.outputSuffix + ".pdf"
            created = Storage.createOutput(ctx, target, outName)
            DebugLog.i(tag, "Ausgabe: ${created.name} in ${created.location}")
            JobJournal.writing(created.uri.toString())
            val writeBase = doneUnits
            val wu = writeUnits(pagesEst)
            val written = created.stream.use { os ->
                splitter.save(doc, os, ::cancelled) { bytes ->
                    val f = min(0.99, bytes.toDouble() / max(1L, inputSize))
                    doneUnits = writeBase + f * wu
                    progress = progress.copy(bytes = bytes)
                    emit()
                }
            }
            created.file?.let { Storage.scan(ctx, it) }
            DebugLog.i(tag, "${item.name}: fertig, ${infos.size} → $outPages Seiten, ${inputSize} → $written Bytes, ${SystemClock.elapsedRealtime() - t0} ms")
            val result = ItemResult(
                ItemStatus.DONE, outputUri = created.uri.toString(), outputName = created.name,
                outputLocation = created.location, inPages = infos.size, outPages = outPages,
            )
            JobState.setResult(item.id, result)
            JobJournal.done(item.id, result)
            created = null
        } finally {
            try { doc.close() } catch (_: Exception) {}
            created?.let {
                try { it.stream.close() } catch (_: Exception) {}
                Storage.deleteOutput(ctx, it)
                DebugLog.i(tag, "Unvollständige Ausgabe gelöscht: ${it.name}")
                JobJournal.writing(null)
            }
        }
    }

    private fun message(e: Throwable): String = when (e) {
        is InvalidPasswordException -> ctx.getString(R.string.err_password)
        is OutOfMemoryError -> ctx.getString(R.string.err_memory)
        is SecurityException -> ctx.getString(R.string.err_no_access) + " (" + (e.message ?: "") + ")"
        else -> (e.message ?: e.javaClass.simpleName)
    }

    private fun emit(force: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastEmit < 150) return
        lastEmit = now
        val elapsed = now - startMono
        val f = (doneUnits / totalUnits).toFloat().coerceIn(0f, 1f)
        val remaining = if (!progress.running && progress.phase == Phase.CANCELLED) null else eta.update(elapsed, f.toDouble())
        progress = progress.copy(fraction = f, elapsedMs = elapsed, remainingMs = remaining, emittedAt = System.currentTimeMillis())
        JobState.progress.value = progress
        onProgress(progress)
    }
}
