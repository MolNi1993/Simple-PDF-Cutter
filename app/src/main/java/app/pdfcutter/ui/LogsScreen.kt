package app.pdfcutter.ui

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.pdfcutter.MainActivity
import app.pdfcutter.R
import app.pdfcutter.log.DebugLog
import java.io.File
import java.io.RandomAccessFile
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogsScreen(actions: MainActivity.Actions, onBack: () -> Unit, onOpen: (File) -> Unit) {
    var refresh by remember { mutableIntStateOf(0) }
    var confirmDelete by remember { mutableStateOf(false) }
    val files = remember(refresh) { DebugLog.flush(); DebugLog.files() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.logs_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    IconButton(onClick = { refresh++ }) { Icon(Icons.Filled.Refresh, null) }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, stringResource(R.string.logs_delete_all)) }
                },
            )
        },
    ) { pad ->
        if (files.isEmpty()) {
            Text(stringResource(R.string.logs_empty), modifier = Modifier.padding(pad).padding(16.dp))
        } else LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = pad.calculateTopPadding() + 8.dp, bottom = pad.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(files, key = { it.name }) { f ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth().clickable { onOpen(f) },
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.MEDIUM).format(Date(f.lastModified())),
                                fontWeight = FontWeight.Medium,
                            )
                            val cur = if (f == DebugLog.sessionFile) " · " + stringResource(R.string.logs_current) else ""
                            Text("${f.name} · ${formatSize(f.length())}$cur", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { actions.exportLog(f) }) { Icon(painterResource(R.drawable.ic_save), stringResource(R.string.logs_export)) }
                        IconButton(onClick = { actions.share(Uri.fromFile(f).toString(), "text/plain") }) { Icon(Icons.Filled.Share, stringResource(R.string.logs_share)) }
                    }
                }
            }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        text = { Text(stringResource(R.string.logs_delete_confirm)) },
        confirmButton = { TextButton(onClick = { confirmDelete = false; DebugLog.deleteAllExceptCurrent(); refresh++ }) { Text(stringResource(R.string.delete)) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogViewScreen(file: File, actions: MainActivity.Actions, onBack: () -> Unit) {
    var refresh by remember { mutableIntStateOf(0) }
    var text by remember { mutableStateOf<String?>(null) }
    var truncated by remember { mutableStateOf(false) }
    LaunchedEffect(file, refresh) {
        val (t, cut) = withContext(Dispatchers.IO) { DebugLog.flush(); readTail(file, 400_000) }
        text = t; truncated = cut
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(file.name, maxLines = 1) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    IconButton(onClick = { refresh++ }) { Icon(Icons.Filled.Refresh, null) }
                    IconButton(onClick = { actions.exportLog(file) }) { Icon(painterResource(R.drawable.ic_save), stringResource(R.string.logs_export)) }
                    IconButton(onClick = { actions.share(Uri.fromFile(file).toString(), "text/plain") }) { Icon(Icons.Filled.Share, stringResource(R.string.logs_share)) }
                },
            )
        },
    ) { pad ->
        val t = text
        if (t == null) {
            CircularProgressIndicator(Modifier.padding(pad).padding(24.dp))
        } else {
            Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()).padding(10.dp)) {
                if (truncated) Text(stringResource(R.string.logs_truncated), color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.bodySmall)
                SelectionContainer {
                    Text(t, fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 14.sp)
                }
                Spacer(Modifier.width(1.dp))
            }
        }
    }
}

private fun readTail(f: File, max: Int): Pair<String, Boolean> {
    if (!f.exists()) return "" to false
    val len = f.length()
    if (len <= max) return f.readText() to false
    RandomAccessFile(f, "r").use { raf ->
        raf.seek(len - max)
        val b = ByteArray(max)
        raf.readFully(b)
        val s = String(b, Charsets.UTF_8)
        return s.substringAfter('\n') to true
    }
}
