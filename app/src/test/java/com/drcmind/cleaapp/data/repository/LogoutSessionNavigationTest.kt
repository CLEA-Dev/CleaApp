package com.drcmind.cleaapp.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.drcmind.cleaapp.data.local.datastore.AuthDataStore
import com.drcmind.cleaapp.data.local.session.SessionCookieStorage
import com.drcmind.cleaapp.data.local.session.SessionPurger
import com.drcmind.cleaapp.data.remote.api.AuthApi
import com.drcmind.cleaapp.data.remote.auth.AuthSessionManager
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/**
 * Le retour à l'écran de connexion est piloté par la couche session, même
 * quand l'appel réseau `/api/logout` échoue ou que l'écran Profil disparaît.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LogoutSessionNavigationTest {

    @Test
    fun `logout emet la fin de session et marque l onboarding termine`() = runTest(UnconfinedTestDispatcher()) {
        val harness = Harness(logoutOutcome = LogoutOutcome.SUCCESS)
        val sessionEnded = async { harness.sessionManager.unauthorized.first() }

        harness.repository.logout()

        sessionEnded.await()
        assertTrue(harness.dataStore.isOnboardingCompleted.first())
    }

    @Test
    fun `logout emet la fin de session meme si le serveur repond 401`() = runTest(UnconfinedTestDispatcher()) {
        val harness = Harness(logoutOutcome = LogoutOutcome.UNAUTHORIZED)
        val sessionEnded = async { harness.sessionManager.unauthorized.first() }

        harness.repository.logout()

        sessionEnded.await()
        assertTrue(harness.dataStore.isOnboardingCompleted.first())
    }

    @Test
    fun `logout emet la fin de session meme si le reseau est indisponible`() = runTest(UnconfinedTestDispatcher()) {
        val harness = Harness(logoutOutcome = LogoutOutcome.NETWORK_ERROR)
        val sessionEnded = async { harness.sessionManager.unauthorized.first() }

        harness.repository.logout()

        sessionEnded.await()
        assertTrue(harness.dataStore.isOnboardingCompleted.first())
    }

    @Test
    fun `un 401 apres purge locale ramene quand meme au Login`() = runTest(UnconfinedTestDispatcher()) {
        val harness = Harness(logoutOutcome = LogoutOutcome.SUCCESS)
        // Simule un logout déjà effectué localement (jeton absent) mais une
        // navigation manquée : les 401 suivants doivent encore ramener au Login.
        harness.dataStore.clearSession()
        val sessionEnded = async { harness.sessionManager.unauthorized.first() }

        harness.sessionManager.onUnauthorized()

        sessionEnded.await()
    }

    private enum class LogoutOutcome { SUCCESS, UNAUTHORIZED, NETWORK_ERROR }

    private class Harness(logoutOutcome: LogoutOutcome) {
        val dataStore = AuthDataStore(InMemoryPreferencesDataStore())
        val purger = SessionPurger(
            dao = FakeMenstrualDao(),
            authDataStore = dataStore,
            cookiesStorage = SessionCookieStorage()
        )
        val sessionManager = AuthSessionManager(dataStore, purger)
        val repository = AuthRepositoryImpl(
            api = AuthApi(
                client = HttpClient(MockEngine { request ->
                    when (logoutOutcome) {
                        LogoutOutcome.NETWORK_ERROR -> throw IOException("Réseau indisponible")
                        LogoutOutcome.UNAUTHORIZED -> respond(
                            content = """{"message":"Unauthenticated."}""",
                            status = HttpStatusCode.Unauthorized,
                            headers = headersOf("Content-Type", "application/json")
                        )
                        LogoutOutcome.SUCCESS -> respond(
                            content = """{"message":"Logged out"}""",
                            status = HttpStatusCode.OK,
                            headers = headersOf("Content-Type", "application/json")
                        )
                    }
                }),
                baseUrl = "https://clea.test"
            ),
            dataStore = dataStore,
            sessionPurger = purger,
            sessionManager = sessionManager
        )
    }

    private class InMemoryPreferencesDataStore : DataStore<Preferences> {
        private val state = MutableStateFlow<Preferences>(emptyPreferences())
        override val data: Flow<Preferences> = state

        override suspend fun updateData(
            transform: suspend (t: Preferences) -> Preferences
        ): Preferences {
            val updated = transform(state.value)
            state.value = updated
            return updated
        }
    }
}
