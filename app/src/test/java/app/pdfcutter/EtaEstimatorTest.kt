package app.pdfcutter

import app.pdfcutter.core.EtaEstimator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class EtaEstimatorTest {

    /** Simuliert einen Lauf mit Messungen alle 150 ms; speed(t) = Anteil pro ms. */
    private fun run(totalMs: Long, speed: (Long) -> Double): List<Pair<Long, Long?>> {
        val e = EtaEstimator()
        var f = 0.0
        var t = 0L
        val out = ArrayList<Pair<Long, Long?>>()
        while (f < 1.0 && t < totalMs) {
            t += 150
            f = (f + speed(t) * 150).coerceAtMost(1.0)
            out += t to e.update(t, f)
        }
        return out
    }

    @Test fun keineSchaetzungInDerAnlaufphase() {
        val e = EtaEstimator()
        assertNull(e.update(500, 0.2))
        assertNull(e.update(3000, 0.005))
    }

    @Test fun fertigIstNull() {
        val e = EtaEstimator()
        e.update(2000, 0.5)
        assertEquals(0L, e.update(4000, 1.0))
    }

    @Test fun gleichmaessigesTempoTrifftDieEchteRestzeit() {
        // 100 s Gesamtdauer, gleichmäßig
        val r = run(200_000) { 1.0 / 100_000 }
        for ((t, eta) in r.filter { it.first in 10_000..90_000 }) {
            val truth = 100_000 - t
            assertTrue("t=$t eta=$eta wahr=$truth", abs(eta!! - truth) < truth * 0.10 + 1500)
        }
    }

    @Test fun keineSpruengeBeiTempowechsel() {
        // erst schnell (Analyse), ab 20 s fünfmal langsamer (Schreiben großer Dateien)
        val r = run(400_000) { t -> if (t < 20_000) 1.0 / 50_000 else 1.0 / 250_000 }
        val est = r.filter { it.second != null && it.first > 3000 }
        var maxJump = 0L
        for (i in 1 until est.size) {
            val (t0, e0) = est[i - 1]; val (t1, e1) = est[i]
            // erwartete Änderung: −150 ms (Herunterzählen); alles darüber hinaus ist ein Sprung
            val jump = abs((e1!! - e0!!) + (t1 - t0))
            if (jump > maxJump) maxJump = jump
        }
        // die alte Formel sprang hier um viele Sekunden pro Messung
        assertTrue("größter Sprung $maxJump ms", maxJump < 6_000)
        // und nähert sich trotzdem der neuen Wirklichkeit an
        val late = est.first { it.first >= 150_000 }
        val f150 = 20_000.0 / 50_000 + (150_000 - 20_000.0) / 250_000
        val truth = ((1 - f150) * 250_000).toLong()
        assertTrue("eta=${late.second} wahr=$truth", abs(late.second!! - truth) < truth * 0.2)
    }
}
