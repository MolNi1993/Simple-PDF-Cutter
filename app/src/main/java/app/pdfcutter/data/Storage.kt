package app.pdfcutter.data

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.system.Os
import android.system.OsConstants
import androidx.core.content.FileProvider
import app.pdfcutter.core.MarkdownList
import app.pdfcutter.log.DebugLog
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

/** Zugriff auf Dateien und Ordner (Storage Access Framework und – falls erlaubt – Dateipfade). */
object Storage {
    private const val TAG = "Storage"
    const val EXTERNAL_AUTHORITY = "com.android.externalstorage.documents"
    private const val DOWNLOADS_AUTHORITY = "com.android.providers.downloads.documents"
    private const val MEDIA_AUTHORITY = "com.android.providers.media.documents"

    fun hasAllFilesAccess(): Boolean = try { Environment.isExternalStorageManager() } catch (_: Exception) { false }

    // ------------------------------------------------------------------ Lesen

    /**
     * Öffnet eine Eingabedatei zum Lesen. PdfRenderer und PDFBox brauchen wahlfreien Zugriff;
     * liefert ein Anbieter nur einen nicht positionierbaren Datenstrom (z. B. Cloud-Apps),
     * wird die Datei einmalig in den App-Cache kopiert.
     */
    fun openRead(context: Context, item: InputItem): ParcelFileDescriptor {
        val uri = Uri.parse(item.uri)
        if (uri.scheme == "file") {
            return ParcelFileDescriptor.open(File(uri.path!!), ParcelFileDescriptor.MODE_READ_ONLY)
        }
        val cached = cacheCopyFile(context, item)
        if (cached.exists() && cached.length() > 0) {
            return ParcelFileDescriptor.open(cached, ParcelFileDescriptor.MODE_READ_ONLY)
        }
        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            ?: throw java.io.FileNotFoundException("Kein Zugriff: ${item.name}")
        val seekable = try {
            Os.lseek(pfd.fileDescriptor, 0, OsConstants.SEEK_CUR); true
        } catch (_: Exception) { false }
        if (seekable) return pfd
        try { pfd.close() } catch (_: Exception) {}
        DebugLog.i(TAG, "Nicht positionierbarer Datenstrom – Kopie im Cache: ${item.name}")
        cached.parentFile?.mkdirs()
        val tmp = File(cached.path + ".part")
        context.contentResolver.openInputStream(uri)?.use { input -> tmp.outputStream().use { input.copyTo(it, 1 shl 20) } }
            ?: throw java.io.FileNotFoundException("Kein Zugriff: ${item.name}")
        tmp.renameTo(cached)
        return ParcelFileDescriptor.open(cached, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    private fun cacheCopyFile(context: Context, item: InputItem) =
        File(File(context.cacheDir, "inputs"), Integer.toHexString(item.uri.hashCode()) + ".pdf")

    /** Kopien nicht positionierbarer Eingaben löschen (beim Zurücksetzen / App-Start). */
    fun clearInputCache(context: Context) {
        File(context.cacheDir, "inputs").listFiles()?.forEach { it.delete() }
    }

    // ------------------------------------------------------------------ Ordner auflisten

    fun takeTree(context: Context, tree: Uri, write: Boolean) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or (if (write) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0)
        try {
            context.contentResolver.takePersistableUriPermission(tree, flags)
        } catch (e: SecurityException) {
            DebugLog.w(TAG, "Ordnerfreigabe nicht dauerhaft: $tree (${e.message})")
            if (write) try {
                context.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {}
        }
    }

    fun treeLabel(tree: Uri): String = try {
        val id = DocumentsContract.getTreeDocumentId(tree)
        labelForDocId(id)
    } catch (_: Exception) { tree.toString() }

    fun labelForDocId(id: String): String {
        if (!id.contains(':')) return id
        val vol = id.substringBefore(':')
        val path = id.substringAfter(':')
        val volName = if (vol == "primary") "" else "$vol/"
        return (volName + path).ifEmpty { "/" }
    }

    /** Alle PDFs eines freigegebenen Ordners (optional mit Unterordnern). */
    fun listPdfs(context: Context, tree: Uri, recursive: Boolean): List<InputItem> {
        val rootId = DocumentsContract.getTreeDocumentId(tree)
        val out = ArrayList<InputItem>()
        fun walk(docId: String, label: String, depth: Int) {
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
            val dirs = ArrayList<Pair<String, String>>()
            context.contentResolver.query(
                children,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE,
                ), null, null, null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    val mime = c.getString(2) ?: ""
                    val size = if (c.isNull(3)) -1L else c.getLong(3)
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        dirs += id to name
                    } else if (mime == "application/pdf" || name.lowercase().endsWith(".pdf")) {
                        out += InputItem(
                            uri = DocumentsContract.buildDocumentUriUsingTree(tree, id).toString(),
                            name = name, size = size, treeUri = tree.toString(), parentDocId = docId, folderLabel = label,
                        )
                    }
                }
            }
            if (recursive && depth < 12) for ((id, name) in dirs.sortedBy { it.second.lowercase() }) walk(id, "$label/$name", depth + 1)
        }
        walk(rootId, labelForDocId(rootId), 0)
        DebugLog.i(TAG, "Ordner ${labelForDocId(rootId)}: ${out.size} PDF(s), rekursiv=$recursive")
        return out.sortedWith(compareBy({ it.folderLabel ?: "" }, { it.name.lowercase() }))
    }

    // ------------------------------------------------------------------ Markdown

    data class MarkdownResult(val found: List<InputItem>, val missing: List<String>)

    fun resolveMarkdown(context: Context, text: String, baseTree: Uri?): MarkdownResult {
        val entries = MarkdownList.parse(text)
        val found = ArrayList<InputItem>()
        val missing = ArrayList<String>()
        for (e in entries) {
            val item = resolveMarkdownEntry(context, e.path, baseTree)
            if (item != null) found += item else missing += e.path
        }
        DebugLog.i(TAG, "Markdown: ${entries.size} Einträge, gefunden ${found.size}, fehlend ${missing.size}")
        return MarkdownResult(found, missing)
    }

    private fun resolveMarkdownEntry(context: Context, path: String, baseTree: Uri?): InputItem? {
        val isAbs = path.startsWith("/")
        if (isAbs && hasAllFilesAccess()) {
            val f = File(path)
            if (f.isFile && f.canRead()) return InputStore.fromFile(f)
        }
        if (baseTree == null) return null
        val rootId = DocumentsContract.getTreeDocumentId(baseTree)
        if (isAbs) {
            // Absoluter Pfad innerhalb der Freigabe (nur interner Speicher)
            val prefix = Environment.getExternalStorageDirectory().absolutePath + "/"
            if (rootId.startsWith("primary:") && path.startsWith(prefix)) {
                val docId = "primary:" + path.removePrefix(prefix)
                val rootPath = rootId.removePrefix("primary:")
                val rel = docId.removePrefix("primary:")
                if (rootPath.isEmpty() || rel.startsWith("$rootPath/")) {
                    return itemForDoc(context, baseTree, docId)
                }
            }
            return null
        }
        // Relativer Pfad: Segment für Segment im Ordner suchen
        val segments = path.split('/').filter { it.isNotEmpty() && it != "." }
        var curId = rootId
        var label = labelForDocId(rootId)
        for ((k, seg) in segments.withIndex()) {
            if (seg == "..") return null
            val child = findChild(context, baseTree, curId, seg) ?: return null
            if (k < segments.size - 1) label = "$label/$seg"
            if (k == segments.size - 1) {
                val uri = DocumentsContract.buildDocumentUriUsingTree(baseTree, child.first)
                return InputItem(uri.toString(), child.second, child.third, baseTree.toString(), curId, label)
            }
            curId = child.first
        }
        return null
    }

    private fun itemForDoc(context: Context, tree: Uri, docId: String): InputItem? {
        val uri = DocumentsContract.buildDocumentUriUsingTree(tree, docId)
        return try {
            context.contentResolver.query(
                uri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_SIZE),
                null, null, null,
            )?.use { c ->
                if (!c.moveToFirst()) null else {
                    val parent = docId.substringBeforeLast('/', docId.substringBefore(':') + ":")
                    InputItem(uri.toString(), c.getString(0), if (c.isNull(1)) -1 else c.getLong(1), tree.toString(), parent, labelForDocId(parent))
                }
            }
        } catch (_: Exception) { null }
    }

    /** (docId, Anzeigename, Größe) eines Kindes; exakter Name, sonst ohne Groß-/Kleinschreibung. */
    private fun findChild(context: Context, tree: Uri, parentId: String, name: String): Triple<String, String, Long>? {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        var ci: Triple<String, String, Long>? = null
        context.contentResolver.query(
            children,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_SIZE),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val n = c.getString(1) ?: continue
                val t = Triple(c.getString(0), n, if (c.isNull(2)) -1L else c.getLong(2))
                if (n == name) return t
                if (ci == null && n.equals(name, ignoreCase = true)) ci = t
            }
        }
        return ci
    }

    // ------------------------------------------------------------------ Ausgabeziel

    sealed class OutTarget {
        abstract val label: String
        data class Tree(val treeUri: Uri, val parentDocId: String, override val label: String) : OutTarget()
        data class Dir(val dir: File) : OutTarget() { override val label: String get() = dir.absolutePath }
    }

    sealed class Resolution {
        data class Ok(val target: OutTarget) : Resolution()
        /** Kein Schreibzugriff auf den Eingabeordner. initialUri: Ordner für den Freigabe-Dialog (falls bekannt). */
        data class NeedsAccess(val item: InputItem, val initialUri: Uri?, val folderLabel: String?, val isDownloadRoot: Boolean) : Resolution()
    }

    fun resolveOutput(context: Context, item: InputItem, settings: AppSettings): Resolution {
        // 1) Fester Standard-Ausgabeordner
        settings.outputTreeUri?.let { s ->
            val tree = Uri.parse(s)
            if (hasTreeWrite(context, tree)) {
                return Resolution.Ok(OutTarget.Tree(tree, DocumentsContract.getTreeDocumentId(tree), settings.outputLabel ?: treeLabel(tree)))
            } else DebugLog.w(TAG, "Standard-Ausgabeordner ohne Schreibrecht: $s")
        }
        // 2) Über Ordnerfreigabe hinzugefügt
        if (item.treeUri != null && item.parentDocId != null) {
            val tree = Uri.parse(item.treeUri)
            if (hasTreeWrite(context, tree)) return Resolution.Ok(OutTarget.Tree(tree, item.parentDocId, item.folderLabel ?: labelForDocId(item.parentDocId)))
        }
        val uri = Uri.parse(item.uri)
        // 3) Dateipfad
        if (uri.scheme == "file") {
            val dir = File(uri.path!!).parentFile
            if (dir != null && dir.canWrite()) return Resolution.Ok(OutTarget.Dir(dir))
            return Resolution.NeedsAccess(item, null, dir?.absolutePath, false)
        }
        // 4) Einzelne Dokument-URI: passende Ordnerfreigabe suchen
        val authority = uri.authority
        val docId = try { DocumentsContract.getDocumentId(uri) } catch (_: Exception) { null }
        var parentDocId: String? = null
        if (authority == EXTERNAL_AUTHORITY && docId != null && docId.contains(':')) {
            parentDocId = if (docId.substringAfter(':').contains('/')) docId.substringBeforeLast('/') else docId.substringBefore(':') + ":"
            for (perm in context.contentResolver.persistedUriPermissions) {
                if (!perm.isWritePermission) continue
                val pu = perm.uri
                if (pu.authority != EXTERNAL_AUTHORITY || !DocumentsContract.isTreeUri(pu)) continue
                val treeId = DocumentsContract.getTreeDocumentId(pu)
                if (isInside(parentDocId, treeId)) return Resolution.Ok(OutTarget.Tree(pu, parentDocId, labelForDocId(parentDocId)))
            }
        }
        // 5) Vollzugriff: echten Pfad bestimmen
        if (hasAllFilesAccess()) {
            val path = absolutePath(context, uri)
            if (path != null) {
                val dir = File(path).parentFile
                if (dir != null && dir.isDirectory && dir.canWrite()) return Resolution.Ok(OutTarget.Dir(dir))
            }
            DebugLog.w(TAG, "Pfad nicht bestimmbar trotz Vollzugriff: $uri")
        }
        val initial = parentDocId?.let { DocumentsContract.buildDocumentUri(EXTERNAL_AUTHORITY, it) }
        val isDownloadRoot = parentDocId == "primary:Download" || parentDocId == "primary:" ||
            (authority == DOWNLOADS_AUTHORITY)
        return Resolution.NeedsAccess(item, initial, parentDocId?.let { labelForDocId(it) } ?: item.folderLabel, isDownloadRoot)
    }

    private fun isInside(docId: String, treeId: String): Boolean =
        docId == treeId || docId.startsWith("$treeId/") || (treeId.endsWith(":") && docId.startsWith(treeId))

    fun hasTreeWrite(context: Context, tree: Uri): Boolean =
        context.contentResolver.persistedUriPermissions.any { it.uri == tree && it.isWritePermission }

    /** Absoluter Dateipfad einer Dokument-URI (nur mit Vollzugriff sinnvoll). */
    fun absolutePath(context: Context, uri: Uri): String? {
        val docId = try { DocumentsContract.getDocumentId(uri) } catch (_: Exception) { return null }
        return when (uri.authority) {
            EXTERNAL_AUTHORITY -> {
                val vol = docId.substringBefore(':')
                val rel = docId.substringAfter(':', "")
                val base = if (vol == "primary") Environment.getExternalStorageDirectory().absolutePath else "/storage/$vol"
                if (rel.isEmpty()) base else "$base/$rel"
            }
            DOWNLOADS_AUTHORITY -> when {
                docId.startsWith("raw:") -> docId.removePrefix("raw:")
                docId.startsWith("msf:") -> mediaPath(context, docId.removePrefix("msf:").toLongOrNull())
                else -> docId.toLongOrNull()?.let { id ->
                    try {
                        val u = ContentUris.withAppendedId(Uri.parse("content://downloads/public_downloads"), id)
                        dataColumn(context, u)
                    } catch (_: Exception) { null } ?: mediaPath(context, id)
                }
            }
            MEDIA_AUTHORITY -> mediaPath(context, docId.substringAfter(':').toLongOrNull())
            else -> null
        }
    }

    private fun mediaPath(context: Context, id: Long?): String? {
        if (id == null) return null
        val u = ContentUris.withAppendedId(MediaStore.Files.getContentUri("external"), id)
        return dataColumn(context, u)
    }

    @Suppress("DEPRECATION")
    private fun dataColumn(context: Context, u: Uri): String? = try {
        context.contentResolver.query(u, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    } catch (_: Exception) { null }

    // ------------------------------------------------------------------ Schreiben

    class Created(val uri: Uri, val name: String, val location: String, val file: File?, val stream: OutputStream)

    fun createOutput(context: Context, target: OutTarget, wantedName: String): Created {
        return when (target) {
            is OutTarget.Dir -> {
                var f = File(target.dir, wantedName)
                var k = 2
                val base = wantedName.removeSuffix(".pdf")
                while (f.exists()) { f = File(target.dir, "$base ($k).pdf"); k++ }
                Created(Uri.fromFile(f), f.name, target.dir.absolutePath, f, FileOutputStream(f))
            }
            is OutTarget.Tree -> {
                val parent = DocumentsContract.buildDocumentUriUsingTree(target.treeUri, target.parentDocId)
                val name = uniqueTreeName(context, target, wantedName)
                val doc = DocumentsContract.createDocument(context.contentResolver, parent, "application/pdf", name)
                    ?: throw java.io.IOException("Datei konnte nicht angelegt werden: $name")
                val realName = try {
                    context.contentResolver.query(doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
                        ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
                } catch (_: Exception) { null } ?: name
                val os = context.contentResolver.openOutputStream(doc, "wt")
                    ?: throw java.io.IOException("Ausgabe nicht beschreibbar: $realName")
                Created(doc, realName, target.label, null, os)
            }
        }
    }

    private fun uniqueTreeName(context: Context, target: OutTarget.Tree, wanted: String): String {
        val existing = HashSet<String>()
        try {
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(target.treeUri, target.parentDocId)
            context.contentResolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                while (c.moveToNext()) c.getString(0)?.let { existing += it.lowercase() }
            }
        } catch (_: Exception) {}
        if (wanted.lowercase() !in existing) return wanted
        val base = wanted.removeSuffix(".pdf")
        var k = 2
        while ("$base ($k).pdf".lowercase() in existing) k++
        return "$base ($k).pdf"
    }

    fun deleteOutput(context: Context, created: Created) {
        try {
            if (created.file != null) created.file.delete()
            else DocumentsContract.deleteDocument(context.contentResolver, created.uri)
        } catch (e: Exception) {
            DebugLog.w(TAG, "Teilausgabe nicht gelöscht: ${created.uri}", e)
        }
    }

    fun scan(context: Context, file: File) {
        MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("application/pdf"), null)
    }

    /** URI zum Öffnen/Teilen einer Ausgabe (Dateipfade über FileProvider). */
    fun shareableUri(context: Context, uriString: String): Uri {
        val uri = Uri.parse(uriString)
        return if (uri.scheme == "file") FileProvider.getUriForFile(context, context.packageName + ".files", File(uri.path!!)) else uri
    }
}

/** Kurzform, damit Storage keine Abhängigkeit auf die Repository-Initialisierung braucht. */
object InputStore {
    fun fromFile(f: File) = InputRepository.fromFile(f)
}
