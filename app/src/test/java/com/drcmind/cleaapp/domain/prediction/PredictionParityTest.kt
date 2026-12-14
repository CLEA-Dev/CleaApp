package com.drcmind.cleaapp.domain.prediction

import com.drcmind.cleaapp.data.mapper.toDomain
import com.drcmind.cleaapp.data.remote.NetworkJson
import com.drcmind.cleaapp.data.remote.dto.PredictionDto
import com.drcmind.cleaapp.domain.model.PredictionMethod
import com.drcmind.cleaapp.domain.model.PredictionSource
import kotlinx.serialization.decodeFromString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Compare le moteur local à la fixture officielle de l'API (#31).
 *
 * Les dates et les longueurs doivent être identiques. La confiance du
 * back-end n'est pas spécifiée publiquement : le moteur produit sa propre
 * estimation, documentée comme approximation locale (voir
 * `docs/dev/PREDICTIONS_HORS_LIGNE.md`).
 */
class PredictionParityTest {

    private fun fixture(name: String): String {
        val stream = javaClass.classLoader?.getResourceAsStream("fixtures/$name")
            ?: error("Fixture manquante : fixtures/$name")
        return stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    @Test
    fun `la fixture officielle se deserialise avec ses metadonnees`() {
        val dto = NetworkJson.decodeFromString<PredictionDto>(fixture("predictions_reference.json"))

        val prediction = dto.toDomain()
        assertNotNull(prediction)
        prediction!!

        assertEquals(29, prediction.averageCycleLength)
        assertEquals(5, prediction.averagePeriodLength)
        assertEquals(28, prediction.medianCycleLength)
        assertEquals(14, prediction.lutealPhaseLength)
        assertEquals(PredictionMethod.MEDIAN_ROBUST, prediction.method)
        assertEquals(2, prediction.cycleVariation)
        assertEquals(83.5f, prediction.confidence, 0.001f)
        assertEquals("2026-08-26", prediction.predictedPeriodStart)
        assertEquals("2026-08-30", prediction.predictedPeriodEnd)
        assertEquals("2026-08-12", prediction.predictedOvulation)
        assertEquals("2026-08-07", prediction.fertilityStart)
        assertEquals("2026-08-13", prediction.fertilityEnd)
        assertEquals("2026-07-20T10:00:00.000000Z", prediction.calculatedAt)
        assertEquals(PredictionSource.REMOTE, prediction.source)
    }

    @Test
    fun `les dates de la fixture respectent les regles documentees`() {
        val prediction = NetworkJson
            .decodeFromString<PredictionDto>(fixture("predictions_reference.json"))
            .toDomain()!!

        assertEquals(
            "Fin des règles = début + durée - 1",
            prediction.predictedPeriodStart,
            addDays(prediction.predictedPeriodEnd, -(prediction.averagePeriodLength - 1))
        )
        assertEquals(
            "Ovulation = début - phase lutéale",
            prediction.predictedOvulation,
            addDays(prediction.predictedPeriodStart, -prediction.lutealPhaseLength)
        )
        assertEquals(
            "Fenêtre fertile = ovulation - 5 jours",
            prediction.fertilityStart,
            addDays(prediction.predictedOvulation, -5)
        )
        assertEquals(
            "Fenêtre fertile = ovulation + 1 jour",
            prediction.fertilityEnd,
            addDays(prediction.predictedOvulation, 1)
        )
    }

    @Test
    fun `le moteur local reproduit les dates et longueurs de la fixture`() {
        // Historique cohérent avec les agrégats documentés : moyenne 29,
        // médiane 28, un cycle atypique de 50 jours exclu par IQR.
        val prediction = PredictionEngine.predict(
            completedCycles = listOf(
                CompletedCycleInput("2025-12-31", 27, 5),
                CompletedCycleInput("2026-01-28", 28, 5),
                CompletedCycleInput("2026-02-25", 28, 5),
                CompletedCycleInput("2026-03-25", 28, 5),
                CompletedCycleInput("2026-04-22", 29, 5),
                CompletedCycleInput("2026-05-21", 35, 5),
                CompletedCycleInput("2026-06-25", 50, 5)
            ),
            referenceStartDate = "2026-07-29",
            lutealPhaseLength = 14,
            today = "2026-07-20"
        )!!

        assertEquals(PredictionMethod.MEDIAN_ROBUST, prediction.method)
        assertEquals(1, prediction.outliersExcluded)
        assertEquals(7, prediction.sampleSize)
        assertEquals(29, prediction.averageCycleLength)
        assertEquals(28, prediction.medianCycleLength)
        assertEquals(14, prediction.lutealPhaseLength)

        assertEquals("2026-08-26", prediction.predictedPeriodStart)
        assertEquals("2026-08-30", prediction.predictedPeriodEnd)
        assertEquals("2026-08-12", prediction.predictedOvulation)
        assertEquals("2026-08-07", prediction.fertilityStart)
        assertEquals("2026-08-13", prediction.fertilityEnd)

        assertTrue("La confiance locale reste dans l'échelle 0-100", prediction.confidence in 0f..100f)
        assertEquals(PredictionSource.LOCAL, prediction.source)
    }

    @Test
    fun `une methode inconnue ne casse pas le mapping`() {
        assertNull(PredictionMethod.fromWire("mystery"))
        assertNull(PredictionMethod.fromWire(null))
        assertEquals(PredictionMethod.MEAN, PredictionMethod.fromWire("mean"))
        assertEquals(PredictionMethod.MEDIAN, PredictionMethod.fromWire("median"))
        assertEquals(PredictionMethod.MEDIAN_ROBUST, PredictionMethod.fromWire("median_robust"))
    }

    private fun addDays(value: String, days: Int): String {
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val date: Date = format.parse(value)!!
        val calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            time = date
            add(Calendar.DAY_OF_MONTH, days)
        }
        return format.format(calendar.time)
    }
}
