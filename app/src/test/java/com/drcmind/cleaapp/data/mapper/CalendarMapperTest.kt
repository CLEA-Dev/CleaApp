package com.drcmind.cleaapp.data.mapper

import com.drcmind.cleaapp.data.local.room.entity.CalendarDayEntity
import com.drcmind.cleaapp.data.remote.NetworkJson
import com.drcmind.cleaapp.data.remote.dto.CalendarDayDto
import com.drcmind.cleaapp.data.remote.dto.CalendarDto
import com.drcmind.cleaapp.domain.model.CalendarDay
import com.drcmind.cleaapp.domain.model.CalendarDayType
import kotlinx.serialization.decodeFromString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Mapping du calendrier (#11) : types tolérants et cache fidèle.
 */
class CalendarMapperTest {

    @Test
    fun `les types connus sont mappes sans perte`() {
        assertEquals(CalendarDayType.ACTUAL_PERIOD, CalendarDayType.fromWire("actual_period"))
        assertEquals(CalendarDayType.ACTUAL_LOGGED, CalendarDayType.fromWire("actual_logged"))
        assertEquals(CalendarDayType.PREDICTED_PERIOD, CalendarDayType.fromWire("predicted_period"))
        assertEquals(CalendarDayType.OVULATION, CalendarDayType.fromWire("ovulation"))
        assertEquals(CalendarDayType.FERTILE, CalendarDayType.fromWire("fertile"))
        assertEquals(CalendarDayType.NEUTRAL, CalendarDayType.fromWire("neutral"))
    }

    @Test
    fun `un type inconnu ne casse pas le decodage`() {
        assertEquals(CalendarDayType.NEUTRAL, CalendarDayType.fromWire("future_type"))
        assertEquals(CalendarDayType.NEUTRAL, CalendarDayType.fromWire(null))
    }

    @Test
    fun `un jour de flux reel conserve son flux et son identifiant de suivi`() {
        val dto = CalendarDayDto(
            date = "2026-08-02",
            type = "actual_period",
            source = "actual",
            period = true,
            flow = "MEDIUM",
            cycleId = "cycle-1",
            cycleDayId = "day-1"
        )

        val day = dto.toDomain()

        assertEquals(CalendarDayType.ACTUAL_PERIOD, day.type)
        assertTrue(day.isActualPeriod)
        assertTrue(day.isPeriod)
        assertFalse(day.isFertile)
        assertEquals("MEDIUM", day.flow)
        assertEquals("cycle-1", day.cycleId)
        assertEquals("day-1", day.cycleDayId)
    }

    @Test
    fun `un jour suivi sans saignement n est pas une periode`() {
        val day = CalendarDayDto(
            date = "2026-08-03",
            type = "actual_logged",
            period = false,
            flow = "NONE"
        ).toDomain()

        assertEquals(CalendarDayType.ACTUAL_LOGGED, day.type)
        assertFalse(day.isPeriod)
        assertFalse(day.isActualPeriod)
    }

    @Test
    fun `le cache aller retour preserve tous les drapeaux`() {
        val day = CalendarDay(
            date = "2026-08-11",
            type = CalendarDayType.OVULATION,
            source = "predicted",
            isPeriod = false,
            isFertile = true,
            isOvulation = true
        )

        val entity = day.toEntity(month = "2026-08", now = 42L)
        val restored = entity.toDomain()

        assertEquals("2026-08", entity.month)
        assertEquals(42L, entity.updatedAt)
        assertEquals(day, restored)
    }

    @Test
    fun `une date malformee est rattachee au mois fourni`() {
        val entity = CalendarDay(
            date = "inconnue",
            type = CalendarDayType.NEUTRAL
        ).toEntity(month = "2026-08")

        assertEquals("2026-08", entity.month)
        assertNull(entity.flow)
    }

    @Test
    fun `la reponse complete du calendrier est lisible`() {
        val json = """
            {
              "month": "2026-08",
              "months": 1,
              "days": [
                {"date":"2026-08-11","type":"ovulation","source":"predicted","period":false,"fertile":true,"ovulation":true,"cycle_id":null,"cycle_day_id":null,"flow":null},
                {"date":"2026-08-02","type":"actual_period","source":"actual","period":true,"fertile":false,"ovulation":false,"cycle_id":"c1","cycle_day_id":"d1","flow":"MEDIUM"}
              ],
              "predictions_used": {"average_cycle_length": 29, "predicted_period_start": "2026-08-26"}
            }
        """.trimIndent()

        val dto = NetworkJson.decodeFromString<CalendarDto>(json)

        assertEquals("2026-08", dto.month)
        assertEquals(2, dto.days.size)
        assertEquals("2026-08-11", dto.days.first().date)
        assertEquals("2026-08-26", dto.predictionsUsed?.predictedPeriodStart)
    }

    @Test
    fun `une entite inconnue relue ne devient pas une periode`() {
        val entity = CalendarDayEntity(
            date = "2026-08-15",
            month = "2026-08",
            type = "mystery",
            source = null,
            period = false,
            fertile = false,
            ovulation = false,
            cycleId = null,
            cycleDayId = null,
            flow = null,
            updatedAt = 1L
        )

        val day = entity.toDomain()

        assertEquals(CalendarDayType.NEUTRAL, day.type)
        assertFalse(day.isPeriod)
    }
}
