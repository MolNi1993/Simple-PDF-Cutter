package app.pdfcutter.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.pdfcutter.R
import app.pdfcutter.core.PageMeasure
import app.pdfcutter.data.AppSettings
import app.pdfcutter.data.InputItem
import app.pdfcutter.data.InputRepository
import app.pdfcutter.data.SettingsStore
import app.pdfcutter.data.Storage
import app.pdfcutter.log.DebugLog
import app.pdfcutter.work.AnalysisCache
import app.pdfcutter.work.ItemResult
import app.pdfcutter.work.ItemStatus
import app.pdfcutter.work.JobJournal
import app.pdfcutter.work.JobState
import app.pdfcutter.work.PageAnalyzer
import app.pdfcutter.work.PdfCancel
import app.pdfcutter.work.ProcessingService
import app.pdfcutter.work.Progress

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val tag = "UI"
    private val ctx get() = getApplication<Application>()

    val items: StateFlow<List<InputItem>> = InputRepository.items
    val settings: StateFlow<AppSettings> = SettingsStore.state
    val progress: StateFlow<Progress> = JobState.progress
    val results: StateFlow<Map<String, ItemResult>> = JobState.results
    val overrides = AnalysisCache.overrides
    /** Von Android unterbrochener Auftrag (V3), null = keiner. */
    val interrupted: StateFlow<JobJournal.Interrupted?> = JobJournal.interrupted

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> get() = _messages

    /** Dateien ohne Schreibzugriff auf ihren Eingabeordner (Dialog). */
    val accessRequest = MutableStateFlow<List<Storage.Resolution.NeedsAccess>?>(null)
    /** Nach Freigabe/Einstellungsänderung erneut prüfen. */
    @Volatile var startPending = false

    val busy = MutableStateFlow(false)
    val exiting = MutableStateFlow(false)

    private fun msg(s: String) { _messages.tryEmit(s) }
    private fun str(id: Int, vararg a: Any) = ctx.getString(id, *a)

    // ------------------------------------------------------------------ Eingaben

    fun addDocuments(uris: List<Uri>, temporary: Boolean = false) = viewModelScope.launch {
        if (uris.isEmpty()) return@launch
        busy.value = true
        val list = withContext(Dispatchers.IO) { uris.mapNotNull { InputRepository.fromDocumentUri(ctx, it, temporary) } }
        busy.value = false
        val (added, dup) = InputRepository.add(list)
        msg(str(R.string.input_added, added, dup))
    }

    fun addFolder(tree: Uri) = viewModelScope.launch {
        busy.value = true
        try {
            val list = withContext(Dispatchers.IO) {
                Storage.takeTree(ctx, tree, write = true)
                Storage.listPdfs(ctx, tree, settings.value.includeSubfolders)
            }
            if (list.isEmpty()) msg(str(R.string.input_folder_none))
            else {
                val (added, dup) = InputRepository.add(list)
                msg(str(R.string.input_added, added, dup))
            }
        } catch (e: Exception) {
            DebugLog.e(tag, "Ordner nicht lesbar: $tree", e)
            msg(str(R.string.err_generic, e.message ?: e.javaClass.simpleName))
        } finally { busy.value = false }
    }

    suspend fun resolveMarkdown(text: String, base: Uri?): Storage.MarkdownResult = withContext(Dispatchers.IO) {
        Storage.resolveMarkdown(ctx, text, base)
    }

    fun addResolved(list: List<InputItem>) {
        val (added, dup) = InputRepository.add(list)
        msg(str(R.string.input_added, added, dup))
    }

    fun remove(item: InputItem) {
        if (ProcessingService.running) return
        InputRepository.remove(item.id)
        JobState.removeResult(item.id)
        AnalysisCache.remove(item.id)
    }

    fun reset() {
        if (ProcessingService.running) return
        InputRepository.clear()
        JobState.clearResults()
        AnalysisCache.clear()
        Storage.clearInputCache(ctx)
        JobState.progress.value = Progress()
        JobJournal.clear()
        accessRequest.value = null
        startPending = false
        DebugLog.i(tag, "Zurückgesetzt")
    }

    // ------------------------------------------------------------------ Einstellungen

    fun updateSettings(block: (AppSettings) -> AppSettings) = SettingsStore.update(block)

    fun setOutputFolder(tree: Uri) {
        Storage.takeTree(ctx, tree, write = true)
        val label = Storage.treeLabel(tree)
        SettingsStore.update { it.copy(outputTreeUri = tree.toString(), outputLabel = label) }
        DebugLog.i(tag, "Standard-Ausgabeordner: $label ($tree)")
    }

    fun clearOutputFolder() {
        SettingsStore.update { it.copy(outputTreeUri = null, outputLabel = null) }
        DebugLog.i(tag, "Ausgabe: jeweiliger Eingabeordner")
    }

    fun grantInputFolder(tree: Uri) {
        Storage.takeTree(ctx, tree, write = true)
        DebugLog.i(tag, "Eingabeordner freigegeben: ${Storage.treeLabel(tree)}")
    }

    // ------------------------------------------------------------------ Start / Stopp

    /** Prüft Ausgabeziele und startet den Dienst. skipUnresolved: Dateien ohne Ziel überspringen. */
    fun start(skipUnresolved: Boolean = false) = viewModelScope.launch {
        if (ProcessingService.running) return@launch
        val all = items.value
        if (all.isEmpty()) { msg(str(R.string.start_nothing)); return@launch }
        val todo = all.filter { results.value[it.id]?.status != ItemStatus.DONE }
        if (todo.isEmpty()) { msg(str(R.string.start_all_done)); return@launch }
        val s = settings.value
        val (targets, missing) = withContext(Dispatchers.IO) {
            val t = HashMap<String, Storage.OutTarget>()
            val m = ArrayList<Storage.Resolution.NeedsAccess>()
            for (it in todo) when (val r = Storage.resolveOutput(ctx, it, s)) {
                is Storage.Resolution.Ok -> t[it.id] = r.target
                is Storage.Resolution.NeedsAccess -> m += r
            }
            t to m
        }
        if (missing.isNotEmpty() && !skipUnresolved) {
            DebugLog.i(tag, "Schreibzugriff fehlt für ${missing.size} Datei(en): ${missing.map { it.folderLabel }}")
            accessRequest.value = missing
            startPending = true
            return@launch
        }
        accessRequest.value = null
        startPending = false
        val run = todo.filter { targets.containsKey(it.id) }
        if (run.isEmpty()) { msg(str(R.string.start_nothing)); return@launch }
        for (it in run) JobState.setResult(it.id, ItemResult(ItemStatus.PENDING))
        JobState.progress.value = Progress(running = true, fileCount = run.size)
        JobState.pendingJob = JobState.Job(run, targets)
        DebugLog.i(tag, "Auftrag: ${run.size} Datei(en)")
        if (!ProcessingService.start(ctx)) {
            JobState.pendingJob = null
            JobState.progress.value = Progress()
            for (it in run) JobState.removeResult(it.id)
            msg(str(R.string.err_service))
        }
    }

    /** Unterbrochenen Auftrag fortsetzen: fertige Dateien werden übersprungen. */
    fun resumeInterrupted() {
        DebugLog.i(tag, "Unterbrochenen Auftrag fortsetzen")
        start()
    }

    /** Hinweis auf den unterbrochenen Auftrag verwerfen (Ergebnisse bleiben sichtbar). */
    fun discardInterrupted() {
        DebugLog.i(tag, "Unterbrochenen Auftrag verworfen")
        JobJournal.clear()
    }

    fun recheckIfPending() {
        if (startPending && !ProcessingService.running) start()
    }

    fun dismissAccess() { accessRequest.value = null; startPending = false }

    fun stop() = ProcessingService.cancel(ctx)

    /** Beenden: laufenden Auftrag sauber stoppen (Teilausgabe wird gelöscht), dann schließen. */
    fun exit(onReady: () -> Unit) = viewModelScope.launch {
        exiting.value = true
        DebugLog.i(tag, "Beenden angefordert")
        if (ProcessingService.running) {
            ProcessingService.cancel(ctx)
            var waited = 0
            while (ProcessingService.running && waited < 15_000) { delay(100); waited += 100 }
        }
        DebugLog.i(tag, "App wird beendet")
        withContext(Dispatchers.IO) { DebugLog.flush() }
        onReady()
    }

    // ------------------------------------------------------------------ Vorschau

    data class PreviewState(
        val item: InputItem,
        val analyzing: Boolean = true,
        val page: Int = 0,
        val pageCount: Int = 0,
        val measures: List<PageMeasure>? = null,
        val error: String? = null,
    )

    val preview = MutableStateFlow<PreviewState?>(null)
    @Volatile private var previewCancel = false

    fun openPreview(item: InputItem) {
        previewCancel = false
        val width = settings.value.analysisWidth
        val cached = AnalysisCache.get(item.id, width)
        if (cached != null) {
            preview.value = PreviewState(item, analyzing = false, pageCount = cached.measures.size, measures = cached.measures)
            return
        }
        preview.value = PreviewState(item)
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val m = PageAnalyzer.analyze(ctx, item, width, { previewCancel }) { p, n ->
                    val cur = preview.value
                    if (cur?.item?.id == item.id) preview.value = cur.copy(page = p, pageCount = n)
                }
                AnalysisCache.put(item.id, AnalysisCache.Entry(m, width))
                if (preview.value?.item?.id == item.id) preview.value = PreviewState(item, false, m.size, m.size, m)
            } catch (e: PdfCancel) {
                DebugLog.i(tag, "Vorschau-Analyse abgebrochen")
            } catch (e: Throwable) {
                DebugLog.e(tag, "Vorschau fehlgeschlagen: ${item.name}", e)
                if (preview.value?.item?.id == item.id) preview.value = PreviewState(item, false, error = e.message ?: e.javaClass.simpleName)
            }
        }
    }

    fun closePreview() {
        previewCancel = true
        preview.value = null
    }
}
