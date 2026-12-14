package com.drcmind.cleaapp.ui.menstrual.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Preuve UI (#31) : la prédiction affiche sa fiabilité et ses limites, et le
 * calcul hors ligne est identifié sans ambiguïté.
 */
@RunWith(AndroidJUnit4::class)
class PredictionBannerTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun unePredictionHorsLigneAfficheSaFiabiliteEtSesLimites() {
        composeRule.setContent {
            PredictionBanner(
                text = "Prochaines règles le 2026-08-26",
                subText = "Fenêtre fertile du 2026-08-07 au 2026-08-13",
                confidence = 61.4f,
                note = "Estimation basée sur 4 cycles · 1 cycle atypique écarté · calcul hors ligne",
                isOffline = true
            )
        }

        composeRule.onNodeWithText("Prochaines règles le 2026-08-26").assertIsDisplayed()
        composeRule.onNodeWithText("Fenêtre fertile", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Fiabilité", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("fiabilité", substring = true, ignoreCase = true).assertIsDisplayed()
        composeRule.onNodeWithText("1 cycle atypique écarté", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("calcul hors ligne", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Hors ligne").assertIsDisplayed()
    }

    @Test
    fun unePredictionSynchroniseeNePortePasLeBadgeHorsLigne() {
        composeRule.setContent {
            PredictionBanner(
                text = "Prochaines règles le 2026-08-26",
                subText = "Fenêtre fertile identifiée",
                confidence = 83.5f,
                note = "Estimation basée sur 6 cycles"
            )
        }

        composeRule.onNodeWithText("Hors ligne").assertDoesNotExist()
        composeRule.onNodeWithText("Estimation basée sur 6 cycles").assertIsDisplayed()
    }
}
