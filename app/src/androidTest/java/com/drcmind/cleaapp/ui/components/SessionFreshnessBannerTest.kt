package com.drcmind.cleaapp.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.drcmind.cleaapp.domain.model.SessionValidation
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Preuve UI (#13) : quand la session n'a pas pu être confirmée au démarrage,
 * l'accueil affiche un avertissement explicite ; une session valide n'affiche
 * rien.
 */
@RunWith(AndroidJUnit4::class)
class SessionFreshnessBannerTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun panneReseauAfficheUnAvertissement() {
        composeRule.setContent {
            SessionFreshnessBanner(status = SessionValidation.NETWORK_ERROR)
        }

        composeRule
            .onNodeWithText("Hors ligne", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun erreurServeurAfficheUnAvertissement() {
        composeRule.setContent {
            SessionFreshnessBanner(status = SessionValidation.SERVER_ERROR)
        }

        composeRule
            .onNodeWithText("Serveur indisponible", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun sessionValideNAfficheRien() {
        composeRule.setContent {
            SessionFreshnessBanner(status = SessionValidation.VALID)
        }

        composeRule
            .onNodeWithText("session non vérifiée", substring = true, ignoreCase = true)
            .assertDoesNotExist()
    }
}
