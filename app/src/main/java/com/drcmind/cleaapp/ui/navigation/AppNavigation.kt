package com.drcmind.cleaapp.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import com.drcmind.cleaapp.data.remote.auth.AuthSessionManager
import com.drcmind.cleaapp.ui.auth.login.LoginScreen
import com.drcmind.cleaapp.ui.auth.login.SignInScreen
import com.drcmind.cleaapp.ui.auth.onboarding.OnboardingScreen
import com.drcmind.cleaapp.ui.auth.splash.SplashScreen
import com.drcmind.cleaapp.ui.home.MainScreen
import com.drcmind.cleaapp.ui.profile.ProfileScreen
import kotlinx.coroutines.flow.StateFlow
import org.koin.compose.koinInject

@Composable
fun AppNavigation(
    calendarDeepLinkMonth: StateFlow<String?>? = null,
    onCalendarDeepLinkConsumed: () -> Unit = {}
) {
    val backStack = remember { mutableStateListOf<AppDestination>(AppDestination.Splash) }
    val sessionManager: AuthSessionManager = koinInject()
    var pendingCalendarMonth by remember { mutableStateOf<String?>(null) }

    // 401 sur un appel authentifié : retour à la connexion, sans boucle.
    LaunchedEffect(sessionManager) {
        sessionManager.unauthorized.collect {
            pendingCalendarMonth = null
            backStack.clear()
            backStack.add(AppDestination.Login)
        }
    }

    LaunchedEffect(calendarDeepLinkMonth) {
        calendarDeepLinkMonth?.collect { month ->
            if (month == null) return@collect
            // Stocke le mois demandé; appliqué quand l'espace connecté (Home) est affiché.
            // Lien invalide/absent => null (géré par CalendarDeepLink.parseMonth).
            pendingCalendarMonth = month
            onCalendarDeepLinkConsumed()

            // Destination sûre : si déjà connecté, ouvrir l'accueil/calendrier.
            when (backStack.lastOrNull()) {
                is AppDestination.Home -> Unit
                is AppDestination.Profile -> backStack.removeLast()
                else -> Unit // Splash/Login/Onboarding: pas de contournement d'auth.
            }
        }
    }

    NavDisplay(
        backStack = backStack,
    ) { destination ->
        when (destination) {
            is AppDestination.Splash -> NavEntry(destination) {
                SplashScreen(
                    onNavigate = { dest ->
                        backStack.clear()
                        backStack.add(dest)
                    }
                )
            }
            is AppDestination.Onboarding -> NavEntry(destination) {
                OnboardingScreen(
                    onFinish = {
                        backStack.clear()
                        backStack.add(AppDestination.Login)
                    }
                )
            }
            is AppDestination.Login -> NavEntry(destination) {
                LoginScreen(
                    onLoginSuccess = {
                        backStack.clear()
                        backStack.add(AppDestination.Home)
                    },
                    onSignInNavigation = {
                        backStack.add(AppDestination.SignIn)
                    }
                )
            }
            is AppDestination.SignIn -> NavEntry(destination) {
                SignInScreen(
                    onBackToLogin = {
                        backStack.removeLast()
                    }
                )
            }
            is AppDestination.Home -> NavEntry(destination) {
                MainScreen(
                    onNavigateToProfile = {
                        backStack.add(AppDestination.Profile)
                    },
                    pendingCalendarMonth = pendingCalendarMonth,
                    onCalendarMonthConsumed = { pendingCalendarMonth = null }
                )
            }
            is AppDestination.Profile -> NavEntry(destination) {
                ProfileScreen(
                    onLogoutSuccess = {
                        pendingCalendarMonth = null
                        backStack.clear()
                        backStack.add(AppDestination.Login)
                    },
                    onBack = {
                        backStack.removeLast()
                    }
                )
            }
        }
    }
}


