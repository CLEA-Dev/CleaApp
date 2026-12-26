package com.drcmind.cleaapp.ui.auth.onboarding

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Contenu statique des pages d'onboarding V1.
 *
 * Les illustrations sont des icônes vectorielles Compose (pas de XML drawable)
 * avec une description d'accessibilité propre à chaque page. Les badges de
 * confiance reprennent les libellés du cahier des charges UI (étape 1).
 */
data class OnboardingBadge(
    val text: String,
    val icon: ImageVector
)

data class OnboardingPage(
    val title: String,
    val description: String,
    val image: ImageVector,
    val imageContentDescription: String,
    val badges: List<OnboardingBadge> = emptyList()
)

val onboardingPages = listOf(
    OnboardingPage(
        title = "Suivi intuitif de votre bien-être",
        description = "Apprenez à connaître votre corps en toute sérénité. Sans jugement, juste vous et votre santé au quotidien.",
        image = Icons.Outlined.FavoriteBorder,
        imageContentDescription = "Illustration d'un suivi personnel de bien-être",
        badges = listOf(
            OnboardingBadge("100 % confidentiel", Icons.Outlined.Lock),
            OnboardingBadge("Expertes certifiées", Icons.Outlined.Verified)
        )
    ),
    OnboardingPage(
        title = "Une communauté bienveillante",
        description = "Échangez, partagez et soutenez-vous dans un espace sûr, positif et 100% privé, conçu spécialement pour vous.",
        image = Icons.Outlined.Groups,
        imageContentDescription = "Illustration d'une communauté bienveillante et solidaire"
    ),
    OnboardingPage(
        title = "Vos données, votre intimité",
        description = "Votre vie privée est notre priorité absolue. Vos données de santé sont cryptées avec les standards les plus stricts.",
        image = Icons.Outlined.Shield,
        imageContentDescription = "Illustration d'un bouclier symbolisant la protection des données"
    )
)
