package com.drcmind.cleaapp.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Validation explicite des dates et durées saisies (#32). */
class CycleInputValidatorTest {

    private val today = "2026-07-30"

    @Test
    fun `une date de debut anterieure est acceptee`() {
        val result = CycleInputValidator.validateStartDate("2026-05-10", today)
        assertTrue(result is CycleInputResult.Valid)
        assertEquals("2026-05-10", (result as CycleInputResult.Valid).value)
    }

    @Test
    fun `une date de debut future est refusee avec un message explicite`() {
        val result = CycleInputValidator.validateStartDate("2026-07-31", today)
        assertTrue(result is CycleInputResult.Invalid)
        assertTrue((result as CycleInputResult.Invalid).message.contains("futur"))
    }

    @Test
    fun `les dates mal formees sont refusees`() {
        listOf("2026-02-30", "10/05/2026", "2026-5-1", "1899-12-31", "").forEach { raw ->
            val result = CycleInputValidator.validateStartDate(raw, today)
            assertTrue("`$raw` devait être refusée", result is CycleInputResult.Invalid)
        }
    }

    @Test
    fun `la date de fin doit etre posterieure au debut et non future`() {
        assertTrue(
            CycleInputValidator.validateEndDate("2026-05-10", "2026-05-10", today)
                is CycleInputResult.Invalid
        )
        assertTrue(
            CycleInputValidator.validateEndDate("2026-05-09", "2026-05-10", today)
                is CycleInputResult.Invalid
        )
        assertTrue(
            CycleInputValidator.validateEndDate("2026-07-31", "2026-05-10", today)
                is CycleInputResult.Invalid
        )
        val valid = CycleInputValidator.validateEndDate("2026-06-06", "2026-05-10", today)
        assertTrue(valid is CycleInputResult.Valid)
        assertEquals(28, CycleInputValidator.deriveCycleLength("2026-05-10", "2026-06-06"))
    }

    @Test
    fun `les durees invalides ne sont pas remplacees par 28 ou 5`() {
        assertTrue(
            CycleInputValidator.validateCycleLength("abc", 28) is CycleInputResult.Invalid
        )
        assertTrue(
            CycleInputValidator.validateCycleLength("0", 28) is CycleInputResult.Invalid
        )
        assertTrue(
            CycleInputValidator.validateCycleLength("101", 28) is CycleInputResult.Invalid
        )
        assertTrue(
            CycleInputValidator.validateCycleLength("40", 28) is CycleInputResult.Invalid
        )
        assertTrue(
            CycleInputValidator.validatePeriodLength("31", 5) is CycleInputResult.Invalid
        )
        assertTrue(
            CycleInputValidator.validatePeriodLength("12", 5) is CycleInputResult.Invalid
        )
        val cycle = CycleInputValidator.validateCycleLength("", 28)
        assertEquals(28, (cycle as CycleInputResult.Valid).value)
        val period = CycleInputValidator.validatePeriodLength("", 5)
        assertEquals(5, (period as CycleInputResult.Valid).value)
    }

    @Test
    fun `la duree des regles derivee ignore les journees sans saignement`() {
        val days = listOf(
            CycleDay(id = "1", date = "2026-05-10", flow = "HEAVY", painLevel = null, mood = null, temperature = null, weight = null, medications = null, notes = null),
            CycleDay(id = "2", date = "2026-05-11", flow = "LIGHT", painLevel = null, mood = null, temperature = null, weight = null, medications = null, notes = null),
            CycleDay(id = "3", date = "2026-05-12", flow = "NONE", painLevel = null, mood = null, temperature = null, weight = null, medications = null, notes = null)
        )
        assertEquals(2, CycleInputValidator.derivePeriodLength(days))
    }

    @Test
    fun `une journee ne peut pas etre datee dans le futur`() {
        assertTrue(
            CycleInputValidator.validateDayDate("2026-07-31", today) is CycleInputResult.Invalid
        )
        assertTrue(
            CycleInputValidator.validateDayDate("2026-05-10", today) is CycleInputResult.Valid
        )
    }
}
