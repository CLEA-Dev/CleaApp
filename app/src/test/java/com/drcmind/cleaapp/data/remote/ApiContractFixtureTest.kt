package com.drcmind.cleaapp.data.remote

import com.drcmind.cleaapp.data.mapper.toDomain
import com.drcmind.cleaapp.data.model.Mood
import com.drcmind.cleaapp.data.remote.dto.AuthResponseDto
import com.drcmind.cleaapp.data.remote.dto.CycleDayDto
import com.drcmind.cleaapp.data.remote.dto.DashboardDto
import kotlinx.serialization.decodeFromString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests de contrat à partir de réponses JSON conformes à l'API Laravel.
 * Les fixtures vivent dans `src/test/resources/fixtures`.
 */
class ApiContractFixtureTest {

    private fun fixture(name: String): String {
        val stream = javaClass.classLoader?.getResourceAsStream("fixtures/$name")
            ?: error("Fixture manquante : fixtures/$name")
        return stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    @Test
    fun `dashboard sans prediction ni statistiques se deserialise`() {
        val dto = NetworkJson.decodeFromString<DashboardDto>(fixture("dashboard_new_user.json"))

        assertNull(dto.predictions)

        val domain = dto.toDomain()
        assertNull(domain.activeCycle)
        assertNull(domain.predictions)
        assertEquals(0, domain.stats.completedCyclesCount)
        assertEquals(0, domain.stats.averageCycleLength)
        assertEquals(0, domain.stats.averagePeriodLength)
        assertEquals(0, domain.stats.cycleVariation)
    }

    @Test
    fun `prediction vide apres suppression du dernier cycle est ignoree`() {
        val dto = NetworkJson.decodeFromString<DashboardDto>(fixture("dashboard_prediction_deleted.json"))

        assertNotNull(dto.predictions)
        assertNotNull(dto.activeCycle)

        val domain = dto.toDomain()
        // Dates nulles => pas de prédiction exploitable, l'UI n'affiche pas de bandeau vide.
        assertNull(domain.predictions)
        assertEquals("01jvfr9z4y6k7x2m3n8p0qw5tc", domain.activeCycle?.id)
    }

    @Test
    fun `jour avec humeur NORMAL se deserialise`() {
        val dto = NetworkJson.decodeFromString<CycleDayDto>(fixture("cycle_day_normal.json"))

        assertEquals(Mood.NORMAL, dto.mood)

        val domain = dto.toDomain()
        assertEquals("NORMAL", domain.mood)
        assertEquals("MEDIUM", domain.flow)
        assertEquals(1, domain.symptoms.size)
    }

    @Test
    fun `reponse de connexion expose le token bearer`() {
        val dto = NetworkJson.decodeFromString<AuthResponseDto>(fixture("login_success.json"))

        assertEquals("Bearer", dto.tokenType)
        assertTrue(dto.accessToken!!.startsWith("1|"))
        assertEquals("hermesoliho@clea.com", dto.user?.email)
        assertEquals("admin", dto.user?.role)
    }
}
