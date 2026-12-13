package com.drcmind.cleaapp.ui.auth.splash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drcmind.cleaapp.domain.model.SessionValidation
import com.drcmind.cleaapp.domain.repository.SessionStateProvider
import com.drcmind.cleaapp.domain.repository.SessionValidator
import com.drcmind.cleaapp.ui.navigation.AppDestination
import com.drcmind.cleaapp.ui.session.StartupSessionStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

/**
 * Décide de l'écran d'entrée (#13).
 *
 * La simple présence d'un jeton ne suffit plus : il est validé auprès du
 * serveur. Seul un 401 renvoie vers la connexion ; une panne réseau ou un
 * serveur indisponible laisse l'accès à l'accueil, avec un bandeau signalant
 * que les données n'ont pas pu être confirmées.
 */
class SplashViewModel(
    private val sessionState: SessionStateProvider,
    private val sessionValidator: SessionValidator,
    private val startupStatus: StartupSessionStatus
) : ViewModel() {

    private val _destination = MutableStateFlow<AppDestination?>(null)
    val destination: StateFlow<AppDestination?> = _destination.asStateFlow()

    init {
        viewModelScope.launch {
            // Délai de marque : le temps de charger les préférences locales.
            delay(SPLASH_DELAY_MS)

            val onboardingCompleted = sessionState.isOnboardingCompleted.firstOrNull() ?: false
            if (!onboardingCompleted) {
                _destination.value = AppDestination.Onboarding
                return@launch
            }

            val token = sessionState.authToken.firstOrNull()
            if (token.isNullOrBlank()) {
                _destination.value = AppDestination.Login
                return@launch
            }

            val validation = sessionValidator.validateSession()
            startupStatus.record(validation)

            _destination.value = when (validation) {
                // Jeton rejeté : la purge a eu lieu, retour à la connexion.
                SessionValidation.INVALID -> AppDestination.Login
                // Jeton accepté, ou serveur injoignable : accès local.
                SessionValidation.VALID,
                SessionValidation.NETWORK_ERROR,
                SessionValidation.SERVER_ERROR -> AppDestination.Home
            }
        }
    }

    companion object {
        const val SPLASH_DELAY_MS = 1500L
    }
}
