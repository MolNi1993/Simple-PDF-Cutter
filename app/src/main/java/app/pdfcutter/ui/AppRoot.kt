package app.pdfcutter.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pdfcutter.BuildConfig
import app.pdfcutter.MainActivity
import app.pdfcutter.data.SettingsStore
import app.pdfcutter.log.DebugLog
import java.io.File

/** Merker: Sprachwahl beim ersten Start erledigt. */
const val FLAG_LANGUAGE_CHOSEN = "lang_chosen"

enum class Screen { MAIN, SETTINGS, LOGS, LOG_VIEW, PREVIEW, HELP }

@Composable
fun AppRoot(vm: MainViewModel, actions: MainActivity.Actions) {
    var screen by rememberSaveable { mutableStateOf(Screen.MAIN) }
    var logFile by rememberSaveable { mutableStateOf<String?>(null) }
    val preview by vm.preview.collectAsStateWithLifecycle()

    // Sprachwahl beim allerersten Start (je nach Ausgabe, siehe BuildConfig)
    var askLanguage by rememberSaveable {
        mutableStateOf(BuildConfig.ASK_LANGUAGE_ON_FIRST_START && !SettingsStore.flag(FLAG_LANGUAGE_CHOSEN))
    }
    if (askLanguage) {
        LanguagePickerScreen(actions) {
            SettingsStore.setFlag(FLAG_LANGUAGE_CHOSEN)
            DebugLog.i("UI", "Sprachwahl beim ersten Start abgeschlossen: ${actions.currentLanguage()}")
            askLanguage = false
        }
        return
    }

    // Vorschau hat Vorrang, solange sie offen ist
    val current = if (preview != null) Screen.PREVIEW else if (screen == Screen.PREVIEW) Screen.MAIN else screen

    BackHandler(enabled = current != Screen.MAIN) {
        when (current) {
            Screen.PREVIEW -> vm.closePreview()
            Screen.LOG_VIEW -> screen = Screen.LOGS
            else -> screen = Screen.MAIN
        }
    }

    when (current) {
        Screen.MAIN -> MainScreen(
            vm = vm, actions = actions,
            onSettings = { screen = Screen.SETTINGS },
            onLogs = { screen = Screen.LOGS },
            onHelp = { screen = Screen.HELP },
        )
        Screen.SETTINGS -> SettingsScreen(vm, actions, onBack = { screen = Screen.MAIN }, onLogs = { screen = Screen.LOGS })
        Screen.LOGS -> LogsScreen(
            actions = actions,
            onBack = { screen = Screen.MAIN },
            onOpen = { f -> logFile = f.absolutePath; screen = Screen.LOG_VIEW },
        )
        Screen.LOG_VIEW -> LogViewScreen(
            file = File(logFile ?: ""), actions = actions,
            onBack = { screen = Screen.LOGS },
        )
        Screen.PREVIEW -> PreviewScreen(vm, onBack = { vm.closePreview() })
        Screen.HELP -> HelpScreen(onBack = { screen = Screen.MAIN })
    }
}
