package com.drcmind.cleaapp.data.repository

import com.drcmind.cleaapp.data.local.room.entity.CycleEntity
import com.drcmind.cleaapp.data.mapper.toEntity
import com.drcmind.cleaapp.data.remote.NetworkJson
import com.drcmind.cleaapp.data.remote.api.MenstrualApiService
import com.drcmind.cleaapp.domain.model.Prediction
import com.drcmind.cleaapp.domain.model.PredictionMethod
import com.drcmind.cleaapp.domain.model.PredictionSource
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Comportement hors ligne du repository (#31) : une prédiction synchronisée
 * reste lisible, un recalcul local prend le relais, mais une erreur
 * d'authentification n'est jamais masquée par le cache.
 */
class MenstrualRepositoryOfflineTest {

    private val dao = FakeMenstrualDao()
    private val today = "2026-07-20"

    private fun repository(client: HttpClient): MenstrualRepositoryImpl =
        MenstrualRepositoryImpl(MenstrualApiService(client), dao) { today }

    private fun offlineRepository(): MenstrualRepositoryImpl =
        repository(
            HttpClient(MockEngine { throw IOException("réseau indisponible") }) {
                install(ContentNegotiation) { json(NetworkJson) }
                defaultRequest { url("https://clea.test/") }
            }
        )

    private fun repositoryResponding(
        content: String,
        status: HttpStatusCode
    ): MenstrualRepositoryImpl =
        repository(
            HttpClient(MockEngine {
                respond(
                    content = content,
                    status = status,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
                )
            }) {
                install(ContentNegotiation) { json(NetworkJson) }
                defaultRequest { url("https://clea.test/") }
            }
        )

    @Test
    fun `une prediction synchronisee reste disponible hors ligne`() = runTest {
        dao.upsertPrediction(cachedPrediction().toEntity(now = 1_000L))

        val result = offlineRepository().getPredictions()

        assertTrue(result.isSuccess)
        val prediction = result.getOrThrow()
        assertEquals(PredictionSource.CACHE, prediction.source)
        assertEquals("2026-08-26", prediction.predictedPeriodStart)
        assertEquals(PredictionMethod.MEDIAN_ROBUST, prediction.method)
        assertEquals(83.5f, prediction.confidence, 0.01f)
    }

    @Test
    fun `sans cache le repository recalcule localement et persiste le resultat`() = runTest {
        seedCompletedCycles()
        seedActiveCycle(startDate = "2026-07-01")

        val result = offlineRepository().getPredictions()

        assertTrue(result.isSuccess)
        val prediction = result.getOrThrow()
        assertEquals(PredictionSource.LOCAL, prediction.source)
        assertEquals(PredictionMethod.MEDIAN_ROBUST, prediction.method)
        assertEquals(7, prediction.sampleSize)
        assertEquals(1, prediction.outliersExcluded)
        assertEquals("2026-07-29", prediction.predictedPeriodStart)
        assertNotNull("L'estimation locale doit être mise en cache", dao.prediction)
        assertEquals("LOCAL", dao.prediction?.source)
    }

    @Test
    fun `sans cache ni cycle local l echec reseau remonte`() = runTest {
        val result = offlineRepository().getPredictions()

        assertTrue(result.isFailure)
        assertTrue(
            "Le message doit rester utilisateur",
            result.exceptionOrNull()?.message?.contains("connexion", ignoreCase = true) == true ||
                result.exceptionOrNull()?.message?.contains("réseau", ignoreCase = true) == true
        )
    }

    @Test
    fun `le dashboard hors ligne utilise le cache et les statistiques associees`() = runTest {
        dao.upsertPrediction(cachedPrediction().toEntity(now = 1_000L))
        dao.insertCycle(activeCycle("c-active", "2026-07-01"))

        val result = offlineRepository().getDashboard()

        assertTrue(result.isSuccess)
        val dashboard = result.getOrThrow()
        assertEquals("c-active", dashboard.activeCycle?.id)
        assertEquals(PredictionSource.CACHE, dashboard.predictions?.source)
        assertEquals(6, dashboard.stats.completedCyclesCount)
        assertEquals(29, dashboard.stats.averageCycleLength)
    }

    @Test
    fun `un dashboard recu est mis en cache avec son echantillon`() = runTest {
        val result = repositoryResponding(DASHBOARD_WITH_PREDICTION, HttpStatusCode.OK)
            .getDashboard()

        assertTrue(result.isSuccess)
        val prediction = result.getOrThrow().predictions!!
        assertEquals(PredictionSource.REMOTE, prediction.source)
        assertEquals(6, prediction.sampleSize)
        assertNotNull(dao.prediction)
        assertEquals("REMOTE", dao.prediction?.source)
        assertEquals("2026-08-26", dao.prediction?.predictedPeriodStart)
    }

    @Test
    fun `un dashboard sans prediction efface le cache obsolete`() = runTest {
        dao.upsertPrediction(cachedPrediction().toEntity(now = 1_000L))

        val result = repositoryResponding(DASHBOARD_WITHOUT_PREDICTION, HttpStatusCode.OK)
            .getDashboard()

        assertTrue(result.isSuccess)
        assertNull(result.getOrThrow().predictions)
        assertNull("Une prédiction supprimée côté serveur ne doit pas survivre", dao.prediction)
        assertTrue(dao.predictionClears > 0)
    }

    @Test
    fun `un 401 n est jamais masque par le cache`() = runTest {
        dao.upsertPrediction(cachedPrediction().toEntity(now = 1_000L))

        val result = repositoryResponding(
            """{"message":"Unauthenticated."}""",
            HttpStatusCode.Unauthorized
        ).getDashboard()

        assertTrue("Une session expirée doit échouer explicitement", result.isFailure)
        assertTrue(
            "Le message doit parler de session",
            result.exceptionOrNull()?.message?.contains("session", ignoreCase = true) == true
        )
        assertFalse(
            "Le cache ne doit pas produire un faux dashboard",
            result.isSuccess
        )
    }

    @Test
    fun `un 5xx sert le cache sans casser l ecran`() = runTest {
        dao.upsertPrediction(cachedPrediction().toEntity(now = 1_000L))
        dao.insertCycle(activeCycle("c-active", "2026-07-01"))

        val result = repositoryResponding(
            """{"message":"Server Error"}""",
            HttpStatusCode.InternalServerError
        ).getDashboard()

        assertTrue(result.isSuccess)
        assertEquals(PredictionSource.CACHE, result.getOrThrow().predictions?.source)
    }

    private suspend fun seedCompletedCycles() {
        val lengths = listOf(27, 28, 28, 28, 29, 35, 50)
        lengths.forEachIndexed { index, length ->
            dao.insertCycle(
                CycleEntity(
                    id = "completed-$index",
                    startDate = addDays("2026-07-01", -((lengths.size - index) * 28)),
                    endDate = addDays("2026-07-01", -((lengths.size - index) * 28) + length - 1),
                    cycleLength = length,
                    periodLength = 5,
                    status = "COMPLETED",
                    notes = null
                )
            )
        }
    }

    private suspend fun seedActiveCycle(startDate: String) {
        dao.insertCycle(activeCycle("c-active", startDate))
    }

    private fun activeCycle(id: String, startDate: String) = CycleEntity(
        id = id,
        startDate = startDate,
        endDate = null,
        cycleLength = null,
        periodLength = null,
        status = "ACTIVE",
        notes = null
    )

    private fun cachedPrediction() = Prediction(
        averageCycleLength = 29,
        averagePeriodLength = 5,
        cycleVariation = 2,
        predictedPeriodStart = "2026-08-26",
        predictedPeriodEnd = "2026-08-30",
        predictedOvulation = "2026-08-12",
        fertilityStart = "2026-08-07",
        fertilityEnd = "2026-08-13",
        confidence = 83.5f,
        medianCycleLength = 28,
        lutealPhaseLength = 14,
        method = PredictionMethod.MEDIAN_ROBUST,
        sampleSize = 6,
        source = PredictionSource.REMOTE
    )

    private fun addDays(value: String, days: Int): String {
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            time = format.parse(value)!!
            add(Calendar.DAY_OF_MONTH, days)
        }
        return format.format(calendar.time)
    }

    private companion object {
        const val DASHBOARD_WITH_PREDICTION = """
        {
          "active_cycle": {
            "id": "c-active",
            "start_date": "2026-07-01",
            "status": "ACTIVE",
            "cycle_days": []
          },
          "predictions": {
            "average_cycle_length": 29,
            "average_period_length": 5,
            "median_cycle_length": 28,
            "luteal_phase_length": 14,
            "method": "median_robust",
            "cycle_variation": 2,
            "predicted_period_start": "2026-08-26",
            "predicted_period_end": "2026-08-30",
            "predicted_ovulation": "2026-08-12",
            "fertility_start": "2026-08-07",
            "fertility_end": "2026-08-13",
            "confidence": 83.5,
            "calculated_at": "2026-07-20T10:00:00.000000Z"
          },
          "statistics": {
            "completed_cycles_count": 6,
            "average_cycle_length": 29,
            "average_period_length": 5,
            "median_cycle_length": 28,
            "method": "median_robust",
            "cycle_variation": 2
          }
        }
        """

        const val DASHBOARD_WITHOUT_PREDICTION = """
        {
          "active_cycle": null,
          "predictions": null,
          "statistics": {
            "completed_cycles_count": 0,
            "average_cycle_length": null,
            "average_period_length": null,
            "cycle_variation": null
          }
        }
        """
    }
}
