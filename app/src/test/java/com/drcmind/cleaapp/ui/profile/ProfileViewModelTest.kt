package com.drcmind.cleaapp.ui.profile

import com.drcmind.cleaapp.domain.model.AuthResult
import com.drcmind.cleaapp.domain.model.User
import com.drcmind.cleaapp.domain.repository.AuthRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Vérifie le parcours de déconnexion côté UI : confirmation explicite puis
 * purge, sans jamais appeler le repository avant validation (#15).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {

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
    fun `demander la deconnexion affiche la confirmation sans purger`() = runTest(dispatcher) {
        val repository = FakeAuthRepository()
        val viewModel = ProfileViewModel(repository)
        advanceUntilIdle()

        viewModel.requestLogout()

        assertTrue(viewModel.uiState.value.showLogoutConfirmation)
        assertFalse(repository.logoutCalled)
        assertFalse(viewModel.uiState.value.isLoggedOut)
    }

    @Test
    fun `annuler la confirmation ne deconnecte pas`() = runTest(dispatcher) {
        val repository = FakeAuthRepository()
        val viewModel = ProfileViewModel(repository)
        advanceUntilIdle()

        viewModel.requestLogout()
        viewModel.cancelLogout()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.showLogoutConfirmation)
        assertFalse(repository.logoutCalled)
        assertFalse(viewModel.uiState.value.isLoggedOut)
    }

    @Test
    fun `confirmer la deconnexion purge et ramene a la connexion`() = runTest(dispatcher) {
        val repository = FakeAuthRepository()
        val viewModel = ProfileViewModel(repository)
        advanceUntilIdle()

        viewModel.requestLogout()
        viewModel.confirmLogout()
        advanceUntilIdle()

        assertTrue(repository.logoutCalled)
        assertTrue(viewModel.uiState.value.isLoggedOut)
        assertFalse(viewModel.uiState.value.showLogoutConfirmation)
    }

    @Test
    fun `une erreur de deconnexion ne bloque pas le retour a la connexion`() = runTest(dispatcher) {
        val repository = FakeAuthRepository(throwOnLogout = true)
        val viewModel = ProfileViewModel(repository)
        advanceUntilIdle()

        viewModel.requestLogout()
        viewModel.confirmLogout()
        advanceUntilIdle()

        assertTrue(repository.logoutCalled)
        assertTrue(viewModel.uiState.value.isLoggedOut)
        assertFalse(viewModel.uiState.value.isUpdating)
    }
}

private class FakeAuthRepository(
    private val throwOnLogout: Boolean = false
) : AuthRepository {
    var logoutCalled = false
        private set

    override suspend fun login(email: String, password: String): AuthResult<Unit> =
        AuthResult.Success(Unit)

    override suspend fun register(
        name: String,
        email: String,
        password: String,
        passwordConfirmation: String
    ): AuthResult<Unit> = AuthResult.Success(Unit)

    override suspend fun logout(): AuthResult<Unit> {
        logoutCalled = true
        if (throwOnLogout) throw IllegalStateException("Réseau indisponible")
        return AuthResult.Success(Unit)
    }

    override suspend fun getUser(): AuthResult<User> =
        AuthResult.Success(User(name = "Ada", email = "ada@clea.com"))

    override suspend fun updateProfile(name: String, email: String): AuthResult<Unit> =
        AuthResult.Success(Unit)

    override suspend fun updatePassword(
        currentPassword: String,
        newPassword: String,
        newPasswordConfirmation: String
    ): AuthResult<Unit> = AuthResult.Success(Unit)

    override suspend fun isLoggedIn(): Boolean = false
}
