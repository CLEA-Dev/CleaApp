package com.drcmind.cleaapp.ui.auth.splash

import com.drcmind.cleaapp.domain.model.SessionValidation
import com.drcmind.cleaapp.domain.repository.SessionStateProvider
import com.drcmind.cleaapp.domain.repository.SessionValidator
import com.drcmind.cleaapp.ui.navigation.AppDestination
import com.drcmind.cleaapp.ui.session.StartupSessionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/**
 * Preuves du parcours de démarrage (#13) :
 * - sans onboarding ni jeton, aucun appel réseau ;
 * - jeton valide → accueil ;
 * - 401 → connexion (session purgée par le validateur) ;
 * - panne réseau / serveur → accueil avec bandeau, pas de déconnexion.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SplashViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `onboarding incomplet va vers onboarding sans valider le jeton`() = runTest(dispatcher) {
        val validator = FakeValidator(SessionValidation.VALID)
        val status = StartupSessionStatus()
        val viewModel = SplashViewModel(
            sessionState = FakeSessionState(onboardingCompleted = false, token = "1|token"),
            sessionValidator = validator,
            startupStatus = status
        )

        advanceUntilIdle()

        assertEquals(AppDestination.Onboarding, viewModel.destination.value)
        assertEquals(0, validator.calls)
        assertNull(status.status.value)
    }

    @Test
    fun `absence de jeton va vers la connexion sans appel reseau`() = runTest(dispatcher) {
        val validator = FakeValidator(SessionValidation.VALID)
        val viewModel = SplashViewModel(
            sessionState = FakeSessionState(onboardingCompleted = true, token = null),
            sessionValidator = validator,
            startupStatus = StartupSessionStatus()
        )

        advanceUntilIdle()

        assertEquals(AppDestination.Login, viewModel.destination.value)
        assertEquals(0, validator.calls)
    }

    @Test
    fun `jeton valide ouvre l accueil`() = runTest(dispatcher) {
        val validator = FakeValidator(SessionValidation.VALID)
        val status = StartupSessionStatus()
        val viewModel = SplashViewModel(
            sessionState = FakeSessionState(onboardingCompleted = true, token = "1|token"),
            sessionValidator = validator,
            startupStatus = status
        )

        advanceUntilIdle()

        assertEquals(1, validator.calls)
        assertEquals(AppDestination.Home, viewModel.destination.value)
        assertNull(status.status.value)
    }

    @Test
    fun `401 renvoie vers la connexion`() = runTest(dispatcher) {
        val validator = FakeValidator(SessionValidation.INVALID)
        val viewModel = SplashViewModel(
            sessionState = FakeSessionState(onboardingCompleted = true, token = "1|token"),
            sessionValidator = validator,
            startupStatus = StartupSessionStatus()
        )

        advanceUntilIdle()

        assertEquals(AppDestination.Login, viewModel.destination.value)
    }

    @Test
    fun `panne reseau ouvre l accueil avec un bandeau`() = runTest(dispatcher) {
        val status = StartupSessionStatus()
        val viewModel = SplashViewModel(
            sessionState = FakeSessionState(onboardingCompleted = true, token = "1|token"),
            sessionValidator = FakeValidator(SessionValidation.NETWORK_ERROR),
            startupStatus = status
        )

        advanceUntilIdle()

        assertEquals(AppDestination.Home, viewModel.destination.value)
        assertEquals(SessionValidation.NETWORK_ERROR, status.status.value)
    }

    @Test
    fun `erreur serveur ouvre l accueil avec un bandeau`() = runTest(dispatcher) {
        val status = StartupSessionStatus()
        val viewModel = SplashViewModel(
            sessionState = FakeSessionState(onboardingCompleted = true, token = "1|token"),
            sessionValidator = FakeValidator(SessionValidation.SERVER_ERROR),
            startupStatus = status
        )

        advanceUntilIdle()

        assertEquals(AppDestination.Home, viewModel.destination.value)
        assertEquals(SessionValidation.SERVER_ERROR, status.status.value)
    }
}

private class FakeSessionState(
    private val onboardingCompleted: Boolean,
    private val token: String?
) : SessionStateProvider {
    override val authToken: Flow<String?> = flowOf(token)
    override val isOnboardingCompleted: Flow<Boolean> = flowOf(onboardingCompleted)
}

private class FakeValidator(
    private val result: SessionValidation
) : SessionValidator {
    var calls = 0
        private set

    override suspend fun validateSession(): SessionValidation {
        calls++
        return result
    }
}
