package app.pdfcutter.core

/**
 * Plattformunabhängige Datentypen für Analyse und Teilung.
 * Diese Datei wird auch vom Desktop-Testprogramm (desktop-test) verwendet.
 */

/** Welche Seiten geteilt werden. */
enum class SplitMode {
    /** Querformat-Seiten (Breite ≥ Höhe) gelten als Doppelseiten, Hochformat-Seiten bleiben einzeln. */
    AUTO,

    /** Jede Seite wird geteilt. */
    ALL
}

/** Wo eine Doppelseite geteilt wird. */
enum class GutterMode {
    /** Bundsteg (Falz) anhand von Schatten, Falzlinie und Leerraum erkennen. */
    DETECT,

    /** Genau in der Mitte teilen. */
    CENTER
}

data class SplitOptions(
    val mode: SplitMode = SplitMode.AUTO,
    val gutter: GutterMode = GutterMode.DETECT,
    /** Rechts-nach-links-Bücher (Arabisch, Hebräisch, Manga …): rechte Hälfte zuerst. */
    val rightToLeft: Boolean = false,
    /** Seitenbereiche (1-basiert), die nie geteilt werden, z. B. "1-2, 58". */
    val neverSplit: String = "",
    /** Seitenbereiche (1-basiert), die immer geteilt werden. */
    val alwaysSplit: String = "",
    /** Dunkle, gleichmäßige Scannerränder an den Außenkanten abschneiden. */
    val trimBorders: Boolean = false,
    /** Leere Seiten/Hälften weglassen. */
    val removeBlank: Boolean = false,
    /** Überlappung am Bundsteg in Prozent der Gesamtbreite (0–5). */
    val overlapPercent: Float = 0f,
    /** Seitenverhältnis (Breite/Höhe), ab dem eine Seite im Modus AUTO als Doppelseite gilt. */
    val landscapeThreshold: Float = 1.0f,
)

/** Manuelle Korrektur einer Seite aus der Vorschau. */
data class PageOverride(val split: Boolean? = null, val gutter: Float? = null)

/** Rechteck in normierten Anzeigekoordinaten: u = 0 links … 1 rechts, v = 0 oben … 1 unten. */
data class NormRect(val u0: Float, val v0: Float, val u1: Float, val v1: Float) {
    val width get() = u1 - u0
    val height get() = v1 - v0

    companion object {
        val FULL = NormRect(0f, 0f, 1f, 1f)
    }
}

enum class GutterMethod { LINE, LINE_NEAR, GAP, LINE_FAR, PRIOR, CENTER, MANUAL, NONE }

/** Ergebnis für eine Quellseite. */
data class PagePlan(
    val index: Int,
    val split: Boolean,
    /** Teilungsposition als Anteil der Anzeigebreite (nur bei split). */
    val gutter: Float?,
    val method: GutterMethod,
    val score: Float,
    /** Ausgabeseiten in Leserichtung (leer = Seite entfällt). */
    val parts: List<NormRect>,
    /** Anzahl der als leer entfernten Teile. */
    val removedParts: Int,
    /** Alle Teile vor dem Entfernen leerer Teile (für die Vorschau), in Anzeigereihenfolge links → rechts. */
    val allParts: List<NormRect> = parts,
    /** Für jedes Element in allParts: als leer erkannt? */
    val blankFlags: List<Boolean> = List(allParts.size) { false },
)

data class DocPlan(val pages: List<PagePlan>, val prior: Float) {
    val outputPageCount: Int get() = pages.sumOf { it.parts.size }
    val splitCount: Int get() = pages.count { it.split }
    val removedCount: Int get() = pages.sumOf { it.removedParts }
}

/**
 * Messwerte einer Seite. Sie hängen nicht von den Teilungsoptionen ab und können daher
 * zwischengespeichert werden (Vorschau → Verarbeitung).
 */
class PageMeasure(
    val index: Int,
    /** Angezeigte Seitengröße (Punkte, Drehung berücksichtigt). */
    val displayW: Float,
    val displayH: Float,
    /** Breite der Analyse-Rasterung in Pixeln. */
    val w: Int,
    /** 80. Perzentil der Helligkeit je Spalte (Papierhelligkeit). */
    val bg: FloatArray?,
    /** Anteil der Zeilen, in denen die Spalte ein lokales Helligkeitsminimum (senkrechte Linie) ist. */
    val line: FloatArray?,
    /** Anteil dunkler Pixel (Tinte) je Spalte. */
    val ink: FloatArray?,
    val paper: Float,
    /** Verkleinertes Graustufenbild für Randerkennung und Leerseiten. */
    val smallW: Int,
    val smallH: Int,
    val small: ByteArray?,
) {
    val aspect: Float get() = if (displayH > 0f) displayW / displayH else 1f
    val hasImage: Boolean get() = bg != null && line != null && ink != null
}
