package com.drcmind.cleaapp.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalendarDeepLinkTest {

    @Test
    fun `parse un deep link calendrier valide`() {
        assertEquals(
            "2026-12",
            CalendarDeepLink.parseMonth("clea://calendar?month=2026-12")
        )
    }

    @Test
    fun `normalise un mois valide`() {
        assertEquals(
            "2026-01",
            CalendarDeepLink.parseMonth("clea://calendar?month=2026-01")
        )
    }

    @Test
    fun `retourne null si le mois est absent`() {
        assertNull(CalendarDeepLink.parseMonth("clea://calendar"))
        assertNull(CalendarDeepLink.parseMonth("clea://calendar?foo=bar"))
    }

    @Test
    fun `retourne null si le mois est invalide`() {
        assertNull(CalendarDeepLink.parseMonth("clea://calendar?month=2026-13"))
        assertNull(CalendarDeepLink.parseMonth("clea://calendar?month=2026-00"))
        assertNull(CalendarDeepLink.parseMonth("clea://calendar?month=2026-1"))
        assertNull(CalendarDeepLink.parseMonth("clea://calendar?month=decembre"))
        assertNull(CalendarDeepLink.parseMonth("clea://calendar?month="))
    }

    @Test
    fun `retourne null pour un mauvais scheme host ou uri`() {
        assertNull(CalendarDeepLink.parseMonth("https://calendar?month=2026-12"))
        assertNull(CalendarDeepLink.parseMonth("clea://profile?month=2026-12"))
        assertNull(CalendarDeepLink.parseMonth("clea://calendar/2026-12?month=2026-12"))
        assertNull(CalendarDeepLink.parseMonth("not a uri"))
        assertNull(CalendarDeepLink.parseMonth(null as String?))
        assertNull(CalendarDeepLink.parseMonth(""))
    }

    @Test
    fun `ignore les autres parametres`() {
        assertEquals(
            "2026-12",
            CalendarDeepLink.parseMonth("clea://calendar?source=notif&month=2026-12&x=1")
        )
    }
}

