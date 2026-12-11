package app.pdfcutter.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.pdfcutter.MainActivity
import app.pdfcutter.R

/**
 * Sprachwahl beim allerersten Start (nur in Ausgaben mit ASK_LANGUAGE_ON_FIRST_START, z. B. GitHub).
 * Die Liste ist hier bewusst offen; in den Einstellungen bleibt sie eingeklappt.
 * Ein Tipp auf eine Sprache stellt sie sofort ein (die Seite erscheint dann in dieser Sprache),
 * „Weiter“ schließt die Auswahl dauerhaft ab.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguagePickerScreen(actions: MainActivity.Actions, onDone: () -> Unit) {
    val current = actions.currentLanguage()
    val selected = languageCodeFor(current)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.lang_pick_title), fontWeight = FontWeight.SemiBold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp, shadowElevation = 6.dp) {
                Column(Modifier.navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.lang_pick_continue))
                    }
                }
            }
        },
    ) { pad ->
        LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = pad.calculateTopPadding() + 12.dp, bottom = pad.calculateBottomPadding() + 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SectionCard(stringResource(R.string.settings_language)) {
                    Text(
                        stringResource(R.string.lang_pick_text),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    for ((code, name) in LANGUAGES) {
                        RadioRow(name, code == selected) { if (code != selected) actions.setLanguage(code) }
                    }
                }
            }
        }
    }
}

/** Ordnet einen Sprach-Tag (z. B. „zh-CN“, „en-US“, „de“) einem Eintrag aus [LANGUAGES] zu. */
fun languageCodeFor(tag: String): String? =
    LANGUAGES.firstOrNull { it.first.equals(tag, true) }?.first
        ?: LANGUAGES.firstOrNull { tag.substringBefore('-').equals(it.first.substringBefore('-'), true) }?.first
