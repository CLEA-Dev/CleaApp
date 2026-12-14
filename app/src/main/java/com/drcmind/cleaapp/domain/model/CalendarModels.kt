package com.drcmind.cleaapp.domain.model

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Nature d'une journée du calendrier (#11).
 *
 * Le back-end renvoie ces valeurs en texte (`GET /api/calendar`). Le mapping
 * est volontairement tolérant : une valeur inconnue devient [NEUTRAL] plutôt
 * que de faire échouer tout le mois.
 */
enum class CalendarDayType(val wireName: String) {
    ACTUAL_PERIOD("actual_period"),
    ACTUAL_LOGGED("actual_logged"),
    PREDICTED_PERIOD("predicted_period"),
    OVULATION("ovulation"),
    FERTILE("fertile"),
    NEUTRAL("neutral");

    companion object {
        fun fromWire(value: String?): CalendarDayType =
            entries.firstOrNull { it.wireName == value } ?: NEUTRAL
    }
}

/**
 * Journée affichable dans le calendrier.
 *
 * [isPeriod] ne doit être vrai que pour un saignement réel ou prévu : un jour
 * suivi sans flux reste [CalendarDayType.ACTUAL_LOGGED]. C'était le défaut de
 * l'ancien calendrier, qui marquait tous les jours saisis comme des règles.
 */
data class CalendarDay(
    val date: String,
    val type: CalendarDayType,
    val source: String? = null,
    val isPeriod: Boolean = false,
    val isFertile: Boolean = false,
    val isOvulation: Boolean = false,
    val cycleId: String? = null,
    val cycleDayId: String? = null,
    val flow: String? = null
) {
    val isActualPeriod: Boolean get() = type == CalendarDayType.ACTUAL_PERIOD
    val isPredictedPeriod: Boolean get() = type == CalendarDayType.PREDICTED_PERIOD
}

/**
 * Navigation mensuelle sans `java.time` (minSdk 24, pas de desugaring).
 * Les mois sont manipulés sous la forme `yyyy-MM`, exactement comme l'API.
 */
object CalendarMonth {

    const val PATTERN = "yyyy-MM"

    fun current(): String = format(Calendar.getInstance())

    fun normalize(value: String?): String =
        if (!value.isNullOrBlank() && isValid(value)) value else current()

    fun isValid(value: String): Boolean {
        if (value.length != 7 || value[4] != '-') return false
        return runCatching {
            val calendar = toCalendar(value)
            format(calendar) == value
        }.getOrDefault(false)
    }

    /** Décale un mois de [months] (négatif autorisé) en gérant les années. */
    fun shift(month: String, months: Int): String {
        val calendar = toCalendar(normalize(month))
        calendar.set(Calendar.DAY_OF_MONTH, 1)
        calendar.add(Calendar.MONTH, months)
        return format(calendar)
    }

    /** Libellé localisé, par exemple « août 2026 ». */
    fun label(month: String): String {
        val locale = Locale.getDefault()
        val calendar = toCalendar(normalize(month))
        val label = SimpleDateFormat("MMMM yyyy", locale).format(calendar.time)
        return label.replaceFirstChar { it.titlecase(locale) }
    }

    fun toCalendar(month: String): Calendar {
        val locale = Locale.US
        val parser = SimpleDateFormat(PATTERN, locale).apply { isLenient = false }
        val date: Date = parser.parse(month) ?: error("Mois invalide : $month")
        return Calendar.getInstance(locale).apply {
            time = date
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    fun today(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun format(calendar: Calendar): String =
        SimpleDateFormat(PATTERN, Locale.US).format(calendar.time)
}
