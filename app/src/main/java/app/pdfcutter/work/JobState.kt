package app.pdfcutter.work

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import app.pdfcutter.core.PageMeasure
import app.pdfcutter.core.PageOverride
import app.pdfcutter.data.InputItem
import app.pdfcutter.data.Storage

enum class ItemStatus { PENDING, ANALYZING, WRITING, DONE, FAILED, CANCELLED }

data class ItemResult(
    val status: ItemStatus,
    val message: String? = null,
    val outputUri: String? = null,
    val outputName: String? = null,
    val outputLocation: String? = null,
    val inPages: Int = 0,
    val outPages: Int = 0,
)

enum class Phase { IDLE, PREPARE, ANALYZE, WRITE, DONE, CANCELLED }

data class Progress(
    val running: Boolean = false,
    val phase: Phase = Phase.IDLE,
    val fraction: Float = 0f,
    val startedAt: Long = 0L,
    val elapsedMs: Long = 0L,
    val remainingMs: Long? = null,
    /** Wanduhrzeit der letzten Aktualisierung. */
    val emittedAt: Long = 0L,
    val fileIndex: Int = 0,
    val fileCount: Int = 0,
    val fileName: String? = null,
    val page: Int = 0,
    val pageCount: Int = 0,
    val bytes: Long = 0L,
    val okCount: Int = 0,
    val failCount: Int = 0,
)

/** Gemeinsamer Zustand zwischen Oberfläche und Hintergrunddienst (gleicher Prozess). */
object JobState {
    val progress = MutableStateFlow(Progress())
    private val _results = MutableStateFlow<Map<String, ItemResult>>(emptyMap())
    val results: StateFlow<Map<String, ItemResult>> get() = _results

    @Volatile var cancelRequested = false

    /** Auftrag, den der Dienst beim Start übernimmt. */
    @Volatile var pendingJob: Job? = null

    class Job(val items: List<InputItem>, val targets: Map<String, Storage.OutTarget>)

    fun setResult(id: String, r: ItemResult) = _results.update { it + (id to r) }
    fun clearResults() { _results.value = emptyMap() }
    fun removeResult(id: String) = _results.update { it - id }
}

/** Analyse-Zwischenspeicher (Vorschau → Verarbeitung) und manuelle Korrekturen. */
object AnalysisCache {
    class Entry(val measures: List<PageMeasure>, val width: Int)

    private val entries = LinkedHashMap<String, Entry>()
    private const val MAX_PAGES = 1500

    private val _overrides = MutableStateFlow<Map<String, Map<Int, PageOverride>>>(emptyMap())
    val overrides: StateFlow<Map<String, Map<Int, PageOverride>>> get() = _overrides

    @Synchronized fun get(id: String, width: Int): Entry? = entries[id]?.takeIf { it.width == width }

    @Synchronized fun put(id: String, e: Entry) {
        entries.remove(id)
        entries[id] = e
        var total = entries.values.sumOf { it.measures.size }
        val it = entries.entries.iterator()
        while (total > MAX_PAGES && entries.size > 1 && it.hasNext()) {
            val first = it.next()
            if (first.key == id) continue
            total -= first.value.measures.size
            it.remove()
        }
    }

    @Synchronized fun remove(id: String) { entries.remove(id); _overrides.update { it - id } }

    @Synchronized fun clear() { entries.clear(); _overrides.value = emptyMap() }

    fun overridesFor(id: String): Map<Int, PageOverride> = _overrides.value[id] ?: emptyMap()

    fun setOverride(id: String, page: Int, o: PageOverride?) = _overrides.update { all ->
        val m = (all[id] ?: emptyMap()).toMutableMap()
        if (o == null || (o.split == null && o.gutter == null)) m.remove(page) else m[page] = o
        if (m.isEmpty()) all - id else all + (id to m)
    }

    fun clearOverrides(id: String) = _overrides.update { it - id }
}
