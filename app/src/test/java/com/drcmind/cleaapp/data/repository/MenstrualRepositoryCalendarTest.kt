package com.drcmind.cleaapp.data.repository

import com.drcmind.cleaapp.data.local.room.entity.CycleEntity
import com.drcmind.cleaapp.data.local.room.entity.DayEntity
import com.drcmind.cleaapp.data.mapper.toEntity
import com.drcmind.cleaapp.data.remote.NetworkJson
import com.drcmind.cleaapp.data.remote.api.MenstrualApiService
import com.drcmind.cleaapp.domain.model.CalendarDay
import com.drcmind.cleaapp.domain.model.CalendarDayType
import com.drcmind.cleaapp.domain.model.Prediction
import com.drcmind.cleaapp.domain.model.PredictionMethod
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

/**
 * Comportement du calendrier (#11) : le serveur fait foi, le cache prend le
 * relais hors ligne, puis un recalcul local à partir des jours de flux et de
 * la prédiction. Un 401 n'est jamais masqué.
 */
class MenstrualRepositoryCalendarTest {

    private val dao = FakeMenstrualDao()

    private fun repository(client: HttpClient): MenstrualRepositoryImpl =
        MenstrualRepositoryImpl(MenstrualApiService(client), dao) { "2026-08-15" }

    private fun offlineRepository(): MenstrualRepositoryImpl =
        repository(
            HttpClient(MockEngine { throw IOException("réseau indisponible") }) {
                install(ContentNegotiation) { json(NetworkJson) }
                defaultRequest { url("https://clea.test/") }
            }
        )

    private fun repositoryResponding(
        content: String,
        status: HttpStatusCode = HttpStatusCode.OK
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
    fun `un mois recu est mis en cache et ses types sont mappes`() = runTest {
        val result = repositoryResponding(AUGUST_CALENDAR).getCalendar("2026-08")

        assertTrue(result.isSuccess)
        val days = result.getOrThrow()
        assertEquals(3, days.size)
        assertEquals(CalendarDayType.ACTUAL_PERIOD, days.first { it.date == "2026-08-02" }.type)
        assertEquals("MEDIUM", days.first { it.date == "2026-08-02" }.flow)
        assertEquals(CalendarDayType.OVULATION, days.first { it.date == "2026-08-11" }.type)
        assertTrue(days.first { it.date == "2026-08-11" }.isFertile)

        val cached = dao.getCalendarDays("2026-08")
        assertEquals(3, cached.size)
        assertEquals("actual_period", cached.first { it.date == "2026-08-02" }.type)
        assertTrue(dao.calendarWrites > 0)
    }

    @Test
    fun `un mois hors de la reponse est ignore`() = runTest {
        val result = repositoryResponding(AUGUST_CALENDAR).getCalendar("2026-09")

        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().isEmpty())
        assertTrue("Le cache de septembre doit rester vide", dao.getCalendarDays("2026-09").isEmpty())
    }

    @Test
    fun `un mois deja consulte reste disponible hors ligne`() = runTest {
        dao.upsertCalendarDays(
            listOf(
                CalendarDay(
                    date = "2026-08-02",
                    type = CalendarDayType.ACTUAL_PERIOD,
                    source = "actual",
                    isPeriod = true,
                    flow = "MEDIUM"
                ).toEntity("2026-08")
            )
        )

        val result = offlineRepository().getCalendar("2026-08")

        assertTrue(result.isSuccess)
        val days = result.getOrThrow()
        assertEquals(1, days.size)
        assertEquals(CalendarDayType.ACTUAL_PERIOD, days.first().type)
        assertEquals("MEDIUM", days.first().flow)
    }

    @Test
    fun `sans cache le mois est reconstruit avec les flux reels et la prediction`() = runTest {
        seedActiveCycle()
        seedPrediction()

        val result = offlineRepository().getCalendar("2026-08")

        assertTrue(result.isSuccess)
        val byDate = result.getOrThrow().associateBy { it.date }

        // Flux réel : seule la journée MEDIUM est une période.
        assertEquals(CalendarDayType.ACTUAL_PERIOD, byDate["2026-08-02"]?.type)
        assertTrue(byDate["2026-08-02"]?.isPeriod == true)
        assertEquals("MEDIUM", byDate["2026-08-02"]?.flow)

        // Jour suivi sans saignement : jamais marqué comme règles.
        assertEquals(CalendarDayType.ACTUAL_LOGGED, byDate["2026-08-03"]?.type)
        assertFalse(byDate["2026-08-03"]?.isPeriod == true)

        // Un jour d'un autre mois ne fuit pas dans le mois demandé.
        assertNull(byDate["2026-07-31"])

        // Projection : ovulation, fenêtre fertile et règles prévues.
        assertEquals(CalendarDayType.OVULATION, byDate["2026-08-11"]?.type)
        assertTrue(byDate["2026-08-11"]?.isOvulation == true)
        assertEquals(CalendarDayType.FERTILE, byDate["2026-08-06"]?.type)
        assertEquals(CalendarDayType.PREDICTED_PERIOD, byDate["2026-08-25"]?.type)
        assertTrue(byDate["2026-08-25"]?.isPeriod == true)

        assertTrue("Le repli local doit être mis en cache", dao.getCalendarDays("2026-08").isNotEmpty())
    }

    @Test
    fun `le flux reel prime sur la projection`() = runTest {
        seedActiveCycle()
        // La prédiction prévoit des règles le 26, mais un flux réel existe.
        seedPrediction()
        dao.insertDay(
            DayEntity(
                id = "d-predicted",
                cycleId = "c-active",
                date = "2026-08-25",
                flow = "HEAVY",
                painLevel = null,
                mood = null,
                temperature = null,
                weight = null,
                medications = null,
                notes = null
            )
        )

        val result = offlineRepository().getCalendar("2026-08")
        val day = result.getOrThrow().first { it.date == "2026-08-25" }

        assertEquals(CalendarDayType.ACTUAL_PERIOD, day.type)
        assertEquals("HEAVY", day.flow)
        assertTrue(day.isPeriod)
    }

    @Test
    fun `un 401 n est jamais masque par le cache du calendrier`() = runTest {
        dao.upsertCalendarDays(
            listOf(
                CalendarDay("2026-08-02", CalendarDayType.ACTUAL_PERIOD, isPeriod = true)
                    .toEntity("2026-08")
            )
        )

        val result = repositoryResponding(
            """{"message":"Unauthenticated."}""",
            HttpStatusCode.Unauthorized
        ).getCalendar("2026-08")

        assertTrue("Une session expirée doit échouer explicitement", result.isFailure)
        assertTrue(
            result.exceptionOrNull()?.message?.contains("session", ignoreCase = true) == true
        )
    }

    @Test
    fun `un mois vide recu efface le cache obsolete`() = runTest {
        dao.upsertCalendarDays(
            listOf(
                CalendarDay("2026-08-02", CalendarDayType.ACTUAL_PERIOD, isPeriod = true)
                    .toEntity("2026-08")
            )
        )

        val result = repositoryResponding(
            """{"month":"2026-08","months":1,"days":[]}"""
        ).getCalendar("2026-08")

        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().isEmpty())
        assertTrue("Le serveur fait foi", dao.getCalendarDays("2026-08").isEmpty())
    }

    @Test
    fun `sans aucune source locale l echec reseau remonte`() = runTest {
        val result = offlineRepository().getCalendar("2026-08")

        assertTrue(result.isFailure)
        assertFalse(result.isSuccess)
        assertNotNull(result.exceptionOrNull())
    }

    private suspend fun seedActiveCycle() {
        dao.insertCycle(
            CycleEntity(
                id = "c-active",
                startDate = "2026-08-01",
                endDate = null,
                cycleLength = null,
                periodLength = null,
                status = "ACTIVE",
                notes = null
            )
        )
        dao.insertDays(
            listOf(
                day("d1", "2026-08-02", "MEDIUM"),
                day("d2", "2026-08-03", "NONE"),
                day("d3", "2026-07-31", "HEAVY")
            )
        )
    }

    private fun day(id: String, date: String, flow: String) = DayEntity(
        id = id,
        cycleId = "c-active",
        date = date,
        flow = flow,
        painLevel = null,
        mood = null,
        temperature = null,
        weight = null,
        medications = null,
        notes = null
    )

    private suspend fun seedPrediction() {
        dao.upsertPrediction(
            Prediction(
                averageCycleLength = 28,
                averagePeriodLength = 5,
                cycleVariation = 1,
                predictedPeriodStart = "2026-08-25",
                predictedPeriodEnd = "2026-08-29",
                predictedOvulation = "2026-08-11",
                fertilityStart = "2026-08-06",
                fertilityEnd = "2026-08-12",
                confidence = 88f,
                method = PredictionMethod.MEDIAN,
                sampleSize = 4,
                source = com.drcmind.cleaapp.domain.model.PredictionSource.REMOTE
            ).toEntity(now = 1_000L)
        )
    }

    private companion object {
        const val AUGUST_CALENDAR = """
        {
          "month": "2026-08",
          "months": 1,
          "days": [
            {"date":"2026-08-02","type":"actual_period","source":"actual","period":true,"fertile":false,"ovulation":false,"cycle_id":"c1","cycle_day_id":"d1","flow":"MEDIUM"},
            {"date":"2026-08-11","type":"ovulation","source":"predicted","period":false,"fertile":true,"ovulation":true,"cycle_id":null,"cycle_day_id":null,"flow":null},
            {"date":"2026-08-25","type":"predicted_period","source":"predicted","period":true,"fertile":false,"ovulation":false,"cycle_id":null,"cycle_day_id":null,"flow":null}
          ]
        }
        """
    }
}
