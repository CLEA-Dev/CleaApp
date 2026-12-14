package com.drcmind.cleaapp.domain.prediction

import com.drcmind.cleaapp.domain.model.PredictionMethod
import com.drcmind.cleaapp.domain.model.PredictionSource
import com.drcmind.cleaapp.domain.model.getFertilityRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Preuves du moteur de prédiction (#31), sans Android ni réseau.
 *
 * Les règles vérifiées sont celles documentées par l'API : moyenne avant 3
 * cycles, médiane ensuite, exclusion des valeurs aberrantes par IQR × 1,5,
 * ovulation = prochaine date − phase lutéale, fenêtre fertile J-5/J+1.
 */
class PredictionEngineTest {

    private fun cycle(start: String, length: Int?, period: Int? = 5) =
        CompletedCycleInput(startDate = start, cycleLength = length, periodLength = period)

    @Test
    fun `trois cycles reguliers utilisent la mediane sans outlier`() {
        val prediction = PredictionEngine.predict(
            completedCycles = listOf(
                cycle("2025-11-06", 28),
                cycle("2025-12-04", 28),
                cycle("2026-01-01", 28)
            ),
            referenceStartDate = "2026-01-01",
            today = "2026-01-20"
        )!!

        assertEquals(PredictionMethod.MEDIAN, prediction.method)
        assertEquals(28, prediction.averageCycleLength)
        assertEquals(28, prediction.medianCycleLength)
        assertEquals(3, prediction.sampleSize)
        assertEquals(0, prediction.outliersExcluded)
        assertEquals(0, prediction.cycleVariation)
        assertEquals("2026-01-29", prediction.predictedPeriodStart)
        assertEquals("2026-02-02", prediction.predictedPeriodEnd)
        assertEquals("2026-01-15", prediction.predictedOvulation)
        assertEquals("2026-01-10", prediction.fertilityStart)
        assertEquals("2026-01-16", prediction.fertilityEnd)
        assertEquals(92f, prediction.confidence, 0.01f)
        assertEquals(PredictionSource.LOCAL, prediction.source)
    }

    @Test
    fun `moins de trois cycles utilisent la moyenne`() {
        val prediction = PredictionEngine.predict(
            completedCycles = listOf(
                cycle("2025-12-10", 30),
                cycle("2026-01-09", 26)
            ),
            referenceStartDate = "2026-01-09",
            today = "2026-01-20"
        )!!

        assertEquals(PredictionMethod.MEAN, prediction.method)
        assertEquals(28, prediction.averageCycleLength)
        assertEquals(2, prediction.sampleSize)
        assertEquals(2, prediction.cycleVariation)
        assertEquals("2026-02-06", prediction.predictedPeriodStart)
        assertEquals(70f, prediction.confidence, 0.01f)
    }

    @Test
    fun `un cycle aberrant est exclu et la methode devient median_robust`() {
        val prediction = PredictionEngine.predict(
            completedCycles = listOf(
                cycle("2025-08-01", 26),
                cycle("2025-08-27", 27),
                cycle("2025-09-23", 28),
                cycle("2025-10-21", 29),
                cycle("2025-11-19", 45)
            ),
            referenceStartDate = "2026-01-01",
            today = "2026-01-20"
        )!!

        assertEquals(PredictionMethod.MEDIAN_ROBUST, prediction.method)
        assertEquals(1, prediction.outliersExcluded)
        assertEquals(5, prediction.sampleSize)
        assertEquals(28, prediction.averageCycleLength)
        assertEquals(28, prediction.medianCycleLength)
        assertEquals(2, prediction.cycleVariation)
        assertEquals("2026-01-29", prediction.predictedPeriodStart)
    }

    @Test
    fun `un cycle tres aberrant parmi quatre est ecarte`() {
        val prediction = PredictionEngine.predict(
            completedCycles = listOf(
                cycle("2025-11-01", 28),
                cycle("2025-11-29", 28),
                cycle("2025-12-27", 28),
                cycle("2026-01-24", 50)
            ),
            referenceStartDate = "2026-01-24",
            today = "2026-02-01"
        )!!

        assertEquals(PredictionMethod.MEDIAN_ROBUST, prediction.method)
        assertEquals(1, prediction.outliersExcluded)
        assertEquals(28, prediction.averageCycleLength)
        assertEquals("2026-02-21", prediction.predictedPeriodStart)
        assertTrue("L'outlier doit réduire la confiance", prediction.confidence < 90f)
    }

    @Test
    fun `les donnees incompletes sont ignorees sans faire echouer le calcul`() {
        val prediction = PredictionEngine.predict(
            completedCycles = listOf(
                cycle("2026-01-01", null),
                cycle("2026-01-31", null),
                cycle("2026-03-02", 30, period = null)
            ),
            today = "2026-03-05"
        )!!

        assertEquals(PredictionMethod.MEAN, prediction.method)
        assertEquals(1, prediction.sampleSize)
        assertEquals(30, prediction.averageCycleLength)
        assertEquals(5, prediction.averagePeriodLength)
        assertEquals(0, prediction.cycleVariation)
        assertEquals("2026-04-01", prediction.predictedPeriodStart)
        assertEquals("2026-04-05", prediction.predictedPeriodEnd)
        assertEquals("2026-03-18", prediction.predictedOvulation)
    }

    @Test
    fun `aucune longueur valide ne produit pas de prediction`() {
        assertNull(
            PredictionEngine.predict(
                completedCycles = listOf(
                    cycle("2026-01-01", 0),
                    cycle("2026-01-31", 5),
                    cycle("2026-03-02", 200),
                    cycle("2026-04-01", null)
                )
            )
        )
        assertNull(PredictionEngine.predict(emptyList()))
    }

    @Test
    fun `la phase luteale est bornee entre 10 et 16 jours`() {
        val prediction = PredictionEngine.predict(
            completedCycles = listOf(cycle("2026-01-01", 28)),
            referenceStartDate = "2026-01-01",
            lutealPhaseLength = 20,
            today = "2026-01-10"
        )!!

        assertEquals(16, prediction.lutealPhaseLength)
        assertEquals("2026-01-13", prediction.predictedOvulation)
        assertEquals("2026-01-08", prediction.fertilityStart)
    }

    @Test
    fun `une prediction passee est avancee jusqu a la prochaine occurrence`() {
        val prediction = PredictionEngine.predict(
            completedCycles = listOf(cycle("2026-01-01", 28)),
            referenceStartDate = "2026-01-01",
            today = "2026-03-01"
        )!!

        assertEquals("2026-03-26", prediction.predictedPeriodStart)
    }

    @Test
    fun `le passage d annee est gere`() {
        val prediction = PredictionEngine.predict(
            completedCycles = listOf(cycle("2026-12-20", 28)),
            referenceStartDate = "2026-12-20",
            today = "2026-12-21"
        )!!

        assertEquals("2027-01-17", prediction.predictedPeriodStart)
        assertEquals("2027-01-03", prediction.predictedOvulation)
    }

    @Test
    fun `la fenetre fertile couvre sept jours`() {
        val prediction = PredictionEngine.predict(
            completedCycles = listOf(cycle("2026-01-01", 28)),
            referenceStartDate = "2026-01-01",
            today = "2026-01-05"
        )!!

        val fertile = prediction.getFertilityRange()
        assertEquals(7, fertile.size)
        assertEquals("2026-01-10", fertile.first())
        assertEquals("2026-01-16", fertile.last())
    }

    @Test
    fun `la confiance baisse avec un petit echantillon et les outliers`() {
        val sixRegular = PredictionEngine.predict(
            completedCycles = (0 until 6).map { cycle("2025-0${it + 1}-01", 28) },
            referenceStartDate = "2025-06-01",
            today = "2025-06-02"
        )!!
        val twoRegular = PredictionEngine.predict(
            completedCycles = listOf(cycle("2025-01-01", 28), cycle("2025-01-29", 28)),
            referenceStartDate = "2025-01-29",
            today = "2025-02-01"
        )!!
        val withOutlier = PredictionEngine.predict(
            completedCycles = listOf(
                cycle("2025-01-01", 28),
                cycle("2025-01-29", 28),
                cycle("2025-02-26", 28),
                cycle("2025-03-26", 60)
            ),
            referenceStartDate = "2025-03-26",
            today = "2025-04-01"
        )!!

        assertEquals(100f, sixRegular.confidence, 0.01f)
        assertEquals(80f, twoRegular.confidence, 0.01f)
        assertTrue(
            "Un outlier doit réduire la confiance par rapport à un historique régulier",
            withOutlier.confidence < sixRegular.confidence
        )
        assertTrue(withOutlier.confidence in 0f..100f)
    }
}
