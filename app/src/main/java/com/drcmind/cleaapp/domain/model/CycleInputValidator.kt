package com.drcmind.cleaapp.domain.model

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Résultat d'une validation de saisie, sans exception ni valeur par défaut
 * silencieuse (#32). Les messages sont directement affichables par l'UI.
 */
sealed class CycleInputResult<out T> {
    data class Valid<T>(val value: T) : CycleInputResult<T>()
    data class Invalid(val message: String) : CycleInputResult<Nothing>()
}

/**
 * Validation des dates et durées d'un cycle, alignée sur les contraintes de
 * `MENSTRUAL_CYCLES.md` (§1.2, §1.4, §1.6) :
 * - date `yyyy-MM-dd` stricte, jamais dans le futur ;
 * - `end_date` postérieure à `start_date` ;
 * - `cycle_length` 1..100, `period_length` 1..30 ;
 * - écart maximal de 3 jours avec la durée dérivée à la clôture.
 *
 * Aucune dépendance Android : utilisable en tests JVM et dans le repository.
 */
object CycleInputValidator {
    const val MIN_CYCLE_LENGTH = 1
    const val MAX_CYCLE_LENGTH = 100
    const val MIN_PERIOD_LENGTH = 1
    const val MAX_PERIOD_LENGTH = 30
    const val MAX_DURATION_DELTA = 3
    const val MIN_YEAR = 1900

    fun validateStartDate(raw: String, today: String): CycleInputResult<String> {
        val date = parseDate(raw)
            ?: return CycleInputResult.Invalid("Saisissez une date au format AAAA-MM-JJ.")
        if (raw.trim() < MIN_DATE) {
            return CycleInputResult.Invalid("La date de début ne peut pas être antérieure à $MIN_DATE.")
        }
        val todayDate = parseDate(today)
        if (todayDate != null && date > todayDate) {
            return CycleInputResult.Invalid("La date de début ne peut pas être dans le futur.")
        }
        return CycleInputResult.Valid(raw.trim())
    }

    fun validateEndDate(
        raw: String,
        startDate: String,
        today: String
    ): CycleInputResult<String> {
        val date = parseDate(raw)
            ?: return CycleInputResult.Invalid("Saisissez une date au format AAAA-MM-JJ.")
        val start = parseDate(startDate)
            ?: return CycleInputResult.Invalid("La date de début du cycle est invalide.")
        if (date <= start) {
            return CycleInputResult.Invalid("La date de fin doit être postérieure à la date de début.")
        }
        val todayDate = parseDate(today)
        if (todayDate != null && date > todayDate) {
            return CycleInputResult.Invalid("La date de fin ne peut pas être dans le futur.")
        }
        return CycleInputResult.Valid(raw.trim())
    }

    /** Date d'une journée saisie : format strict et jamais dans le futur. */
    fun validateDayDate(raw: String, today: String): CycleInputResult<String> {
        val date = parseDate(raw)
            ?: return CycleInputResult.Invalid("Saisissez une date au format AAAA-MM-JJ.")
        if (raw.trim() < MIN_DATE) {
            return CycleInputResult.Invalid("La date ne peut pas être antérieure à $MIN_DATE.")
        }
        val todayDate = parseDate(today)
        if (todayDate != null && date > todayDate) {
            return CycleInputResult.Invalid("La date ne peut pas être dans le futur.")
        }
        return CycleInputResult.Valid(raw.trim())
    }

    fun validateCycleLength(
        raw: String?,
        derived: Int
    ): CycleInputResult<Int> = validateDuration(
        raw = raw,
        derived = derived,
        min = MIN_CYCLE_LENGTH,
        max = MAX_CYCLE_LENGTH,
        label = "du cycle"
    )

    fun validatePeriodLength(
        raw: String?,
        derived: Int
    ): CycleInputResult<Int> = validateDuration(
        raw = raw,
        derived = derived,
        min = MIN_PERIOD_LENGTH,
        max = MAX_PERIOD_LENGTH,
        label = "des règles"
    )

    /** Plage simple pour une édition hors clôture (PUT `/api/cycles/{id}`). */
    fun validateCycleLengthRange(value: Int): CycleInputResult<Int> =
        validateRange(value, MIN_CYCLE_LENGTH, MAX_CYCLE_LENGTH, "du cycle")

    fun validatePeriodLengthRange(value: Int): CycleInputResult<Int> =
        validateRange(value, MIN_PERIOD_LENGTH, MAX_PERIOD_LENGTH, "des règles")

    /** Nombre de jours du cycle, début et fin inclus. */
    fun deriveCycleLength(startDate: String, endDate: String): Int? {
        val start = parseDate(startDate) ?: return null
        val end = parseDate(endDate) ?: return null
        if (end <= start) return null
        val diff = (end.time - start.time) / MILLIS_PER_DAY
        return (diff + 1).toInt().takeIf { it in MIN_CYCLE_LENGTH..MAX_CYCLE_LENGTH }
    }

    /** Nombre de jours avec saignement réel (`flow != NONE`), comme le back-end. */
    fun derivePeriodLength(days: List<CycleDay>): Int =
        days.count { it.flow.isNotBlank() && it.flow != "NONE" }

    private fun validateDuration(
        raw: String?,
        derived: Int,
        min: Int,
        max: Int,
        label: String
    ): CycleInputResult<Int> {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) {
            if (derived < min) {
                return CycleInputResult.Invalid(
                    "Indiquez la durée $label (aucune valeur calculée disponible)."
                )
            }
            return CycleInputResult.Valid(derived)
        }
        val value = trimmed.toIntOrNull()
            ?: return CycleInputResult.Invalid("Saisissez un nombre entier pour la durée $label.")
        val range = validateRange(value, min, max, label)
        if (range is CycleInputResult.Invalid) return range
        if (derived >= min && kotlin.math.abs(value - derived) > MAX_DURATION_DELTA) {
            return CycleInputResult.Invalid(
                "La durée $label diffère de plus de $MAX_DURATION_DELTA jours de la durée calculée ($derived j)."
            )
        }
        return CycleInputResult.Valid(value)
    }

    private fun validateRange(
        value: Int,
        min: Int,
        max: Int,
        label: String
    ): CycleInputResult<Int> =
        if (value in min..max) {
            CycleInputResult.Valid(value)
        } else {
            CycleInputResult.Invalid("La durée $label doit être comprise entre $min et $max jours.")
        }

    /** Parse strict `yyyy-MM-dd` en UTC (minSdk 24, sans `java.time`). */
    private fun parseDate(value: String): java.util.Date? {
        val trimmed = value.trim()
        if (trimmed.length != 10) return null
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            isLenient = false
            timeZone = UTC
        }
        val date = runCatching { parser.parse(trimmed) }.getOrNull() ?: return null
        return date.takeIf { SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = UTC }.format(it) == trimmed }
    }

    private val UTC: TimeZone = TimeZone.getTimeZone("UTC")
    private const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000
    private const val MIN_DATE = "$MIN_YEAR-01-01"
}
