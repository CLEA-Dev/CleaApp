package com.drcmind.cleaapp.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import androidx.navigation3.runtime.NavEntry
import com.drcmind.cleaapp.data.remote.auth.AuthSessionManager
import com.drcmind.cleaapp.ui.auth.login.LoginScreen
import com.drcmind.cleaapp.ui.auth.login.SignInScreen
import com.drcmind.cleaapp.ui.auth.onboarding.OnboardingScreen
import com.drcmind.cleaapp.ui.auth.splash.SplashScreen
import com.drcmind.cleaapp.ui.home.MainScreen
import com.drcmind.cleaapp.ui.profile.ProfileScreen
import org.koin.compose.koinInject

@Composable
fun AppNavigation() {
    // Sauvegardé à travers les changements de configuration et la mort du
    // processus : après une déconnexion, un redémarrage ne doit jamais rejouer
    // Splash puis l'onboarding au lieu du Login.
    val backStack = rememberNavBackStack(AppDestination.Splash)
    val sessionManager: AuthSessionManager = koinInject()

    // 401 sur un appel authentifié : retour à la connexion, sans boucle.
    LaunchedEffect(sessionManager) {
        sessionManager.unauthorized.collect {
            backStack.replaceWithLogin()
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
                    onFinish = { backStack.replaceWithLogin() }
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
                        if (backStack.isNotEmpty()) backStack.removeAt(backStack.lastIndex)
                    }
                )
            }
            is AppDestination.Home -> NavEntry(destination) {
                MainScreen(
                    onNavigateToProfile = {
                        backStack.add(AppDestination.Profile)
                    }
                )
            }
            is AppDestination.Profile -> NavEntry(destination) {
                ProfileScreen(
                    onLogoutSuccess = { backStack.replaceWithLogin() },
                    onBack = {
                        if (backStack.isNotEmpty()) backStack.removeAt(backStack.lastIndex)
                    }
                )
            }
            else -> NavEntry(destination) {
                LaunchedEffect(Unit) { backStack.replaceWithLogin() }
                Text("Écran inconnu")
            }
        }
    }
}

/**
 * Ramène exactement sur l'écran de connexion, une seule fois : déconnexion
 * explicite et 401 peuvent arriver en parallèle et ne doivent ni dupliquer
 * Login dans la pile ni laisser le profil accessible avec le bouton Retour.
 */
internal fun MutableList<NavKey>.replaceWithLogin() {
    if (size == 1 && first() == AppDestination.Login) return
    clear()
    add(AppDestination.Login)
}
