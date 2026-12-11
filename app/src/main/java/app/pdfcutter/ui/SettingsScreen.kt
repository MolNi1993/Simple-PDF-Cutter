package app.pdfcutter.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import app.pdfcutter.BuildConfig
import app.pdfcutter.MainActivity
import app.pdfcutter.R
import app.pdfcutter.data.Storage
import app.pdfcutter.log.DebugLog
import java.text.DateFormat
import java.util.Date

/** Sprachen: Code und Name in der jeweiligen Sprache. */
val LANGUAGES = listOf(
    "de" to "Deutsch",
    "en" to "English",
    "zh-CN" to "中文（普通话，简体）",
    "hi" to "हिन्दी",
    "es" to "Español",
    "fr" to "Français",
    "ar" to "العربية (الفصحى)",
    "bn" to "বাংলা",
    "pt" to "Português",
    "ru" to "Русский",
    "ur" to "اردو",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: MainViewModel, actions: MainActivity.Actions, onBack: () -> Unit, onLogs: () -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    var langOpen by remember { mutableStateOf(false) }
    val current = actions.currentLanguage()
    val currentName = LANGUAGES.firstOrNull { it.first == languageCodeFor(current) }?.second ?: current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); tick++ } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
    ) { pad ->
        LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = pad.calculateTopPadding() + 8.dp, bottom = pad.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Sprache (eingeklappt)
            item {
                SectionCard(stringResource(R.string.settings_language)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { langOpen = !langOpen }.padding(vertical = 8.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(currentName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Text(stringResource(R.string.settings_language_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(if (langOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null)
                    }
                    AnimatedVisibility(langOpen) {
                        Column {
                            for ((code, name) in LANGUAGES) {
                                RadioRow(name, currentName == name) { langOpen = false; actions.setLanguage(code) }
                            }
                        }
                    }
                }
            }
            // Dateizugriff
            item {
                SectionCard(stringResource(R.string.settings_files)) {
                    val all = remember(tick) { Storage.hasAllFilesAccess() }
                    Text(stringResource(R.string.settings_all_files), style = MaterialTheme.typography.labelLarge)
                    Text(
                        stringResource(if (all) R.string.settings_all_files_on else R.string.settings_all_files_off),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedButton(onClick = actions::openAllFilesSettings) { Text(stringResource(R.string.settings_open_system)) }
                    Spacer(Modifier.height(8.dp))
                    SwitchRow(stringResource(R.string.settings_subfolders), settings.includeSubfolders) { v -> vm.updateSettings { it.copy(includeSubfolders = v) } }
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.output_folder), style = MaterialTheme.typography.labelLarge)
                    Text(settings.outputLabel ?: stringResource(R.string.output_same_as_input), style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = actions::pickOutput) { Text(stringResource(R.string.output_choose)) }
                        if (settings.outputTreeUri != null) OutlinedButton(onClick = vm::clearOutputFolder) { Text(stringResource(R.string.output_use_input)) }
                    }
                }
            }
            // Analyse
            item {
                SectionCard(stringResource(R.string.settings_analysis)) {
                    RadioRow(stringResource(R.string.settings_analysis_fast), settings.analysisWidth == 600) { vm.updateSettings { it.copy(analysisWidth = 600) } }
                    RadioRow(stringResource(R.string.settings_analysis_normal), settings.analysisWidth == 800) { vm.updateSettings { it.copy(analysisWidth = 800) } }
                    RadioRow(stringResource(R.string.settings_analysis_precise), settings.analysisWidth == 1200) { vm.updateSettings { it.copy(analysisWidth = 1200) } }
                }
            }
            // Debug-Protokoll
            item {
                SectionCard(stringResource(R.string.settings_log)) {
                    val status = remember(tick, settings.logMinutes, settings.logPermanent) { logStatus() }
                    Text(
                        stringResource(R.string.settings_log_status, stringResource(status.first, status.second)),
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { DebugLog.activateNow(); tick++ }, enabled = !DebugLog.manual) {
                            Text(stringResource(R.string.settings_log_now))
                        }
                        OutlinedButton(onClick = onLogs) { Text(stringResource(R.string.menu_logs)) }
                    }
                    Spacer(Modifier.height(8.dp))
                    SwitchRow(stringResource(R.string.settings_log_permanent), settings.logPermanent) { v ->
                        vm.updateSettings { it.copy(logPermanent = v) }
                        DebugLog.i("Einstellungen", "Dauerhaft protokollieren: $v")
                    }
                    var minutesText by remember { mutableStateOf(settings.logMinutes.toString()) }
                    // V3: leeres Feld nicht still übergehen – Hinweis zeigen, gespeicherter Wert bleibt
                    val minutesInvalid = minutesText.isEmpty()
                    OutlinedTextField(
                        value = minutesText,
                        onValueChange = { v ->
                            minutesText = v.filter { it.isDigit() }.take(6)
                            minutesText.toIntOrNull()?.let { m ->
                                if (m != settings.logMinutes) {
                                    vm.updateSettings { it.copy(logMinutes = m) }
                                    DebugLog.i("Einstellungen", "Protokoll-Minuten nach Start: $m")
                                }
                            }
                        },
                        enabled = !settings.logPermanent,
                        isError = minutesInvalid,
                        supportingText = if (minutesInvalid) {
                            { Text(stringResource(R.string.settings_log_minutes_invalid, settings.logMinutes)) }
                        } else null,
                        label = { Text(stringResource(R.string.settings_log_minutes)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().onFocusChanged { st ->
                            if (!st.isFocused && minutesText.isEmpty()) minutesText = settings.logMinutes.toString()
                        },
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.settings_log_info), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            // Über
            item {
                SectionCard(stringResource(R.string.settings_about)) {
                    Text(stringResource(R.string.app_name), fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.about_text, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

private fun logStatus(): Pair<Int, String> {
    val until = DebugLog.activeUntil()?.let { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(it)) } ?: ""
    return when (DebugLog.reason()) {
        DebugLog.Reason.INSTALL -> R.string.log_state_install to until
        DebugLog.Reason.WINDOW -> R.string.log_state_window to until
        DebugLog.Reason.PERMANENT -> R.string.log_state_permanent to ""
        DebugLog.Reason.MANUAL -> R.string.log_state_manual to ""
        DebugLog.Reason.OFF -> R.string.log_state_off to ""
    }
}
