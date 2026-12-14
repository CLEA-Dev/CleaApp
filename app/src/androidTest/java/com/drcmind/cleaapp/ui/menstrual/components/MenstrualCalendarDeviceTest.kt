package com.drcmind.cleaapp.ui.menstrual.components

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.drcmind.cleaapp.domain.model.CalendarDay
import com.drcmind.cleaapp.domain.model.CalendarDayType
import com.drcmind.cleaapp.domain.model.CalendarMonth
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

/**
 * Preuves UI du calendrier (#11) :
 * - légende et catégories accessibles ;
 * - seuls les flux réels sont des règles ;
 * - sélection d'un jour et détail ;
 * - navigation mensuelle ;
 * - rendu avec une police agrandie.
 */
@RunWith(AndroidJUnit4::class)
class MenstrualCalendarDeviceTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val originalLocale = Locale.getDefault()

    @Before
    fun setUp() {
        Locale.setDefault(Locale.FRENCH)
    }

    @After
    fun tearDown() {
        Locale.setDefault(originalLocale)
    }

    private val days = listOf(
        day("2026-08-02", CalendarDayType.ACTUAL_PERIOD, flow = "MEDIUM"),
        day("2026-08-03", CalendarDayType.ACTUAL_LOGGED, flow = "NONE"),
        day("2026-08-06", CalendarDayType.FERTILE),
        day("2026-08-11", CalendarDayType.OVULATION),
        day("2026-08-25", CalendarDayType.PREDICTED_PERIOD)
    )

    private fun day(date: String, type: CalendarDayType, flow: String? = null) = CalendarDay(
        date = date,
        type = type,
        isPeriod = type == CalendarDayType.ACTUAL_PERIOD ||
            type == CalendarDayType.PREDICTED_PERIOD,
        isFertile = type == CalendarDayType.FERTILE || type == CalendarDayType.OVULATION,
        isOvulation = type == CalendarDayType.OVULATION,
        flow = flow
    )

    @Test
    fun laLegendeDistingueToutesLesCategories() {
        composeRule.setContent {
            MenstrualCalendar(
                month = "2026-08",
                days = days,
                selectedDate = null,
                onMonthChange = {},
                onDaySelected = {},
                today = "2026-08-15"
            )
        }

        composeRule.onNodeWithText("Règles constatées").assertIsDisplayed()
        composeRule.onNodeWithText("Règles prévues").assertIsDisplayed()
        composeRule.onNodeWithText("Fertile").assertIsDisplayed()
        composeRule.onNodeWithText("Ovulation").assertIsDisplayed()
    }

    @Test
    fun lesJoursDeFluxEtLesProjectionsSontDecritsSansCouleur() {
        composeRule.setContent {
            MenstrualCalendar(
                month = "2026-08",
                days = days,
                selectedDate = null,
                onMonthChange = {},
                onDaySelected = {},
                today = "2026-08-15"
            )
        }

        composeRule
            .onNodeWithContentDescription("règles constatées, flux moyen", substring = true)
            .assertIsDisplayed()
        composeRule
            .onNodeWithContentDescription("jour suivi, sans saignement", substring = true)
            .assertIsDisplayed()
        composeRule
            .onNodeWithContentDescription("règles prévues, estimation", substring = true)
            .assertIsDisplayed()
        composeRule
            .onNodeWithContentDescription("ovulation prévue, estimation", substring = true)
            .assertIsDisplayed()
        composeRule
            .onNodeWithContentDescription("jour fertile, estimation", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun unJourSansFluxNEstJamaisAnnonceCommeDesRegles() {
        composeRule.setContent {
            MenstrualCalendar(
                month = "2026-08",
                days = days,
                selectedDate = null,
                onMonthChange = {},
                onDaySelected = {},
                today = "2026-08-15"
            )
        }

        val logged = composeRule
            .onNodeWithContentDescription("Lundi 3 août 2026", substring = true)
        logged.assertIsDisplayed()
        composeRule
            .onNodeWithContentDescription("3 août 2026, jour suivi, sans saignement", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun selectionnerUnJourAfficheSonDetail() {
        var selected: String? by mutableStateOf(null)
        composeRule.setContent {
            MenstrualCalendar(
                month = "2026-08",
                days = days,
                selectedDate = selected,
                onMonthChange = {},
                onDaySelected = { selected = it },
                today = "2026-08-15"
            )
        }

        composeRule.onNodeWithText("Touchez un jour pour afficher son détail.").assertIsDisplayed()

        composeRule
            .onNodeWithContentDescription("règles constatées, flux moyen", substring = true)
            .performClick()
        composeRule.waitForIdle()

        assertEquals("2026-08-02", selected)
        composeRule.onNodeWithText("• Règles constatées").assertIsDisplayed()
        composeRule.onNodeWithText("Flux moyen", substring = true).assertIsDisplayed()
        composeRule
            .onNodeWithContentDescription("sélectionné", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun laNavigationMensuelleChangeLeMoisAffiche() {
        var month: String by mutableStateOf("2026-08")
        composeRule.setContent {
            MenstrualCalendar(
                month = month,
                days = if (month == "2026-08") days else emptyList(),
                selectedDate = null,
                onMonthChange = { month = it },
                onDaySelected = {},
                today = "2026-08-15"
            )
        }

        composeRule.onNodeWithText("Août 2026").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Mois suivant").performClick()
        composeRule.waitForIdle()

        assertEquals("2026-09", month)
        composeRule.onNodeWithText("Septembre 2026").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Mois précédent").performClick()
        composeRule.waitForIdle()
        assertEquals("2026-08", month)

        composeRule.onNodeWithContentDescription("Mois suivant").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Revenir à aujourd'hui").performClick()
        composeRule.waitForIdle()

        assertEquals(CalendarMonth.current(), month)
    }

    @Test
    fun leCalendrierResteLisibleAvecUnePoliceAgrandie() {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density.density, fontScale = 2f)
            ) {
                MenstrualCalendar(
                    month = "2026-08",
                    days = days,
                    selectedDate = "2026-08-02",
                    onMonthChange = {},
                    onDaySelected = {},
                    today = "2026-08-15"
                )
            }
        }

        composeRule.onNodeWithText("Règles constatées").assertIsDisplayed()
        composeRule
            .onNodeWithContentDescription("règles constatées, flux moyen", substring = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText("Flux moyen", substring = true).assertIsDisplayed()
    }
}
