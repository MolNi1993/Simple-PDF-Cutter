package app.pdfcutter.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import java.text.NumberFormat
import java.util.Locale

private val Indigo = Color(0xFF283C9C)
private val IndigoLight = Color(0xFFB9C3FF)
private val Sky = Color(0xFF0E8FC9)
private val Amber = Color(0xFFF59E0B)

private val LightColors = lightColorScheme(
    primary = Indigo,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE1FF),
    onPrimaryContainer = Color(0xFF001257),
    secondary = Sky,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCDE8F8),
    onSecondaryContainer = Color(0xFF00344D),
    tertiary = Color(0xFF9A5B00),
    tertiaryContainer = Color(0xFFFFDDB4),
    onTertiaryContainer = Color(0xFF2E1800),
    background = Color(0xFFF7F8FC),
    surface = Color(0xFFF7F8FC),
    surfaceVariant = Color(0xFFE2E4F0),
    surfaceContainer = Color(0xFFEEF0F8),
    surfaceContainerHigh = Color(0xFFE8EAF4),
    surfaceContainerLow = Color(0xFFFFFFFF),
)

private val DarkColors = darkColorScheme(
    primary = IndigoLight,
    onPrimary = Color(0xFF00218B),
    primaryContainer = Color(0xFF1F3290),
    onPrimaryContainer = Color(0xFFDDE1FF),
    secondary = Color(0xFF8DCFF2),
    secondaryContainer = Color(0xFF004C6E),
    tertiary = Amber,
    tertiaryContainer = Color(0xFF5C3800),
    onTertiaryContainer = Color(0xFFFFDDB4),
    background = Color(0xFF121318),
    surface = Color(0xFF121318),
    surfaceContainer = Color(0xFF1E1F25),
    surfaceContainerHigh = Color(0xFF292A30),
    surfaceContainerLow = Color(0xFF1A1B21),
)

val CutLine = Color(0xFFE53935)
val PartFrame = Color(0xFF2E7D32)

@Composable
fun PdfCutterTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors, content = content)
}

fun formatDuration(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec) else String.format(Locale.ROOT, "%02d:%02d", m, sec)
}

fun formatSize(bytes: Long): String {
    if (bytes < 0) return "?"
    val nf = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1; minimumFractionDigits = 0 }
    return when {
        bytes >= 1L shl 30 -> nf.format(bytes / (1024.0 * 1024 * 1024)) + " GB"
        bytes >= 1L shl 20 -> nf.format(bytes / (1024.0 * 1024)) + " MB"
        bytes >= 1L shl 10 -> nf.format(bytes / 1024.0) + " KB"
        else -> "$bytes B"
    }
}
