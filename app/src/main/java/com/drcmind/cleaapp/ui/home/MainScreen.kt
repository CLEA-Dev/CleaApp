package com.drcmind.cleaapp.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.drcmind.cleaapp.ui.components.SessionFreshnessBanner
import com.drcmind.cleaapp.ui.menstrual.MenstrualDashboardScreen
import com.drcmind.cleaapp.ui.session.StartupSessionStatus
import org.koin.compose.koinInject

enum class MainDestination(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Cycle("Cycle", Icons.Default.CalendarMonth),
    Leadership("Leadership", Icons.Default.Insights),
    Tempo("Tempo", Icons.Default.QueryStats),
    Marche("Marché", Icons.Default.ShoppingCart)
}

@Composable
fun MainScreen(
    onNavigateToProfile: () -> Unit
) {
    var currentDestination by remember { mutableStateOf(MainDestination.Cycle) }
    val startupStatus: StartupSessionStatus = koinInject()
    val sessionStatus by startupStatus.status.collectAsState()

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
        }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Jeton non confirmé au démarrage (hors ligne / serveur en erreur).
            sessionStatus?.let { SessionFreshnessBanner(status = it) }

            Box(modifier = Modifier.weight(1f)) {
                when (currentDestination) {
                    MainDestination.Cycle -> MenstrualDashboardScreen(onNavigateToProfile = onNavigateToProfile)
                    else -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Écran ${currentDestination.label} en cours de développement")
                        }
                    }
                }
            }
        }
    }
}
