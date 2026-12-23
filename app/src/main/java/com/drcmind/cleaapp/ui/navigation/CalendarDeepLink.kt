package com.drcmind.cleaapp.ui.navigation

import android.net.Uri

/**
 * Deep links calendrier (#7).
 *
 * Schéma: clea://calendar?month=YYYY-MM
 * - mois absent ou invalide -> destination sûre (null = mois courant côté UI)
 * - mois valide -> normalisé
 */
object CalendarDeepLink {
    const val SCHEME = "clea"
    const val HOST_CALENDAR = "calendar"
    const val PARAM_MONTH = "month"

    fun parseMonth(uri: Uri?): String? = parseMonth(uri?.toString())

    @JvmName("parseMonthFromRaw")
    fun parseMonth(rawUri: String?): String? {
        if (rawUri.isNullOrBlank()) return null
        val parsed = runCatching { java.net.URI(rawUri) }.getOrNull() ?: return null
        if (parsed.scheme?.lowercase() != SCHEME) return null
        if (parsed.host?.lowercase() != HOST_CALENDAR) return null
        val path = parsed.path
        if (!path.isNullOrEmpty() && path != "/") return null
        val rawMonth = queryParam(parsed.rawQuery, PARAM_MONTH) ?: return null
        return rawMonth.trim()
            .takeIf { MONTH_REGEX.matches(it) }
            ?.let { normalizeMonth(it) }
    }

    private fun queryParam(rawQuery: String?, name: String): String? {
        if (rawQuery.isNullOrBlank()) return null
        return rawQuery.split('&')
            .firstNotNullOfOrNull { part ->
                val key = part.substringBefore('=', missingDelimiterValue = part)
                if (key != name) return@firstNotNullOfOrNull null
                val value = part.substringAfter('=', missingDelimiterValue = "")
                runCatching { java.net.URLDecoder.decode(value, Charsets.UTF_8.name()) }.getOrNull() ?: value
            }
    }

    private fun normalizeMonth(value: String): String {
        val year = value.substring(0, 4).toIntOrNull() ?: return value
        val month = value.substring(5, 7).toIntOrNull() ?: return value
        if (month !in 1..12) return value
        return "%04d-%02d".format(year, month)
    }

    private val MONTH_REGEX = Regex("""\d{4}-(0[1-9]|1[0-2])""")
}
