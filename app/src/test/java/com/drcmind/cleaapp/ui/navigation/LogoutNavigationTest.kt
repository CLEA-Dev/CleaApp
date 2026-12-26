package com.drcmind.cleaapp.ui.navigation

import androidx.navigation3.runtime.NavKey
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Le logout doit aboutir à un unique écran de connexion, sans rejouer
 * Splash/Onboarding ni laisser d'écran authentifié dans la pile.
 */
class LogoutNavigationTest {

    @Test
    fun `depuis le profil la pile devient uniquement Login`() {
        val backStack = mutableListOf<NavKey>(
            AppDestination.Home,
            AppDestination.Profile
        )

        backStack.replaceWithLogin()

        assertEquals(listOf(AppDestination.Login), backStack)
    }

    @Test
    fun `un second evenement de deconnexion ne duplique pas Login`() {
        val backStack = mutableListOf<NavKey>(AppDestination.Login)

        backStack.replaceWithLogin()

        assertEquals(listOf(AppDestination.Login), backStack)
    }

    @Test
    fun `une pile residuelle de splash ou onboarding est remplacee par Login`() {
        val backStack = mutableListOf<NavKey>(
            AppDestination.Splash,
            AppDestination.Home,
            AppDestination.Profile
        )

        backStack.replaceWithLogin()

        assertEquals(listOf(AppDestination.Login), backStack)
    }
}
