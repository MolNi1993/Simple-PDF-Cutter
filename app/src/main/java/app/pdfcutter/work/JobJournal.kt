package app.pdfcutter.work

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.provider.DocumentsContract
import app.pdfcutter.data.InputRepository
import app.pdfcutter.log.DebugLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Auftragsjournal (V3): hält auf dem Gerät fest, welcher Auftrag läuft, welche Dateien schon
 * fertig sind und welche Ausgabedatei gerade geschrieben wird.
 *
 * Beendet Android die App mitten im Auftrag (Speicherknappheit, Akku-Optimierung, 6-Stunden-Grenze
 * für Vordergrunddienste), kann der Auftrag beim nächsten Start fortgesetzt werden:
 *  - fertige Dateien werden übersprungen (keine Duplikate „… (2).pdf“),
 *  - eine halb geschriebene Ausgabedatei wird gelöscht,
 *  - der Rest wird mit „Fortsetzen“ neu gestartet.
 *
 * Bricht der Nutzer selbst ab (Stopp, Beenden, Zurücksetzen) oder endet der Auftrag normal,
 * wird das Journal gelöscht.
 */
object JobJournal {
    private const val TAG = "Journal"
    private const val PREFS = "job_journal"
    private const val K_ACTIVE = "active"
    private const val K_IDS = "ids"
    private const val K_DONE = "done"
    private const val K_WRITING = "writing"
    private const val K_STARTED = "started"

    /** Ein unterbrochener Auftrag, der fortgesetzt werden kann. */
    data class Interrupted(val total: Int, val done: Int, val open: Int, val startedAt: Long)

    private val _interrupted = MutableStateFlow<Interrupted?>(null)
    val interrupted: StateFlow<Interrupted?> get() = _interrupted

    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    // ------------------------------------------------------------------ während des Auftrags

    /** Auftrag beginnt. */
    @Synchronized
    fun begin(ids: List<String>) {
        val p = prefs ?: return
        val keepDone = readDone(p).filterKeys { it in ids }
        p.edit()
            .putBoolean(K_ACTIVE, true)
            .putString(K_IDS, JSONArray(ids).toString())
            .putString(K_DONE, JSONObject(keepDone.mapValues { it.value }).toString())
            .remove(K_WRITING)
            .putLong(K_STARTED, System.currentTimeMillis())
            .commit()
        _interrupted.value = null
        DebugLog.i(TAG, "Auftrag begonnen: ${ids.size} Datei(en), bereits fertig aus früherem Lauf: ${keepDone.size}")
    }

    /** Ausgabedatei wird angelegt (uri) bzw. ist fertig oder gelöscht (null). */
    @Synchronized
    fun writing(uri: String?) {
        val p = prefs ?: return
        if (!p.getBoolean(K_ACTIVE, false)) return
        val e = p.edit()
        if (uri == null) e.remove(K_WRITING) else e.putString(K_WRITING, uri)
        e.commit()
    }

    /** Datei fertig: Ergebnis merken, damit sie beim Fortsetzen übersprungen wird. */
    @Synchronized
    fun done(id: String, r: ItemResult) {
        val p = prefs ?: return
        if (!p.getBoolean(K_ACTIVE, false)) return
        val done = readDone(p).toMutableMap()
        done[id] = resultToJson(r)
        p.edit().putString(K_DONE, JSONObject(done.mapValues { it.value }).toString()).remove(K_WRITING).commit()
    }

    /**
     * Auftrag zu Ende.
     * @param interruptedBySystem true, wenn Android den Auftrag beendet hat (Zeitlimit) – dann
     *   bleibt das Journal erhalten und die Oberfläche bietet „Fortsetzen“ an.
     */
    @Synchronized
    fun finish(interruptedBySystem: Boolean) {
        val p = prefs ?: return
        if (interruptedBySystem) {
            p.edit().remove(K_WRITING).commit()
            _interrupted.value = summary(p)
            DebugLog.i(TAG, "Auftrag vom System unterbrochen – Fortsetzen möglich: ${_interrupted.value}")
        } else {
            clear()
        }
    }

    /** Verwerfen bzw. Zurücksetzen. */
    @Synchronized
    fun clear() {
        prefs?.edit()?.clear()?.commit()
        _interrupted.value = null
    }

    // ------------------------------------------------------------------ beim App-Start

    /**
     * Beim Prozessstart: Gab es einen aktiven Auftrag, wurde der Prozess mitten darin beendet.
     * Halb geschriebene Ausgabe löschen, fertige Ergebnisse wiederherstellen, Hinweis anbieten.
     */
    @Synchronized
    fun recover(context: Context) {
        val p = prefs ?: return
        if (!p.getBoolean(K_ACTIVE, false)) return
        p.getString(K_WRITING, null)?.let { uri ->
            deletePartial(context, uri)
            p.edit().remove(K_WRITING).commit()
        }
        val ids = readIds(p)
        val known = InputRepository.items.value.map { it.id }.toHashSet()
        for ((id, o) in readDone(p)) if (id in known) JobState.setResult(id, resultFromJson(o))
        val s = summary(p)
        if (s == null || s.open == 0) {
            DebugLog.i(TAG, "Journal ohne offene Dateien – gelöscht")
            clear()
            return
        }
        _interrupted.value = s
        DebugLog.w(TAG, "Unterbrochener Auftrag gefunden: ${s.done} von ${s.total} fertig, ${s.open} offen (ids ${ids.size})")
    }

    private fun summary(p: SharedPreferences): Interrupted? {
        val ids = readIds(p)
        if (ids.isEmpty()) return null
        val known = InputRepository.items.value.map { it.id }.toHashSet()
        val done = readDone(p).keys
        val open = ids.count { it in known && it !in done }
        return Interrupted(ids.size, ids.count { it in done }, open, p.getLong(K_STARTED, 0L))
    }

    private fun deletePartial(context: Context, uri: String) {
        try {
            val u = Uri.parse(uri)
            val ok = if (u.scheme == "file") File(u.path ?: return).delete()
            else DocumentsContract.deleteDocument(context.contentResolver, u)
            DebugLog.i(TAG, "Unvollständige Ausgabe aus abgebrochenem Lauf gelöscht ($ok): $uri")
        } catch (e: Exception) {
            DebugLog.w(TAG, "Unvollständige Ausgabe nicht löschbar: $uri", e)
        }
    }

    private fun readIds(p: SharedPreferences): List<String> = try {
        val a = JSONArray(p.getString(K_IDS, "[]"))
        (0 until a.length()).map { a.getString(it) }
    } catch (_: Exception) { emptyList() }

    private fun readDone(p: SharedPreferences): Map<String, JSONObject> = try {
        val o = JSONObject(p.getString(K_DONE, "{}") ?: "{}")
        o.keys().asSequence().associateWith { o.getJSONObject(it) }
    } catch (_: Exception) { emptyMap() }

    internal fun resultToJson(r: ItemResult) = JSONObject().apply {
        put("status", r.status.name)
        put("outputUri", r.outputUri); put("outputName", r.outputName); put("outputLocation", r.outputLocation)
        put("inPages", r.inPages); put("outPages", r.outPages)
    }

    internal fun resultFromJson(o: JSONObject) = ItemResult(
        status = try { ItemStatus.valueOf(o.optString("status")) } catch (_: Exception) { ItemStatus.DONE },
        outputUri = o.optString("outputUri").takeIf { it.isNotEmpty() && it != "null" },
        outputName = o.optString("outputName").takeIf { it.isNotEmpty() && it != "null" },
        outputLocation = o.optString("outputLocation").takeIf { it.isNotEmpty() && it != "null" },
        inPages = o.optInt("inPages"),
        outPages = o.optInt("outPages"),
    )
}
