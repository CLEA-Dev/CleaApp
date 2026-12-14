package com.drcmind.cleaapp.domain.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * L'incertitude doit être lisible sans jargon (#31).
 */
class PredictionUncertaintyTest {

    private fun prediction(
        sampleSize: Int = 0,
        outliersExcluded: Int = 0,
        source: PredictionSource = PredictionSource.REMOTE
    ) = Prediction(
        averageCycleLength = 28,
        averagePeriodLength = 5,
        cycleVariation = 2,
        predictedPeriodStart = "2026-01-29",
        predictedPeriodEnd = "2026-02-02",
        predictedOvulation = "2026-01-15",
        fertilityStart = "2026-01-10",
        fertilityEnd = "2026-01-16",
        confidence = 80f,
        sampleSize = sampleSize,
        outliersExcluded = outliersExcluded,
        source = source
    )

    @Test
    fun `un historique suffisant est annonce simplement`() {
        val note = prediction(sampleSize = 6).uncertaintyNote()

        assertTrue(note.contains("6 cycles"))
        assertFalse(note.contains("limité", ignoreCase = true))
        assertFalse(note.contains("hors ligne", ignoreCase = true))
    }

    @Test
    fun `moins de trois cycles signale une fiabilite limitee`() {
        assertTrue(prediction(sampleSize = 1).uncertaintyNote().contains("fiabilité limitée"))
        assertTrue(prediction(sampleSize = 2).uncertaintyNote().contains("fiabilité limitée"))
    }

    @Test
    fun `les outliers et le calcul hors ligne sont explicites`() {
        val note = prediction(
            sampleSize = 4,
            outliersExcluded = 2,
            source = PredictionSource.LOCAL
        ).uncertaintyNote()

        assertTrue(note.contains("4 cycles"))
        assertTrue(note.contains("2 cycles atypiques écartés"))
        assertTrue(note.contains("calcul hors ligne"))
    }

    @Test
    fun `une prediction synchronisee relue est identifiee comme telle`() {
        val note = prediction(sampleSize = 5, source = PredictionSource.CACHE).uncertaintyNote()

        assertTrue(note.contains("dernière estimation synchronisée"))
    }

    @Test
    fun `sans nombre de cycles connus le texte reste prudent`() {
        val note = prediction(sampleSize = 0).uncertaintyNote()

        assertTrue(note.contains("votre historique"))
        assertFalse(note.contains("0 cycle"))
    }
}
