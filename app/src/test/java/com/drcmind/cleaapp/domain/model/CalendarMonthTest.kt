package com.drcmind.cleaapp.domain.model

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale

/**
 * Navigation mensuelle du calendrier (#11), sans Android.
 */
class CalendarMonthTest {

    private val originalLocale = Locale.getDefault()

    @Before
    fun setUp() {
        Locale.setDefault(Locale.FRENCH)
    }

    @After
    fun tearDown() {
        Locale.setDefault(originalLocale)
    }

    @Test
    fun `le mois courant respecte le format de l API`() {
        assertTrue(CalendarMonth.current().matches(Regex("\\d{4}-\\d{2}")))
    }

    @Test
    fun `un mois invalide est remplace par le mois courant`() {
        val current = CalendarMonth.current()

        assertEquals(current, CalendarMonth.normalize("2026-13"))
        assertEquals(current, CalendarMonth.normalize("2026-8"))
        assertEquals(current, CalendarMonth.normalize(""))
        assertEquals(current, CalendarMonth.normalize(null))
        assertEquals("2026-08", CalendarMonth.normalize("2026-08"))
    }

    @Test
    fun `le decalage gere les changements d annee`() {
        assertEquals("2026-09", CalendarMonth.shift("2026-08", 1))
        assertEquals("2026-07", CalendarMonth.shift("2026-08", -1))
        assertEquals("2027-01", CalendarMonth.shift("2026-12", 1))
        assertEquals("2025-12", CalendarMonth.shift("2026-01", -1))
        assertEquals("2027-02", CalendarMonth.shift("2026-02", 12))
    }

    @Test
    fun `les mois valides sont acceptes et les autres rejetes`() {
        assertTrue(CalendarMonth.isValid("2026-08"))
        assertTrue(CalendarMonth.isValid("2026-12"))
        assertFalse(CalendarMonth.isValid("2026-00"))
        assertFalse(CalendarMonth.isValid("2026-13"))
        assertFalse(CalendarMonth.isValid("26-08"))
        assertFalse(CalendarMonth.isValid("2026/08"))
    }

    @Test
    fun `le libelle contient le mois et l annee`() {
        val label = CalendarMonth.label("2026-08")

        assertTrue("Libellé inattendu : $label", label.contains("2026"))
        assertTrue("Libellé inattendu : $label", label.contains("août", ignoreCase = true))
        assertTrue("La première lettre doit être majuscule : $label", label.first().isUpperCase())
    }
}
