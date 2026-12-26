package com.drcmind.cleaapp.ui.auth.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Vérifie les badges de confiance Material 3 affichés à l'étape 1 de l'onboarding. */
class OnboardingPagesTest {

    @Test
    fun `etape 1 affiche les badges de confidentialite et de certification`() {
        val firstPage = onboardingPages.first()

        assertEquals(
            listOf("100 % confidentiel", "Expertes certifiées"),
            firstPage.badges.map { it.text }
        )
    }

    @Test
    fun `onboarding reste en trois etapes avec illustrations Compose`() {
        assertEquals(3, onboardingPages.size)
        assertEquals(
            onboardingPages.map { it.title }.toSet().size,
            onboardingPages.size
        )
        onboardingPages.forEach { page ->
            assertTrue(page.image.name.isNotEmpty())
            assertTrue(page.imageContentDescription.isNotEmpty())
        }
    }
}
