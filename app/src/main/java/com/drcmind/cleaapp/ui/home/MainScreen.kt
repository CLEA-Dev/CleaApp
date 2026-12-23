package com.drcmind.cleaapp.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.drcmind.cleaapp.ui.components.SessionFreshnessBanner
import com.drcmind.cleaapp.ui.content.ArticleDetailScreen
import com.drcmind.cleaapp.ui.content.ContentLibraryScreen
import com.drcmind.cleaapp.ui.menstrual.MenstrualDashboardScreen
import com.drcmind.cleaapp.ui.session.StartupSessionStatus
import org.koin.compose.koinInject

/**
 * Navigation V1 uniquement. Les onglets V2+ (Leadership, Tempo, Marché) ont
 * été retirés : aucune action présentée comme fonctionnelle sans écran réel.
 * Le compte est accessible depuis l'avatar de la barre supérieure.
 */
enum class MainDestination(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    Accueil("Accueil", Icons.Filled.Home, Icons.Outlined.Home),
    Guides("Guides", Icons.AutoMirrored.Filled.MenuBook, Icons.AutoMirrored.Outlined.MenuBook),
    Planning("Planning", Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth)
}

@Composable
fun MainScreen(
    onNavigateToProfile: () -> Unit
) {
    var currentDestination by rememberSaveable { mutableStateOf(MainDestination.Accueil) }
    var selectedArticleSlug by rememberSaveable { mutableStateOf<String?>(null) }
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
                val isSelected = currentDestination == destination && selectedArticleSlug == null
                item(
                    selected = isSelected,
                    onClick = {
                        selectedArticleSlug = null
                        currentDestination = destination
                    },
                    icon = {
                        Icon(
                            imageVector = if (isSelected) {
                                destination.selectedIcon
                            } else {
                                destination.unselectedIcon
                            },
                            contentDescription = destination.label
                        )
                    },
                    label = { Text(destination.label) }
                )
            }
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
                            onNavigateToAccount = onNavigateToProfile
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
