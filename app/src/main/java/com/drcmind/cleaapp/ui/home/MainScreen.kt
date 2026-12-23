package com.drcmind.cleaapp.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.drcmind.cleaapp.ui.components.SessionFreshnessBanner
import com.drcmind.cleaapp.ui.content.ArticleDetailScreen
import com.drcmind.cleaapp.ui.content.ContentLibraryScreen
import com.drcmind.cleaapp.ui.menstrual.MenstrualDashboardScreen
import com.drcmind.cleaapp.ui.session.StartupSessionStatus
import org.koin.compose.koinInject

/**
 * Navigation V1 uniquement. Les onglets V2+ (Leadership, Tempo, Marché) ont
 * été retirés : aucune action presented comme fonctionnelle sans écran réel.
 */
enum class MainDestination(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Accueil("Accueil", Icons.Default.Home),
    Guides("Guides", Icons.AutoMirrored.Filled.MenuBook),
    Planning("Planning", Icons.Default.CalendarMonth)
}

@Composable
fun MainScreen(
    onNavigateToProfile: () -> Unit,
    pendingCalendarMonth: String? = null,
    onCalendarMonthConsumed: () -> Unit = {}
) {
    var currentDestination by remember { mutableStateOf(MainDestination.Accueil) }
    var selectedArticleSlug by remember { mutableStateOf<String?>(null) }
    val startupStatus: StartupSessionStatus = koinInject()
    val sessionStatus by startupStatus.status.collectAsState()

    BackHandler(enabled = selectedArticleSlug != null) {
        selectedArticleSlug = null
    }
    BackHandler(enabled = selectedArticleSlug == null && currentDestination != MainDestination.Accueil) {
        currentDestination = MainDestination.Accueil
    }

    NavigationSuiteScaffold(
        navigationSuiteItems = {
            MainDestination.entries.forEach { destination ->
                item(
                    selected = currentDestination == destination,
                    onClick = { currentDestination = destination },
                    icon = { Icon(destination.icon, contentDescription = destination.label) },
                    label = { Text(destination.label) }
                )
            }
            // Le compte ouvre l'écran de profil existant (déconnexion réelle).
            item(
                selected = false,
                onClick = onNavigateToProfile,
                icon = { Icon(Icons.Default.Person, contentDescription = "Compte") },
                label = { Text("Compte") }
            )
        }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Jeton non confirmé au démarrage (hors ligne / serveur en erreur).
            sessionStatus?.let { SessionFreshnessBanner(status = it) }

            Box(modifier = Modifier.weight(1f)) {
                val openedArticle = selectedArticleSlug
                if (openedArticle != null) {
                    ArticleDetailScreen(
                        slug = openedArticle,
                        onBack = { selectedArticleSlug = null }
                    )
                } else {
                    when (currentDestination) {
                        MainDestination.Accueil -> MenstrualDashboardScreen(
                            onNavigateToProfile = onNavigateToProfile,
                            onNavigateToGuides = { currentDestination = MainDestination.Guides },
                            onNavigateToPlanning = { currentDestination = MainDestination.Planning },
                            onNavigateToAccount = onNavigateToProfile,
                            requestedCalendarMonth = pendingCalendarMonth,
                            onRequestedCalendarMonthConsumed = onCalendarMonthConsumed
                        )

                        MainDestination.Guides -> ContentLibraryScreen(
                            title = "Guides",
                            category = null,
                            onArticleClick = { selectedArticleSlug = it },
                            onBack = { currentDestination = MainDestination.Accueil }
                        )

                        MainDestination.Planning -> ContentLibraryScreen(
                            title = "Planning familial",
                            category = "planning-familial",
                            onArticleClick = { selectedArticleSlug = it },
                            onBack = { currentDestination = MainDestination.Accueil }
                        )
                    }
                }
            }
        }
    }
}
