package app.pdfcutter

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import app.pdfcutter.data.SettingsStore
import app.pdfcutter.data.Storage
import app.pdfcutter.log.DebugLog
import app.pdfcutter.ui.AppRoot
import app.pdfcutter.ui.MainViewModel
import app.pdfcutter.ui.PdfCutterTheme
import java.io.File

class MainActivity : AppCompatActivity() {
    private val vm: MainViewModel by viewModels()
    private val tag = "Activity"

    /** Ergebnis-Rückgaben für Dialoge, die eine Auswahl anstoßen. */
    val markdownText = mutableStateOf<String?>(null)
    val markdownBase = mutableStateOf<Uri?>(null)
    private var exportSource: File? = null
    private var awaitingAllFiles = false

    private val pickSingle = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        DebugLog.i(tag, "Einzeldatei gewählt: $uri")
        if (uri != null) vm.addDocuments(listOf(uri))
    }
    private val pickMulti = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        DebugLog.i(tag, "Mehrfachauswahl: ${uris.size} Datei(en)")
        vm.addDocuments(uris)
    }
    private val pickFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        DebugLog.i(tag, "Eingabeordner gewählt: $uri")
        if (uri != null) vm.addFolder(uri)
    }
    private val pickOutput = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        DebugLog.i(tag, "Ausgabeordner gewählt: $uri")
        if (uri != null) { vm.setOutputFolder(uri); vm.recheckIfPending() }
    }
    private val grantFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        DebugLog.i(tag, "Ordnerfreigabe: $uri")
        if (uri != null) { vm.grantInputFolder(uri); vm.recheckIfPending() }
    }
    private val pickMdBase = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) { Storage.takeTree(this, uri, write = true); markdownBase.value = uri }
    }
    private val pickMdFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val text = contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                markdownText.value = text?.removePrefix(Char(0xFEFF).toString())
                DebugLog.i(tag, "Markdown-Datei geladen: $uri (${text?.length} Zeichen)")
            } catch (e: Exception) {
                DebugLog.e(tag, "Markdown-Datei nicht lesbar", e)
                Toast.makeText(this, e.message, Toast.LENGTH_LONG).show()
            }
        }
    }
    private val exportLog = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val src = exportSource
        if (uri != null && src != null) {
            try {
                DebugLog.flush()
                contentResolver.openOutputStream(uri, "wt")?.use { os -> src.inputStream().use { it.copyTo(os) } }
                Toast.makeText(this, R.string.logs_exported, Toast.LENGTH_SHORT).show()
                DebugLog.i(tag, "Protokoll exportiert: ${src.name} → $uri")
            } catch (e: Exception) {
                DebugLog.e(tag, "Export fehlgeschlagen", e)
                Toast.makeText(this, e.message, Toast.LENGTH_LONG).show()
            }
        }
    }
    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        DebugLog.i(tag, "Benachrichtigungen erlaubt: $granted")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Standardsprache bei der Installation: BuildConfig.DEFAULT_LANGUAGE (je nach Ausgabe)
        if (!SettingsStore.flag("lang_init")) {
            SettingsStore.setFlag("lang_init")
            if (AppCompatDelegate.getApplicationLocales().isEmpty) {
                DebugLog.i(tag, "Erster Start: Sprache ${BuildConfig.DEFAULT_LANGUAGE} eingestellt")
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(BuildConfig.DEFAULT_LANGUAGE))
            }
        }
        enableEdgeToEdge()
        DebugLog.i(tag, "onCreate, Sprache=${AppCompatDelegate.getApplicationLocales().toLanguageTags()}, Vollzugriff=${Storage.hasAllFilesAccess()}")
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            PdfCutterTheme {
                AppRoot(vm = vm, actions = actions)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        if (awaitingAllFiles) {
            awaitingAllFiles = false
            DebugLog.i(tag, "Zurück aus Systemeinstellung, Vollzugriff=${Storage.hasAllFilesAccess()}")
            vm.recheckIfPending()
        }
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        val uris = ArrayList<Uri>()
        when (intent.action) {
            Intent.ACTION_VIEW -> intent.data?.let { uris += it }
            Intent.ACTION_SEND -> intentStream(intent)?.let { uris += it }
            Intent.ACTION_SEND_MULTIPLE -> uris += intentStreams(intent)
        }
        if (uris.isNotEmpty()) {
            DebugLog.i(tag, "Über ${intent.action} empfangen: ${uris.size} Datei(en)")
            vm.addDocuments(uris, temporary = true)
        }
    }

    @Suppress("DEPRECATION")
    private fun intentStream(i: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java) else i.getParcelableExtra(Intent.EXTRA_STREAM)

    @Suppress("DEPRECATION")
    private fun intentStreams(i: Intent): List<Uri> =
        (if (Build.VERSION.SDK_INT >= 33) i.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java) else i.getParcelableArrayListExtra(Intent.EXTRA_STREAM))
            ?: emptyList()

    /** Aktionen, die die Oberfläche auslösen kann. */
    inner class Actions {
        fun pickSingle() = launchSafe { pickSingle.launch(arrayOf("application/pdf")) }
        fun pickMulti() = launchSafe { pickMulti.launch(arrayOf("application/pdf")) }
        fun pickFolder() = launchSafe { pickFolder.launch(null) }
        fun pickOutput() = launchSafe { pickOutput.launch(null) }
        fun grantFolder(initial: Uri?) = launchSafe { grantFolder.launch(initial) }
        fun pickMarkdownBase() = launchSafe { pickMdBase.launch(null) }
        fun pickMarkdownFile() = launchSafe { pickMdFile.launch(arrayOf("text/*", "application/octet-stream")) }
        fun exportLog(file: File) {
            exportSource = file
            launchSafe { exportLog.launch(file.name) }
        }
        val markdownText get() = this@MainActivity.markdownText
        val markdownBase get() = this@MainActivity.markdownBase

        fun requestNotifications() {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        fun openAllFilesSettings() {
            awaitingAllFiles = true
            DebugLog.i(tag, "Öffne Systemeinstellung „Zugriff auf alle Dateien“")
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")))
            } catch (e: ActivityNotFoundException) {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        }

        fun setLanguage(tag: String) {
            DebugLog.i(this@MainActivity.tag, "Sprache → $tag")
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
        }

        fun currentLanguage(): String = AppCompatDelegate.getApplicationLocales().toLanguageTags().ifEmpty { BuildConfig.DEFAULT_LANGUAGE }

        fun open(uriString: String) {
            try {
                val uri = Storage.shareableUri(this@MainActivity, uriString)
                startActivity(
                    Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                )
            } catch (e: Exception) {
                DebugLog.w(tag, "Öffnen nicht möglich: $uriString", e)
                Toast.makeText(this@MainActivity, e.message, Toast.LENGTH_LONG).show()
            }
        }

        fun share(uriString: String, mime: String = "application/pdf") {
            try {
                val uri = Storage.shareableUri(this@MainActivity, uriString)
                val send = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                startActivity(Intent.createChooser(send, null))
            } catch (e: Exception) {
                DebugLog.w(tag, "Teilen nicht möglich: $uriString", e)
                Toast.makeText(this@MainActivity, e.message, Toast.LENGTH_LONG).show()
            }
        }

        fun exitApp() {
            vm.exit {
                finishAndRemoveTask()
                Process.killProcess(Process.myPid())
            }
        }

        private fun launchSafe(block: () -> Unit) {
            try { block() } catch (e: ActivityNotFoundException) {
                DebugLog.e(tag, "Keine Dateiauswahl verfügbar", e)
                Toast.makeText(this@MainActivity, e.message, Toast.LENGTH_LONG).show()
            }
        }
    }

    val actions = Actions()
}
