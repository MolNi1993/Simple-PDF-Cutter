package app.pdfcutter.work

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import app.pdfcutter.MainActivity
import app.pdfcutter.R
import app.pdfcutter.data.SettingsStore
import app.pdfcutter.log.DebugLog
import app.pdfcutter.ui.formatDuration

/** Vordergrunddienst: Verarbeitung läuft weiter, wenn die App im Hintergrund ist oder der Bildschirm aus ist. */
class ProcessingService : Service() {

    companion object {
        private const val TAG = "Dienst"
        const val ACTION_START = "app.pdfcutter.START"
        const val ACTION_CANCEL = "app.pdfcutter.CANCEL"
        private const val NOTIF_PROGRESS = 1
        private const val NOTIF_DONE = 2
        const val CH_PROGRESS = "progress"
        const val CH_DONE = "done"

        @Volatile var running = false
            private set

        /**
         * Startet den Dienst. Aus der sichtbaren App wird er als normaler Dienst gestartet und
         * wechselt dann selbst in den Vordergrund. So kann ein vom System abgelehnter
         * Vordergrund-Typ die App nicht zum Absturz bringen.
         * @return false, wenn Android den Start verweigert hat
         */
        fun start(context: Context): Boolean {
            val i = Intent(context, ProcessingService::class.java).setAction(ACTION_START)
            return try {
                context.startService(i)
                true
            } catch (e: IllegalStateException) {
                DebugLog.w(TAG, "startService abgelehnt (${e.message}) – versuche startForegroundService")
                try {
                    ContextCompat.startForegroundService(context, i)
                    true
                } catch (e2: Exception) {
                    DebugLog.e(TAG, "Dienst konnte nicht gestartet werden", e2)
                    false
                }
            } catch (e: Exception) {
                DebugLog.e(TAG, "Dienst konnte nicht gestartet werden", e)
                false
            }
        }

        fun cancel(context: Context) {
            JobState.cancelRequested = true
            DebugLog.i(TAG, "Abbruch angefordert")
        }

        fun createChannels(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CH_PROGRESS, context.getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW)
                    .apply { setShowBadge(false) },
            )
            nm.createNotificationChannel(
                NotificationChannel(CH_DONE, context.getString(R.string.notif_channel_done), NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastNotif = 0L
    /** Android hat das Zeitlimit für Vordergrunddienste ausgelöst (Auftrag bleibt fortsetzbar). */
    @Volatile private var timedOut = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return try {
            handleStart(intent)
        } catch (t: Throwable) {
            DebugLog.e(TAG, "Fehler beim Start des Dienstes", t)
            if (!running) stopSelf()
            START_NOT_STICKY
        }
    }

    private fun handleStart(intent: Intent?): Int {
        if (intent?.action == ACTION_CANCEL) {
            JobState.cancelRequested = true
            DebugLog.i(TAG, "Abbruch über Benachrichtigung")
            if (!running) stopSelf()
            return START_NOT_STICKY
        }
        if (running) {
            DebugLog.w(TAG, "Start ignoriert – Auftrag läuft bereits")
            return START_NOT_STICKY
        }
        // Zuerst in den Vordergrund (Pflicht, falls über startForegroundService gestartet)
        val fgType = goForeground(buildProgress(Progress(running = true, phase = Phase.PREPARE)))
        val job = JobState.pendingJob
        if (job == null) {
            DebugLog.w(TAG, "Kein Auftrag vorhanden – Dienst endet")
            stopForegroundSafe()
            stopSelf()
            return START_NOT_STICKY
        }
        JobState.pendingJob = null
        JobState.cancelRequested = false
        running = true
        timedOut = false
        JobJournal.begin(job.items.filter { !it.temporary }.map { it.id })
        try {
            wakeLock = (getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PdfCutter:job").apply { acquire(6L * 60 * 60 * 1000) }
        } catch (e: Exception) {
            DebugLog.w(TAG, "WakeLock nicht verfügbar", e)
        }
        DebugLog.i(TAG, "Dienst gestartet (Vordergrund-Typ ${typeName(fgType)}), ${job.items.size} Datei(en)")

        scope.launch {
            try {
                Processor(applicationContext, job, SettingsStore.current) { p -> updateNotification(p) }.run()
            } catch (t: Throwable) {
                DebugLog.e(TAG, "Unerwarteter Fehler im Auftrag", t)
                JobState.progress.value = JobState.progress.value.copy(running = false, phase = Phase.DONE)
            } finally {
                finish()
            }
        }
        return START_NOT_STICKY
    }

    /**
     * Wechselt in den Vordergrund. Ruft Service.startForeground direkt auf: androidx ServiceCompat
     * filtert neuere Typen wie mediaProcessing (Android 15+) heraus, wodurch Android 17 den Start
     * als „Typ none“ ablehnte. Reihenfolge: mediaProcessing → dataSync → ohne Vordergrund.
     * @return verwendeter Typ, 0 = kein Vordergrunddienst
     */
    private fun goForeground(n: Notification): Int {
        val types = ArrayList<Int>()
        if (Build.VERSION.SDK_INT >= 35) types += ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
        types += ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        for (t in types) {
            try {
                startForeground(NOTIF_PROGRESS, n, t)
                return t
            } catch (e: Exception) {
                DebugLog.w(TAG, "Vordergrund-Typ ${typeName(t)} abgelehnt: ${e.javaClass.simpleName}: ${e.message}")
            }
        }
        DebugLog.w(TAG, "Kein Vordergrunddienst möglich – Verarbeitung läuft trotzdem (zuverlässig, solange die App sichtbar ist)")
        return 0
    }

    private fun typeName(t: Int) = when (t) {
        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC -> "dataSync"
        0x2000 -> "mediaProcessing"
        0 -> "keiner"
        else -> t.toString()
    }

    private fun stopForegroundSafe() {
        try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (_: Exception) {}
    }

    private fun finish() {
        try { wakeLock?.takeIf { it.isHeld }?.release() } catch (_: Exception) {}
        val p = JobState.progress.value
        JobJournal.finish(interruptedBySystem = timedOut)
        running = false
        stopForegroundSafe()
        try { postDone(p) } catch (e: Exception) { DebugLog.w(TAG, "Abschlussmeldung nicht möglich", e) }
        DebugLog.i(TAG, "Dienst beendet")
        stopSelf()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        DebugLog.w(TAG, "Zeitlimit des Systems für Vordergrunddienste erreicht – Auftrag wird gestoppt (fortsetzbar)")
        timedOut = true
        JobState.cancelRequested = true
        // Vordergrund sofort verlassen, sonst beendet Android die App nach wenigen Sekunden
        stopForegroundSafe()
    }

    override fun onDestroy() {
        scope.cancel()
        try { wakeLock?.takeIf { it.isHeld }?.release() } catch (_: Exception) {}
        super.onDestroy()
    }

    private fun contentIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun buildProgress(p: Progress): Notification {
        val cancel = PendingIntent.getService(
            this, 1, Intent(this, ProcessingService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val pct = (p.fraction * 100).toInt()
        val remaining = p.remainingMs?.let { formatDuration(it) } ?: "…"
        val text = getString(R.string.notif_text, "$pct %", p.fileName ?: "", remaining)
        return NotificationCompat.Builder(this, CH_PROGRESS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notif_running))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setProgress(100, pct, p.phase == Phase.PREPARE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(contentIntent())
            .addAction(0, getString(R.string.btn_stop), cancel)
            .build()
    }

    private fun updateNotification(p: Progress) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastNotif < 1000 && p.running) return
        lastNotif = now
        if (!p.running) return
        try { NotificationManagerCompat.from(this).notify(NOTIF_PROGRESS, buildProgress(p)) } catch (_: SecurityException) {}
    }

    private fun postDone(p: Progress) {
        val title = getString(if (p.phase == Phase.CANCELLED) R.string.progress_cancelled else R.string.notif_done_title)
        val text = getString(R.string.notif_done_text, p.okCount, p.failCount, formatDuration(p.elapsedMs))
        val n = NotificationCompat.Builder(this, CH_DONE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(contentIntent())
            .build()
        try { NotificationManagerCompat.from(this).notify(NOTIF_DONE, n) } catch (_: SecurityException) {}
    }
}
