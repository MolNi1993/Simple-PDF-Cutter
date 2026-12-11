package app.pdfcutter.core

import kotlin.math.exp
import kotlin.math.max

/**
 * Geglättete Restzeit-Schätzung.
 *
 * Bisher: Restzeit = vergangene Zeit / Anteil × (1 − Anteil). Bei unterschiedlich großen Dateien
 * oder wechselnden Phasen (Analyse schnell, Schreiben langsam) sprang die Anzeige.
 *
 * Jetzt:
 *  1. Die Geschwindigkeit (Anteil pro ms) wird als gleitender Mittelwert über die letzten
 *     Sekunden geführt ([rateTauMs]) und mit dem Gesamtdurchschnitt gemischt.
 *  2. Die angezeigte Restzeit zählt zwischen zwei Messungen gleichmäßig herunter und nähert sich
 *     der neuen Rohschätzung nur allmählich an ([displayTauMs]) – keine Sprünge mehr.
 *
 * Reine Kotlin-Klasse ohne Android-Abhängigkeit (Unit-Tests auf der JVM).
 */
class EtaEstimator(
    private val warmupMs: Long = 1500,
    private val minFraction: Double = 0.01,
    private val rateTauMs: Double = 8000.0,
    private val displayTauMs: Double = 3000.0,
    /** Anteil der aktuellen Geschwindigkeit an der Mischung (Rest: Gesamtdurchschnitt). */
    private val recentWeight: Double = 0.7,
) {
    private var lastT = -1L
    private var lastF = 0.0
    private var rate = -1.0
    private var eta: Double? = null

    /**
     * @param elapsedMs vergangene Zeit seit Start
     * @param fraction Fortschritt 0..1
     * @return geschätzte Restzeit in ms oder null, solange noch keine sinnvolle Schätzung möglich ist
     */
    fun update(elapsedMs: Long, fraction: Double): Long? {
        val f = fraction.coerceIn(0.0, 1.0)
        if (f >= 1.0) {
            lastT = elapsedMs; lastF = f; eta = 0.0
            return 0L
        }
        val dt = if (lastT >= 0) (elapsedMs - lastT).toDouble() else 0.0
        if (lastT >= 0 && dt > 0) {
            val inst = max(0.0, f - lastF) / dt
            rate = if (rate < 0) inst else rate + (1 - exp(-dt / rateTauMs)) * (inst - rate)
        }
        if (dt > 0 || lastT < 0) { lastT = elapsedMs; lastF = f }

        if (elapsedMs < warmupMs || f < minFraction) return null
        val avg = f / elapsedMs
        val recent = if (rate < 0) avg else max(rate, avg * 0.2)
        val mixed = recentWeight * recent + (1 - recentWeight) * avg
        if (mixed <= 0.0) return eta?.toLong()
        val raw = (1 - f) / mixed

        val prev = eta
        eta = if (prev == null) raw else {
            val predicted = max(0.0, prev - dt)
            predicted + (1 - exp(-dt / displayTauMs)) * (raw - predicted)
        }
        return max(0.0, eta!!).toLong()
    }

    fun reset() {
        lastT = -1L; lastF = 0.0; rate = -1.0; eta = null
    }
}
