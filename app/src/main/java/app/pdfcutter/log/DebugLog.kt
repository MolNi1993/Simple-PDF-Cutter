package app.pdfcutter.log

import android.content.Context
import android.os.Build
import android.util.Log
import app.pdfcutter.BuildConfig
import app.pdfcutter.data.SettingsStore
import java.io.File
import java.io.FileWriter
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Debug-Protokoll als TXT-Datei je Sitzung (App-Start).
 *
 * Aktiv:
 *  - in den ersten 24 Stunden nach der Erstinstallation,
 *  - danach im eingestellten Zeitraum nach jedem App-Start (Standard 1 Minute, bis „dauerhaft“),
 *  - jederzeit nach manueller Aktivierung (bis zum Beenden der App).
 * Abstürze werden immer protokolliert.
 */
object DebugLog {
    private const val TAG = "PdfCutter"
    private const val INSTALL_WINDOW_MS = 24L * 60 * 60 * 1000
    private const val MAX_FILES = 60

    enum class Reason { INSTALL, WINDOW, PERMANENT, MANUAL, OFF }

    private val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "DebugLog").apply { isDaemon = true } }
    private val lineFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT)
    private val fileFmt = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT)

    lateinit var logDir: File
        private set
    var sessionFile: File? = null
        private set
    var installTime: Long = 0L
        private set
    var processStart: Long = 0L
        private set
    @Volatile var manual = false
        private set
    @Volatile private var pausedNoted = false

    fun init(context: Context) {
        processStart = System.currentTimeMillis()
        logDir = File(context.filesDir, "logs").apply { mkdirs() }
        installTime = try {
            context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime
        } catch (_: Exception) { processStart }
        val file = File(logDir, "session_${fileFmt.format(Date(processStart))}.txt")
        sessionFile = file
        cleanup()
        val header = buildString {
            appendLine("PDF Cutter (${BuildConfig.VERSION_NAME}) – Debug-Protokoll")
            appendLine("Sitzungsbeginn: ${lineFmt.format(Date(processStart))}")
            appendLine("Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}), Paket ${context.packageName}")
            appendLine("Gerät: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}), Android ${Build.VERSION.RELEASE} / API ${Build.VERSION.SDK_INT}")
            appendLine("Erstinstallation: ${lineFmt.format(Date(installTime))}")
            appendLine("Protokollierung: ${statusLine()}")
            appendLine("Max. Heap: ${Runtime.getRuntime().maxMemory() / (1024 * 1024)} MB")
            appendLine("----------------------------------------------------------------")
        }
        executor.execute { try { file.appendText(header) } catch (e: Exception) { Log.e(TAG, "Log-Kopf", e) } }

        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                val sw = StringWriter(); e.printStackTrace(PrintWriter(sw))
                FileWriter(file, true).use { it.write("${lineFmt.format(Date())} [ABSTURZ] Thread ${t.name}\n$sw\n") }
            } catch (_: Throwable) {}
            previous?.uncaughtException(t, e)
        }
    }

    fun reason(now: Long = System.currentTimeMillis()): Reason {
        val s = SettingsStore.current
        return when {
            manual -> Reason.MANUAL
            s.logPermanent -> Reason.PERMANENT
            now < installTime + INSTALL_WINDOW_MS -> Reason.INSTALL
            now < processStart + s.logMinutes.coerceAtLeast(0) * 60_000L -> Reason.WINDOW
            else -> Reason.OFF
        }
    }

    /** Zeitpunkt, bis zu dem die Protokollierung aktiv bleibt (null = unbegrenzt bzw. inaktiv). */
    fun activeUntil(): Long? = when (reason()) {
        Reason.INSTALL -> maxOf(installTime + INSTALL_WINDOW_MS, processStart + SettingsStore.current.logMinutes * 60_000L)
        Reason.WINDOW -> processStart + SettingsStore.current.logMinutes * 60_000L
        else -> null
    }

    fun isActive() = reason() != Reason.OFF

    fun activateNow() {
        manual = true
        pausedNoted = false
        write("I", "Log", "Protokollierung manuell aktiviert (bis zum Beenden der App)", null, force = true)
    }

    fun statusLine(): String {
        val r = reason()
        val until = activeUntil()?.let { lineFmt.format(Date(it)) }
        return when (r) {
            Reason.INSTALL -> "aktiv (Erstinstallation) bis $until"
            Reason.WINDOW -> "aktiv (Zeitfenster nach App-Start) bis $until"
            Reason.PERMANENT -> "aktiv (dauerhaft)"
            Reason.MANUAL -> "aktiv (manuell)"
            Reason.OFF -> "inaktiv"
        }
    }

    fun d(tag: String, msg: String) = write("D", tag, msg, null)
    fun i(tag: String, msg: String) = write("I", tag, msg, null)
    fun w(tag: String, msg: String, t: Throwable? = null) = write("W", tag, msg, t)
    fun e(tag: String, msg: String, t: Throwable? = null) = write("E", tag, msg, t)

    private fun write(level: String, tag: String, msg: String, t: Throwable?, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (level == "E" || level == "W") {
            if (t != null) Log.w(TAG, "$tag: $msg", t) else Log.w(TAG, "$tag: $msg")
        } else if (BuildConfig.DEBUG) Log.d(TAG, "$tag: $msg")
        val file = sessionFile ?: return
        if (!force && !isActive()) {
            if (!pausedNoted) {
                pausedNoted = true
                val line = "${lineFmt.format(Date(now))} [I] Log: Zeitfenster abgelaufen – weitere Einträge werden nicht protokolliert\n"
                executor.execute { try { file.appendText(line) } catch (_: Exception) {} }
            }
            return
        }
        val thread = Thread.currentThread().name
        val sb = StringBuilder()
        sb.append(lineFmt.format(Date(now))).append(" [").append(level).append("] ")
            .append(tag).append(" (").append(thread).append("): ").append(msg).append('\n')
        if (t != null) {
            val sw = StringWriter(); t.printStackTrace(PrintWriter(sw)); sb.append(sw).append('\n')
        }
        val text = sb.toString()
        executor.execute { try { file.appendText(text) } catch (_: Exception) {} }
    }

    /** Wartet, bis alle Einträge geschrieben sind (vor dem Beenden / Exportieren). */
    fun flush() {
        val f = executor.submit {}
        try { f.get() } catch (_: Exception) {}
    }

    fun files(): List<File> = (logDir.listFiles { f -> f.isFile && f.name.endsWith(".txt") }?.toList() ?: emptyList())
        .sortedByDescending { it.name }

    fun deleteAllExceptCurrent(): Int {
        var n = 0
        for (f in files()) if (f != sessionFile && f.delete()) n++
        return n
    }

    private fun cleanup() {
        val all = files()
        if (all.size > MAX_FILES) all.drop(MAX_FILES).forEach { it.delete() }
    }
}
