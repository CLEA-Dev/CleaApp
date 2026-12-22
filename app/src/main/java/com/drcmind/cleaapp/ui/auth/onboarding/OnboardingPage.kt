package com.drcmind.cleaapp.ui.auth.onboarding

import androidx.annotation.DrawableRes
import com.drcmind.cleaapp.R

/**
 * Contenu statique des pages d'onboarding V1.
 *
 * Les illustrations sont des ressources vectorielles locales (légères, offline)
 * avec une description d'accessibilité propre à chaque page.
 */
data class OnboardingPage(
    val title: String,
    val description: String,
    @param:DrawableRes val imageRes: Int,
    val imageContentDescription: String
)

val onboardingPages = listOf(
    OnboardingPage(
        title = "Suivi intuitif de votre bien-être",
        description = "Apprenez à connaître votre corps en toute sérénité. Sans jugement, juste vous et votre santé au quotidien.",
        imageRes = R.drawable.onboarding_wellbeing,
        imageContentDescription = "Illustration d'un suivi personnel de bien-être"
    ),
    OnboardingPage(
        title = "Une communauté bienveillante",
        description = "Échangez, partagez et soutenez-vous dans un espace sûr, positif et 100% privé, conçu spécialement pour vous.",
        imageRes = R.drawable.onboarding_community,
        imageContentDescription = "Illustration d'une communauté bienveillante et solidaire"
    ),
    OnboardingPage(
        title = "Vos données, votre intimité",
        description = "Votre vie privée est notre priorité absolue. Vos données de santé sont cryptées avec les standards les plus stricts.",
        imageRes = R.drawable.onboarding_privacy,
        imageContentDescription = "Illustration d'un bouclier symbolisant la protection des données"
    )
)
