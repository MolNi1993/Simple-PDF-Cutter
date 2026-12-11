package app.pdfcutter.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import app.pdfcutter.log.DebugLog
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Eine ausgewählte Eingabedatei. */
data class InputItem(
    /** content://… oder file://… */
    val uri: String,
    val name: String,
    val size: Long,
    /** Ordnerfreigabe, über die die Datei gefunden wurde (Ordner-/Markdown-Auswahl). */
    val treeUri: String? = null,
    /** Dokument-ID des Ordners, in dem die Datei liegt (innerhalb von treeUri). */
    val parentDocId: String? = null,
    /** Anzeigetext für den Ordner. */
    val folderLabel: String? = null,
    /** Nur vorübergehender Lesezugriff (z. B. über „Teilen“ empfangen). */
    val temporary: Boolean = false,
) {
    val id: String get() = uri
    val isFile: Boolean get() = uri.startsWith("file:")

    fun toJson() = JSONObject().apply {
        put("uri", uri); put("name", name); put("size", size)
        put("treeUri", treeUri); put("parentDocId", parentDocId); put("folderLabel", folderLabel)
        put("temporary", temporary)
    }

    companion object {
        fun fromJson(o: JSONObject) = InputItem(
            uri = o.getString("uri"),
            name = o.optString("name", "?"),
            size = o.optLong("size", -1),
            treeUri = o.optString("treeUri").takeIf { it.isNotEmpty() && it != "null" },
            parentDocId = o.optString("parentDocId").takeIf { it.isNotEmpty() && it != "null" },
            folderLabel = o.optString("folderLabel").takeIf { it.isNotEmpty() && it != "null" },
            temporary = o.optBoolean("temporary", false),
        )
    }
}

/** Dateiliste – Auswahlvorgänge ergänzen die Liste, sie ersetzen sie nie. */
object InputRepository {
    private const val TAG = "Inputs"
    private val _items = MutableStateFlow<List<InputItem>>(emptyList())
    val items: StateFlow<List<InputItem>> get() = _items
    private lateinit var appContext: Context

    fun init(context: Context) {
        appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences("inputs", Context.MODE_PRIVATE)
        val json = prefs.getString("list", null)
        if (json != null) {
            try {
                val arr = JSONArray(json)
                _items.value = (0 until arr.length()).map { InputItem.fromJson(arr.getJSONObject(it)) }
                    .filter { !it.temporary }
            } catch (e: Exception) {
                DebugLog.w(TAG, "Gespeicherte Liste unlesbar", e)
            }
        }
        DebugLog.i(TAG, "Gespeicherte Eingaben geladen: ${_items.value.size}")
    }

    /** Fügt Einträge hinzu; gibt (neu, bereits vorhanden) zurück. */
    @Synchronized
    fun add(newItems: List<InputItem>): Pair<Int, Int> {
        val cur = _items.value.toMutableList()
        val known = cur.map { it.id }.toHashSet()
        var added = 0; var dup = 0
        for (it in newItems) {
            if (known.add(it.id)) { cur += it; added++ } else dup++
        }
        _items.value = cur
        persist()
        DebugLog.i(TAG, "Hinzugefügt: $added, bereits vorhanden: $dup, gesamt: ${cur.size}")
        return added to dup
    }

    @Synchronized
    fun remove(id: String) {
        _items.value = _items.value.filterNot { it.id == id }
        persist()
        DebugLog.i(TAG, "Entfernt: $id")
    }

    @Synchronized
    fun clear() {
        _items.value = emptyList()
        persist()
        DebugLog.i(TAG, "Eingaben zurückgesetzt")
    }

    private fun persist() {
        val arr = JSONArray()
        _items.value.filter { !it.temporary }.forEach { arr.put(it.toJson()) }
        appContext.getSharedPreferences("inputs", Context.MODE_PRIVATE).edit().putString("list", arr.toString()).apply()
    }

    // ------------------------------------------------------------------ Hilfen zum Anlegen

    fun fromDocumentUri(context: Context, uri: Uri, temporary: Boolean = false): InputItem? {
        val cr = context.contentResolver
        if (!temporary) {
            try {
                cr.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: SecurityException) {
                DebugLog.w(TAG, "Kein dauerhafter Zugriff für $uri: ${e.message}")
            }
        }
        var name: String? = null
        var size = -1L
        try {
            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    name = c.getString(0)
                    if (!c.isNull(1)) size = c.getLong(1)
                }
            }
        } catch (e: Exception) {
            DebugLog.w(TAG, "Metadaten nicht lesbar: $uri", e)
        }
        val n = name ?: uri.lastPathSegment?.substringAfterLast('/') ?: return null
        return InputItem(uri.toString(), n, size, folderLabel = folderLabelFor(uri), temporary = temporary)
    }

    fun fromFile(file: File) = InputItem(Uri.fromFile(file).toString(), file.name, file.length(), folderLabel = file.parent)

    /** Lesbarer Ordnername aus einer Dokument-ID wie "primary:Download/Bücher/a.pdf". */
    fun folderLabelFor(uri: Uri): String? = try {
        val id = DocumentsContract.getDocumentId(uri)
        when {
            id.contains(':') && !id.startsWith("msf:") && !id.startsWith("raw:") && !id.startsWith("document:") -> {
                val vol = id.substringBefore(':')
                val path = id.substringAfter(':').substringBeforeLast('/', "")
                val volName = if (vol == "primary") "" else "$vol/"
                (volName + path).ifEmpty { "/" }
            }
            id.startsWith("raw:") -> File(id.removePrefix("raw:")).parent
            else -> null
        }
    } catch (_: Exception) { null }
}
