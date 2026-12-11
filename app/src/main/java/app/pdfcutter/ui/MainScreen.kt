package app.pdfcutter.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import app.pdfcutter.MainActivity
import app.pdfcutter.R
import app.pdfcutter.core.GutterMode
import app.pdfcutter.core.PageRanges
import app.pdfcutter.core.SplitMode
import app.pdfcutter.data.AppSettings
import app.pdfcutter.data.InputItem
import app.pdfcutter.data.Storage
import app.pdfcutter.work.ItemResult
import app.pdfcutter.work.ItemStatus
import app.pdfcutter.work.Phase
import app.pdfcutter.work.JobJournal
import app.pdfcutter.work.Progress
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    vm: MainViewModel,
    actions: MainActivity.Actions,
    onSettings: () -> Unit,
    onLogs: () -> Unit,
    onHelp: () -> Unit,
) {
    val items by vm.items.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val progress by vm.progress.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val overrides by vm.overrides.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val exiting by vm.exiting.collectAsStateWithLifecycle()
    val access by vm.accessRequest.collectAsStateWithLifecycle()
    val interrupted by vm.interrupted.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    var menu by remember { mutableStateOf(false) }
    var showMarkdown by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(false) }
    val running = progress.running

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name), fontWeight = FontWeight.SemiBold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
                actions = {
                    IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, stringResource(R.string.menu_settings)) }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.menu_more)) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.menu_settings)) }, onClick = { menu = false; onSettings() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.menu_logs)) }, onClick = { menu = false; onLogs() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.menu_help)) }, onClick = { menu = false; onHelp() })
                        }
                    }
                },
            )
        },
        bottomBar = {
            BottomActions(
                running = running,
                onStart = { actions.requestNotifications(); vm.start() },
                onStop = { vm.stop() },
                onReset = { confirmReset = true },
                onExit = { if (running) confirmExit = true else actions.exitApp() },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 12.dp, end = 12.dp,
                top = pad.calculateTopPadding() + 12.dp, bottom = pad.calculateBottomPadding() + 12.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            interrupted?.let { info ->
                if (!running) item {
                    ResumeCard(
                        info = info,
                        onResume = { actions.requestNotifications(); vm.resumeInterrupted() },
                        onDiscard = vm::discardInterrupted,
                    )
                }
            }
            item {
                InputCard(
                    items = items, results = results, overrides = overrides.keys, busy = busy, running = running,
                    onSingle = actions::pickSingle, onMulti = actions::pickMulti, onFolder = actions::pickFolder,
                    onMarkdown = { showMarkdown = true },
                    onRemove = vm::remove, onPreview = vm::openPreview,
                    onOpen = { actions.open(it) }, onShare = { actions.share(it) },
                )
            }
            if (progress.phase != Phase.IDLE) item { ProgressCard(progress) }
            item {
                OutputCard(
                    settings = settings,
                    onChoose = actions::pickOutput,
                    onUseInput = vm::clearOutputFolder,
                    onSuffix = { s -> vm.updateSettings { it.copy(outputSuffix = s) } },
                    onAllFiles = actions::openAllFilesSettings,
                )
            }
            item { OptionsCard(settings = settings, enabled = !running, update = vm::updateSettings) }
        }
    }

    if (showMarkdown) MarkdownDialog(vm, actions, onDismiss = { showMarkdown = false })

    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false },
        title = { Text(stringResource(R.string.reset_confirm_title)) },
        text = { Text(stringResource(R.string.reset_confirm_text)) },
        confirmButton = { TextButton(onClick = { confirmReset = false; vm.reset() }) { Text(stringResource(R.string.btn_reset)) } },
        dismissButton = { TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.cancel)) } },
    )

    if (confirmExit) AlertDialog(
        onDismissRequest = { confirmExit = false },
        title = { Text(stringResource(R.string.exit_running_title)) },
        text = { Text(stringResource(R.string.exit_running_text)) },
        confirmButton = { TextButton(onClick = { confirmExit = false; actions.exitApp() }) { Text(stringResource(R.string.exit_stop_and_quit)) } },
        dismissButton = { TextButton(onClick = { confirmExit = false }) { Text(stringResource(R.string.cancel)) } },
    )

    if (exiting) AlertDialog(
        onDismissRequest = {},
        confirmButton = {},
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(28.dp))
                Spacer(Modifier.width(16.dp))
                Text(stringResource(R.string.exit_closing))
            }
        },
    )

    access?.let { list ->
        AccessDialog(
            list = list,
            onAllFiles = { actions.openAllFilesSettings() },
            onGrant = { uri -> actions.grantFolder(uri) },
            onChooseOutput = { actions.pickOutput() },
            onSkip = { vm.start(skipUnresolved = true) },
            onDismiss = { vm.dismissAccess() },
        )
    }
}

// ---------------------------------------------------------------------------- Eingabe

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InputCard(
    items: List<InputItem>,
    results: Map<String, ItemResult>,
    overrides: Set<String>,
    busy: Boolean,
    running: Boolean,
    onSingle: () -> Unit,
    onMulti: () -> Unit,
    onFolder: () -> Unit,
    onMarkdown: () -> Unit,
    onRemove: (InputItem) -> Unit,
    onPreview: (InputItem) -> Unit,
    onOpen: (String) -> Unit,
    onShare: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    SectionCard(title = stringResource(R.string.input_title), icon = R.drawable.ic_files) {
        if (items.isNotEmpty()) {
            val total = items.sumOf { if (it.size > 0) it.size else 0L }
            Text(
                stringResource(R.string.input_summary, items.size, formatSize(total)),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PickButton(R.drawable.ic_file_pdf, stringResource(R.string.input_single), !running, onSingle)
            PickButton(R.drawable.ic_files, stringResource(R.string.input_multi), !running, onMulti)
            PickButton(R.drawable.ic_folder, stringResource(R.string.input_folder), !running, onFolder)
            PickButton(R.drawable.ic_markdown, stringResource(R.string.input_markdown), !running, onMarkdown)
        }
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.input_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
        Spacer(Modifier.height(8.dp))
        if (items.isEmpty()) {
            Text(stringResource(R.string.input_empty), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 8.dp))
        } else {
            val shown = if (expanded || items.size <= 6) items else items.take(5)
            shown.forEachIndexed { i, item ->
                if (i > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp))
                ItemRow(item, results[item.id], item.id in overrides, running, onRemove, onPreview, onOpen, onShare)
            }
            if (items.size > 6) {
                TextButton(onClick = { expanded = !expanded }) {
                    Icon(if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null)
                    Spacer(Modifier.width(4.dp))
                    Text(if (expanded) stringResource(R.string.input_show_less) else stringResource(R.string.input_show_all, items.size))
                }
            }
        }
    }
}

@Composable
private fun PickButton(icon: Int, label: String, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, enabled = enabled, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
        Icon(painterResource(icon), null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemRow(
    item: InputItem,
    result: ItemResult?,
    corrected: Boolean,
    running: Boolean,
    onRemove: (InputItem) -> Unit,
    onPreview: (InputItem) -> Unit,
    onOpen: (String) -> Unit,
    onShare: (String) -> Unit,
) {
    Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Icon(painterResource(R.drawable.ic_file_pdf), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 2.dp).size(22.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(item.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val sub = listOfNotNull(item.folderLabel, formatSize(item.size).takeIf { item.size >= 0 },
                if (item.temporary) stringResource(R.string.input_temporary) else null,
                if (corrected) stringResource(R.string.preview_manual) else null).joinToString(" · ")
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (result != null) {
                FlowRow(verticalArrangement = Arrangement.Center, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusChip(result.status)
                    if (result.status == ItemStatus.DONE && result.outputUri != null) {
                        TextButton(onClick = { onOpen(result.outputUri) }) { Text(stringResource(R.string.result_open)) }
                        IconButton(onClick = { onShare(result.outputUri) }) { Icon(Icons.Filled.Share, stringResource(R.string.result_share)) }
                    }
                }
                if (result.status == ItemStatus.DONE) {
                    Text(
                        stringResource(R.string.result_line, result.inPages, result.outPages, result.outputName ?: ""),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    result.outputLocation?.let { Text("→ $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                }
                if (result.status == ItemStatus.FAILED && result.message != null) {
                    Text(result.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }
        IconButton(onClick = { onPreview(item) }, enabled = !running) {
            Icon(painterResource(R.drawable.ic_preview), stringResource(R.string.input_preview))
        }
        IconButton(onClick = { onRemove(item) }, enabled = !running) {
            Icon(Icons.Filled.Close, stringResource(R.string.input_remove))
        }
    }
}

@Composable
private fun StatusChip(status: ItemStatus) {
    val (label, color) = when (status) {
        ItemStatus.PENDING -> R.string.status_pending to MaterialTheme.colorScheme.onSurfaceVariant
        ItemStatus.ANALYZING -> R.string.status_analyzing to MaterialTheme.colorScheme.secondary
        ItemStatus.WRITING -> R.string.status_writing to MaterialTheme.colorScheme.secondary
        ItemStatus.DONE -> R.string.status_done to MaterialTheme.colorScheme.primary
        ItemStatus.FAILED -> R.string.status_failed to MaterialTheme.colorScheme.error
        ItemStatus.CANCELLED -> R.string.status_cancelled to MaterialTheme.colorScheme.tertiary
    }
    AssistChip(
        onClick = {}, label = { Text(stringResource(label)) },
        colors = AssistChipDefaults.assistChipColors(labelColor = color),
        modifier = Modifier.height(30.dp),
    )
}

// ---------------------------------------------------------------------------- Fortschritt

@Composable
private fun ProgressCard(p: Progress) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(p.running) {
        while (p.running) { now = System.currentTimeMillis(); delay(500) }
    }
    val elapsed = if (p.running && p.startedAt > 0) now - p.startedAt else p.elapsedMs
    val pct = (p.fraction * 100).toInt()
    SectionCard(title = stringResource(R.string.progress_title), icon = R.drawable.ic_scissors) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$pct %", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
            Column {
                Text(stringResource(R.string.progress_elapsed, formatDuration(elapsed)), style = MaterialTheme.typography.bodyMedium)
                val rem = when {
                    !p.running && p.phase == Phase.DONE -> stringResource(R.string.progress_remaining, formatDuration(0))
                    p.remainingMs != null -> stringResource(
                        R.string.progress_remaining,
                        formatDuration(if (p.running && p.emittedAt > 0) (p.remainingMs - (now - p.emittedAt)).coerceAtLeast(0) else p.remainingMs),
                    )
                    p.running -> stringResource(R.string.progress_remaining_unknown)
                    else -> null
                }
                rem?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
        }
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(progress = { p.fraction }, modifier = Modifier.fillMaxWidth().height(10.dp))
        Spacer(Modifier.height(8.dp))
        if (p.running) {
            if (p.fileName != null) Text(stringResource(R.string.progress_file, p.fileIndex, p.fileCount, p.fileName), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val phase = when (p.phase) {
                Phase.PREPARE -> stringResource(R.string.progress_phase_prepare)
                Phase.ANALYZE -> stringResource(R.string.progress_phase_analyze, p.page, p.pageCount)
                Phase.WRITE -> stringResource(R.string.progress_phase_write, formatSize(p.bytes))
                else -> null
            }
            phase?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            val text = if (p.phase == Phase.CANCELLED) stringResource(R.string.progress_cancelled)
            else stringResource(R.string.progress_done, p.okCount, p.failCount, formatDuration(p.elapsedMs))
            Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        }
    }
}

// ---------------------------------------------------------------------------- Ausgabe

@Composable
private fun OutputCard(
    settings: AppSettings,
    onChoose: () -> Unit,
    onUseInput: () -> Unit,
    onSuffix: (String) -> Unit,
    onAllFiles: () -> Unit,
) {
    SectionCard(title = stringResource(R.string.output_title), icon = R.drawable.ic_folder_out) {
        Text(stringResource(R.string.output_folder), style = MaterialTheme.typography.labelLarge)
        Text(
            settings.outputLabel ?: stringResource(R.string.output_same_as_input),
            style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onChoose) { Text(stringResource(R.string.output_choose)) }
            if (settings.outputTreeUri != null) TextButton(onClick = onUseInput) { Text(stringResource(R.string.output_use_input)) }
        }
        if (settings.outputTreeUri == null && !Storage.hasAllFilesAccess()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Info, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.output_access_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            }
            TextButton(onClick = onAllFiles) { Text(stringResource(R.string.access_all_files)) }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = settings.outputSuffix,
            onValueChange = { v -> onSuffix(v.filterNot { it in "/\\:*?\"<>|\n" }.take(40)) },
            label = { Text(stringResource(R.string.output_suffix)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            supportingText = { Text(stringResource(R.string.output_example, "Buch" + settings.outputSuffix + ".pdf")) },
        )
    }
}

// ---------------------------------------------------------------------------- Optionen

@Composable
private fun OptionsCard(settings: AppSettings, enabled: Boolean, update: ((AppSettings) -> AppSettings) -> Unit) {
    SectionCard(title = stringResource(R.string.opt_title), icon = R.drawable.ic_scissors) {
        Text(stringResource(R.string.opt_mode), style = MaterialTheme.typography.labelLarge)
        RadioRow(stringResource(R.string.opt_mode_auto), settings.splitMode == SplitMode.AUTO, enabled) { update { it.copy(splitMode = SplitMode.AUTO) } }
        RadioRow(stringResource(R.string.opt_mode_all), settings.splitMode == SplitMode.ALL, enabled) { update { it.copy(splitMode = SplitMode.ALL) } }
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.opt_gutter), style = MaterialTheme.typography.labelLarge)
        RadioRow(stringResource(R.string.opt_gutter_detect), settings.gutterMode == GutterMode.DETECT, enabled) { update { it.copy(gutterMode = GutterMode.DETECT) } }
        RadioRow(stringResource(R.string.opt_gutter_center), settings.gutterMode == GutterMode.CENTER, enabled) { update { it.copy(gutterMode = GutterMode.CENTER) } }

        TextButton(onClick = { update { it.copy(optionsExpanded = !it.optionsExpanded) } }) {
            Icon(if (settings.optionsExpanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null)
            Spacer(Modifier.width(4.dp))
            Text(stringResource(if (settings.optionsExpanded) R.string.opt_less else R.string.opt_more))
        }
        AnimatedVisibility(settings.optionsExpanded) {
            Column {
                SwitchRow(stringResource(R.string.opt_rtl), settings.rightToLeft, enabled) { v -> update { it.copy(rightToLeft = v) } }
                RangeField(stringResource(R.string.opt_never), settings.neverSplit, enabled) { v -> update { it.copy(neverSplit = v) } }
                RangeField(stringResource(R.string.opt_always), settings.alwaysSplit, enabled) { v -> update { it.copy(alwaysSplit = v) } }
                SwitchRow(stringResource(R.string.opt_trim), settings.trimBorders, enabled) { v -> update { it.copy(trimBorders = v) } }
                SwitchRow(stringResource(R.string.opt_blank), settings.removeBlank, enabled) { v -> update { it.copy(removeBlank = v) } }
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.opt_overlap, String.format(Locale.getDefault(), "%.1f %%", settings.overlapPercent)),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = settings.overlapPercent, onValueChange = { v -> update { it.copy(overlapPercent = (v * 2).toInt() / 2f) } },
                    valueRange = 0f..5f, steps = 9, enabled = enabled,
                )
                Text(stringResource(R.string.opt_overlap_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Info, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.opt_lossless_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun RangeField(label: String, value: String, enabled: Boolean, onChange: (String) -> Unit) {
    val bad = PageRanges.invalidTokens(value)
    OutlinedTextField(
        value = value, onValueChange = onChange, enabled = enabled,
        label = { Text(label) }, singleLine = true,
        isError = bad.isNotEmpty(),
        supportingText = { if (bad.isNotEmpty()) Text(stringResource(R.string.opt_ranges_invalid, bad.joinToString(", "))) },
        keyboardOptions = KeyboardOptions.Default,
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    )
}

@Composable
fun RadioRow(label: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick).padding(vertical = 2.dp),
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange).padding(vertical = 6.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
fun SectionCard(title: String, icon: Int? = null, iconVector: ImageVector? = null, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) Icon(painterResource(icon), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                if (iconVector != null) Icon(iconVector, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                if (icon != null || iconVector != null) Spacer(Modifier.width(10.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

// ---------------------------------------------------------------------------- Unterbrochener Auftrag (V3)

@Composable
private fun ResumeCard(info: JobJournal.Interrupted, onResume: () -> Unit, onDiscard: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                stringResource(R.string.resume_title),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.resume_text, info.done, info.total),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onResume) { Text(stringResource(R.string.resume_continue)) }
                OutlinedButton(onClick = onDiscard) { Text(stringResource(R.string.resume_discard)) }
            }
        }
    }
}

// ---------------------------------------------------------------------------- Aktionsleiste

@Composable
private fun BottomActions(running: Boolean, onStart: () -> Unit, onStop: () -> Unit, onReset: () -> Unit, onExit: () -> Unit) {
    Surface(tonalElevation = 3.dp, shadowElevation = 6.dp) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
            if (running) {
                Button(
                    onClick = onStop, modifier = Modifier.fillMaxWidth().height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Icon(Icons.Filled.Close, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.btn_stop))
                }
            } else {
                Button(onClick = onStart, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Icon(Icons.Filled.PlayArrow, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.btn_start), style = MaterialTheme.typography.titleMedium)
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onReset, enabled = !running, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Refresh, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.btn_reset), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onExit, modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Icon(painterResource(R.drawable.ic_exit), null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.btn_exit), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------- Dialoge

@Composable
private fun AccessDialog(
    list: List<Storage.Resolution.NeedsAccess>,
    onAllFiles: () -> Unit,
    onGrant: (android.net.Uri?) -> Unit,
    onChooseOutput: () -> Unit,
    onSkip: () -> Unit,
    onDismiss: () -> Unit,
) {
    val folders = list.map { it.folderLabel ?: it.item.name }.distinct()
    val grantable = list.firstOrNull { it.initialUri != null && !it.isDownloadRoot }
    val downloadRoot = list.any { it.isDownloadRoot }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Warning, null) },
        title = { Text(stringResource(R.string.access_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.access_text, list.size, folders.take(4).joinToString(", ") + if (folders.size > 4) " …" else ""))
                if (downloadRoot) {
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.access_download_note), style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(12.dp))
                Button(onClick = onAllFiles, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.access_all_files)) }
                if (grantable != null) OutlinedButton(onClick = { onGrant(grantable.initialUri) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.access_grant_folder, grantable.folderLabel ?: ""))
                }
                OutlinedButton(onClick = onChooseOutput, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.access_choose_output)) }
                TextButton(onClick = onSkip, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.access_skip)) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun MarkdownDialog(vm: MainViewModel, actions: MainActivity.Actions, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val loaded by actions.markdownText
    val base by actions.markdownBase
    var result by remember { mutableStateOf<Storage.MarkdownResult?>(null) }
    var working by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(loaded) { loaded?.let { text = it; actions.markdownText.value = null } }

    val r = result
    if (r != null) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.md_title)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(R.string.md_result, r.found.size, r.missing.size))
                    if (r.missing.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.md_not_found), fontWeight = FontWeight.SemiBold)
                        r.missing.take(50).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.md_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.md_hint), style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = text, onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth().height(180.dp),
                    placeholder = { Text("- Buch.pdf\n- [Titel](Scans/Band%202.pdf)") },
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = actions::pickMarkdownFile, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.md_load_file)) }
                OutlinedButton(onClick = actions::pickMarkdownBase, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        base?.let { stringResource(R.string.md_base, Storage.treeLabel(it)) } ?: stringResource(R.string.md_base_none),
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (working) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        },
        confirmButton = {
            TextButton(enabled = !working && text.isNotBlank(), onClick = {
                working = true
                scope.launch {
                    val res = vm.resolveMarkdown(text, base)
                    working = false
                    if (res.found.isEmpty() && res.missing.isEmpty()) {
                        result = res
                    } else {
                        if (res.found.isNotEmpty()) vm.addResolved(res.found)
                        if (res.missing.isEmpty()) onDismiss() else result = res
                    }
                }
            }) { Text(stringResource(R.string.md_add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
