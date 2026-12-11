package app.pdfcutter.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import app.pdfcutter.core.GutterMode
import app.pdfcutter.core.SplitMode
import app.pdfcutter.core.SplitOptions

/** Dauerhafte Einstellungen der App. */
data class AppSettings(
    val outputTreeUri: String? = null,
    val outputLabel: String? = null,
    val outputSuffix: String = "_einseitig",
    val splitMode: SplitMode = SplitMode.AUTO,
    val gutterMode: GutterMode = GutterMode.DETECT,
    val rightToLeft: Boolean = false,
    val neverSplit: String = "",
    val alwaysSplit: String = "",
    val trimBorders: Boolean = false,
    val removeBlank: Boolean = false,
    val overlapPercent: Float = 0f,
    val includeSubfolders: Boolean = false,
    val analysisWidth: Int = 800,
    val logMinutes: Int = 1,
    val logPermanent: Boolean = false,
    val optionsExpanded: Boolean = false,
) {
    fun splitOptions() = SplitOptions(
        mode = splitMode,
        gutter = gutterMode,
        rightToLeft = rightToLeft,
        neverSplit = neverSplit,
        alwaysSplit = alwaysSplit,
        trimBorders = trimBorders,
        removeBlank = removeBlank,
        overlapPercent = overlapPercent,
    )
}

object SettingsStore {
    private lateinit var prefs: SharedPreferences
    private val _state = MutableStateFlow(AppSettings())
    val state: StateFlow<AppSettings> get() = _state
    val current: AppSettings get() = _state.value

    fun init(context: Context) {
        prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        _state.value = load()
    }

    @Synchronized
    fun update(block: (AppSettings) -> AppSettings) {
        val n = block(_state.value)
        _state.value = n
        save(n)
    }

    /** Einmalige Markierungen (z. B. "Sprache initialisiert"). */
    fun flag(name: String): Boolean = prefs.getBoolean("flag_$name", false)
    fun setFlag(name: String, v: Boolean = true) = prefs.edit().putBoolean("flag_$name", v).apply()
    fun getLong(name: String, def: Long) = prefs.getLong(name, def)
    fun putLong(name: String, v: Long) = prefs.edit().putLong(name, v).apply()

    private fun load(): AppSettings {
        val d = AppSettings()
        return AppSettings(
            outputTreeUri = prefs.getString("outputTreeUri", null),
            outputLabel = prefs.getString("outputLabel", null),
            outputSuffix = prefs.getString("outputSuffix", d.outputSuffix) ?: d.outputSuffix,
            splitMode = enumOr(prefs.getString("splitMode", null), d.splitMode),
            gutterMode = enumOr(prefs.getString("gutterMode", null), d.gutterMode),
            rightToLeft = prefs.getBoolean("rightToLeft", d.rightToLeft),
            neverSplit = prefs.getString("neverSplit", "") ?: "",
            alwaysSplit = prefs.getString("alwaysSplit", "") ?: "",
            trimBorders = prefs.getBoolean("trimBorders", d.trimBorders),
            removeBlank = prefs.getBoolean("removeBlank", d.removeBlank),
            overlapPercent = prefs.getFloat("overlapPercent", d.overlapPercent),
            includeSubfolders = prefs.getBoolean("includeSubfolders", d.includeSubfolders),
            analysisWidth = prefs.getInt("analysisWidth", d.analysisWidth),
            logMinutes = prefs.getInt("logMinutes", d.logMinutes),
            logPermanent = prefs.getBoolean("logPermanent", d.logPermanent),
            optionsExpanded = prefs.getBoolean("optionsExpanded", d.optionsExpanded),
        )
    }

    private fun save(s: AppSettings) {
        prefs.edit()
            .putString("outputTreeUri", s.outputTreeUri)
            .putString("outputLabel", s.outputLabel)
            .putString("outputSuffix", s.outputSuffix)
            .putString("splitMode", s.splitMode.name)
            .putString("gutterMode", s.gutterMode.name)
            .putBoolean("rightToLeft", s.rightToLeft)
            .putString("neverSplit", s.neverSplit)
            .putString("alwaysSplit", s.alwaysSplit)
            .putBoolean("trimBorders", s.trimBorders)
            .putBoolean("removeBlank", s.removeBlank)
            .putFloat("overlapPercent", s.overlapPercent)
            .putBoolean("includeSubfolders", s.includeSubfolders)
            .putInt("analysisWidth", s.analysisWidth)
            .putInt("logMinutes", s.logMinutes)
            .putBoolean("logPermanent", s.logPermanent)
            .putBoolean("optionsExpanded", s.optionsExpanded)
            .apply()
    }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, def: T): T =
        try { if (name == null) def else enumValueOf<T>(name) } catch (_: Exception) { def }
}
