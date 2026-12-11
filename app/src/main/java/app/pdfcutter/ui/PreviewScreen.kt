package app.pdfcutter.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import app.pdfcutter.R
import app.pdfcutter.core.DocPlan
import app.pdfcutter.core.GutterMethod
import app.pdfcutter.core.NormRect
import app.pdfcutter.core.PageOverride
import app.pdfcutter.core.PagePlan
import app.pdfcutter.core.SplitPlanner
import app.pdfcutter.data.InputItem
import app.pdfcutter.data.Storage
import app.pdfcutter.log.DebugLog
import app.pdfcutter.work.AnalysisCache
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Color as CColor

/** Rendert Vorschaubilder auf einem eigenen Thread (PdfRenderer ist nicht threadsicher). */
class ThumbRenderer(private val context: Context, private val item: InputItem) {
    private val executor = Executors.newSingleThreadExecutor()
    private val dispatcher = executor.asCoroutineDispatcher()
    private var renderer: PdfRenderer? = null
    private val cache = object : LruCache<String, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    suspend fun render(index: Int, width: Int): Bitmap? = withContext(dispatcher) {
        val key = "$index/$width"
        cache.get(key) ?: try {
            val r = renderer ?: PdfRenderer(Storage.openRead(context, item)).also { renderer = it }
            r.openPage(index).use { page ->
                val h = (width.toFloat() * page.height / page.width).roundToInt().coerceIn(8, width * 4)
                val bmp = Bitmap.createBitmap(width, h, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                cache.put(key, bmp)
                bmp
            }
        } catch (e: Exception) {
            DebugLog.w("Vorschau", "Seite ${index + 1} nicht darstellbar", e)
            null
        }
    }

    fun close() {
        executor.execute { try { renderer?.close() } catch (_: Exception) {}; renderer = null }
        executor.shutdown()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreviewScreen(vm: MainViewModel, onBack: () -> Unit) {
    val st by vm.preview.collectAsStateWithLifecycle()
    val s = st ?: return
    val settings by vm.settings.collectAsStateWithLifecycle()
    val allOverrides by vm.overrides.collectAsStateWithLifecycle()
    val overrides = allOverrides[s.item.id] ?: emptyMap()
    val context = LocalContext.current
    val renderer = remember(s.item.id) { ThumbRenderer(context.applicationContext, s.item) }
    DisposableEffect(renderer) { onDispose { renderer.close() } }

    var plan by remember { mutableStateOf<DocPlan?>(null) }
    val opts = settings.splitOptions()
    LaunchedEffect(s.measures, opts, overrides) {
        val m = s.measures
        plan = if (m == null) null else withContext(Dispatchers.Default) { SplitPlanner.plan(m, opts, overrides) }
    }
    var edit by remember { mutableStateOf<Int?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.preview_title))
                        Text(s.item.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    if (overrides.isNotEmpty()) IconButton(onClick = { AnalysisCache.clearOverrides(s.item.id) }) {
                        Icon(Icons.Filled.Refresh, stringResource(R.string.preview_reset_all))
                    }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (s.analyzing) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.preview_analyzing, s.page, s.pageCount))
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { if (s.pageCount > 0) s.page.toFloat() / s.pageCount else 0f }, modifier = Modifier.fillMaxWidth())
                }
            }
            s.error?.let { Text(stringResource(R.string.preview_failed, it), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) }
            val p = plan
            val measures = s.measures
            if (p != null && measures != null) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(
                        stringResource(R.string.preview_summary, p.pages.size, p.outputPageCount, p.splitCount, p.removedCount),
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                    )
                    Text(stringResource(R.string.preview_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(150.dp),
                    contentPadding = PaddingValues(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(p.pages, key = { it.index }) { pp ->
                        PageTile(pp, measures[pp.index].aspect, renderer, overrides.containsKey(pp.index)) { edit = pp.index }
                    }
                }
            }
        }
    }

    val e = edit
    val p = plan
    if (e != null && p != null && s.measures != null) {
        EditDialog(
            pp = p.pages[e], aspect = s.measures[e].aspect, prior = p.prior, renderer = renderer,
            override = overrides[e],
            onApply = { o -> AnalysisCache.setOverride(s.item.id, e, o); DebugLog.i("Vorschau", "Seite ${e + 1}: Korrektur $o"); edit = null },
            onDismiss = { edit = null },
        )
    }
}

@Composable
private fun PageTile(pp: PagePlan, aspect: Float, renderer: ThumbRenderer, manual: Boolean, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(6.dp)) {
            PageImage(renderer, pp.index, 360, aspect, pp.allParts, pp.blankFlags, if (pp.split) pp.gutter else null, Modifier.fillMaxWidth().heightIn(max = 220.dp))
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.preview_page, pp.index + 1) + " · " +
                    stringResource(if (pp.split) R.string.preview_split else R.string.preview_single),
                style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val method = methodLabel(pp.method)
            val extra = listOfNotNull(method, if (manual) stringResource(R.string.preview_manual) else null).joinToString(" · ")
            if (extra.isNotEmpty()) Text(extra, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun methodLabel(m: GutterMethod): String? = when (m) {
    GutterMethod.LINE, GutterMethod.LINE_NEAR, GutterMethod.LINE_FAR -> stringResource(R.string.method_line)
    GutterMethod.GAP -> stringResource(R.string.method_gap)
    GutterMethod.PRIOR -> stringResource(R.string.method_prior)
    GutterMethod.CENTER -> stringResource(R.string.method_center)
    GutterMethod.MANUAL -> stringResource(R.string.method_manual)
    GutterMethod.NONE -> null
}

@Composable
private fun PageImage(
    renderer: ThumbRenderer, index: Int, widthPx: Int, aspect: Float,
    parts: List<NormRect>, blank: List<Boolean>, gutter: Float?, modifier: Modifier,
) {
    val bmp by produceState<Bitmap?>(null, index, widthPx) { value = renderer.render(index, widthPx) }
    Box(modifier.aspectRatio(aspect.coerceIn(0.2f, 5f), matchHeightConstraintsFirst = false).background(CColor(0xFFEEEEEE)), contentAlignment = Alignment.Center) {
        bmp?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize()) }
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            parts.forEachIndexed { k, r ->
                val tl = Offset(r.u0 * w, r.v0 * h)
                val sz = Size((r.u1 - r.u0) * w, (r.v1 - r.v0) * h)
                if (blank.getOrElse(k) { false }) {
                    drawRect(CutLine.copy(alpha = 0.25f), tl, sz)
                    drawLine(CutLine, tl, Offset(tl.x + sz.width, tl.y + sz.height), strokeWidth = 3f)
                    drawLine(CutLine, Offset(tl.x + sz.width, tl.y), Offset(tl.x, tl.y + sz.height), strokeWidth = 3f)
                } else {
                    drawRect(PartFrame, tl, sz, style = Stroke(width = 3f))
                }
            }
            if (gutter != null) {
                val x = gutter * w
                drawLine(
                    CutLine, Offset(x, 0f), Offset(x, h), strokeWidth = 3f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)),
                )
            }
        }
    }
}

@Composable
private fun EditDialog(
    pp: PagePlan, aspect: Float, prior: Float, renderer: ThumbRenderer, override: PageOverride?,
    onApply: (PageOverride?) -> Unit, onDismiss: () -> Unit,
) {
    var split by remember { mutableStateOf(override?.split ?: pp.split) }
    var pos by remember { mutableFloatStateOf(override?.gutter ?: pp.gutter ?: prior) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.preview_edit_title, pp.index + 1)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val parts = if (split) listOf(NormRect(0f, 0f, pos, 1f), NormRect(pos, 0f, 1f, 1f)) else listOf(NormRect.FULL)
                PageImage(renderer, pp.index, 900, aspect, parts, emptyList(), if (split) pos else null, Modifier.fillMaxWidth().heightIn(max = 360.dp))
                Spacer(Modifier.height(8.dp))
                SwitchRow(stringResource(R.string.preview_split_switch), split) { split = it }
                if (split) {
                    Text(stringResource(R.string.preview_position, String.format(Locale.getDefault(), "%.1f %%", pos * 100)))
                    Slider(value = pos, onValueChange = { pos = it }, valueRange = 0.2f..0.8f)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { pos = (pos - 0.002f).coerceAtLeast(0.2f) }) { Text("−") }
                        TextButton(onClick = { pos = 0.5f }) { Text("50 %") }
                        TextButton(onClick = { pos = (pos + 0.002f).coerceAtMost(0.8f) }) { Text("+") }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val o = PageOverride(
                    split = if (split != pp.split || override?.split != null) split else null,
                    gutter = if (split && (override?.gutter != null || pos != (pp.gutter ?: prior))) pos else null,
                )
                onApply(o)
            }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onApply(null) }) { Text(stringResource(R.string.preview_auto)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}
