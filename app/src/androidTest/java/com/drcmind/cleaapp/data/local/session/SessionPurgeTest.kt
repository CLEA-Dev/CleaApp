package com.drcmind.cleaapp.data.local.session

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.drcmind.cleaapp.data.local.datastore.AuthDataStore
import com.drcmind.cleaapp.data.local.room.CleaDatabase
import com.drcmind.cleaapp.data.local.room.dao.MenstrualDao
import com.drcmind.cleaapp.data.local.room.entity.CalendarDayEntity
import com.drcmind.cleaapp.data.local.room.entity.CycleEntity
import com.drcmind.cleaapp.data.local.room.entity.DayEntity
import com.drcmind.cleaapp.data.local.room.entity.DaySymptomCrossRef
import com.drcmind.cleaapp.data.local.room.entity.PredictionEntity
import com.drcmind.cleaapp.data.local.room.entity.SymptomEntity
import com.drcmind.cleaapp.data.local.session.SessionCookieStorage
import com.drcmind.cleaapp.data.remote.api.AuthApi
import com.drcmind.cleaapp.data.remote.auth.AuthSessionManager
import com.drcmind.cleaapp.data.repository.AuthRepositoryImpl
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.http.Cookie
import io.ktor.http.Url
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import okhttp3.mockwebserver.MockWebServer
import java.io.File

/**
 * Preuve sur appareil que la déconnexion efface réellement l'historique de
 * santé local, la session et les cookies, tout en conservant l'onboarding (#15).
 */
@RunWith(AndroidJUnit4::class)
class SessionPurgeTest {

    private lateinit var database: CleaDatabase
    private lateinit var dao: MenstrualDao
    private lateinit var dataStoreScope: CoroutineScope
    private lateinit var dataStoreFile: File
    private lateinit var authDataStore: AuthDataStore
    private lateinit var cookies: SessionCookieStorage
    private lateinit var purger: SessionPurger

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val apiUrl = Url("https://clea.hercialabs.com/")

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(context, CleaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.menstrualDao

        // Fichier dédié : les préférences réelles de l'app ne sont pas touchées.
        dataStoreFile = File(context.cacheDir, "session-purge-${System.nanoTime()}.preferences_pb")
        dataStoreScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val preferences = PreferenceDataStoreFactory.create(
            scope = dataStoreScope,
            produceFile = { dataStoreFile }
        )
        authDataStore = AuthDataStore(preferences)
        cookies = SessionCookieStorage()
        purger = SessionPurger(dao, authDataStore, cookies)
    }

    @After
    fun tearDown() {
        database.close()
        dataStoreScope.cancel()
        dataStoreFile.delete()
    }

    @Test
    fun purgeEffaceSanteSessionEtCookiesMaisGardeOnboarding() = runBlocking {
        seedHealthData()
        authDataStore.saveToken("1|secret-token")
        authDataStore.saveUser("Ada", "ada@clea.com")
        authDataStore.setOnboardingCompleted()
        cookies.addCookie(apiUrl, Cookie("clea_session", "cookie-value"))

        purger.purge()

        assertEquals(emptyList<CycleEntity>(), dao.getAllCycles())
        assertEquals(emptyList<DayEntity>(), dao.getDaysForCycle("c1"))
        assertEquals(emptyList<SymptomEntity>(), dao.getAllSymptoms())
        assertEquals(emptyList<SymptomEntity>(), dao.getSymptomsForDay("d1"))
        assertNull("Le cache de prédictions doit être purgé", dao.getPrediction())
        assertTrue(
            "Le cache du calendrier doit être purgé",
            dao.getCalendarDays("2026-12").isEmpty()
        )

        assertNull(authDataStore.authToken.first())
        assertNull(authDataStore.userName.first())
        assertNull(authDataStore.userEmail.first())
        // L'onboarding survit à la déconnexion.
        assertTrue(authDataStore.isOnboardingCompleted.first())

        assertTrue(cookies.get(apiUrl).isEmpty())
    }

    @Test
    fun logoutPurgeMemeSiLeServeurEstInjoignable() = runBlocking {
        seedHealthData()
        authDataStore.saveToken("1|secret-token")
        authDataStore.saveUser("Ada", "ada@clea.com")

        // Serveur démarré puis arrêté : la requête échoue au niveau réseau.
        val server = MockWebServer()
        server.start()
        val baseUrl = server.url("/").toString().trimEnd('/')
        server.shutdown()

        val client = HttpClient(Android)
        val repository = AuthRepositoryImpl(
            api = AuthApi(client, baseUrl = baseUrl),
            dataStore = authDataStore,
            sessionPurger = purger,
            sessionManager = AuthSessionManager(authDataStore, purger)
        )

        repository.logout()

        assertEquals(emptyList<CycleEntity>(), dao.getAllCycles())
        assertNull(authDataStore.authToken.first())
        assertNull(authDataStore.userName.first())
        assertNull(dao.getPrediction())
        // Même si le drapeau n'était pas positionné, un redémarrage après
        // déconnexion ne doit pas réafficher l'onboarding.
        assertTrue(authDataStore.isOnboardingCompleted.first())

        client.close()
    }

    private suspend fun seedHealthData() {
        dao.insertCycle(
            CycleEntity(
                id = "c1",
                startDate = "2026-12-01",
                endDate = null,
                cycleLength = null,
                periodLength = null,
                status = "ACTIVE",
                notes = null
            )
        )
        dao.insertDay(
            DayEntity(
                id = "d1",
                cycleId = "c1",
                date = "2026-12-01",
                flow = "MEDIUM",
                painLevel = 4,
                mood = "NORMAL",
                temperature = null,
                weight = null,
                medications = null,
                notes = null
            )
        )
        dao.insertSymptoms(
            listOf(SymptomEntity(id = "s1", name = "Crampes", slug = "crampes", description = null, icon = "cramp"))
        )
        dao.insertDaySymptomCrossRef(listOf(DaySymptomCrossRef(dayId = "d1", symptomId = "s1")))
        dao.upsertPrediction(
            PredictionEntity(
                averageCycleLength = 28,
                averagePeriodLength = 5,
                medianCycleLength = 28,
                lutealPhaseLength = 14,
                method = "median",
                cycleVariation = 0,
                predictedPeriodStart = "2026-12-29",
                predictedPeriodEnd = "2027-01-02",
                predictedOvulation = "2026-12-15",
                fertilityStart = "2026-12-10",
                fertilityEnd = "2026-12-16",
                confidence = 90f,
                sampleSize = 4,
                outliersExcluded = 0,
                source = "REMOTE",
                calculatedAt = null,
                updatedAt = 1_000L
            )
        )
        dao.replaceCalendarMonth(
            "2026-12",
            listOf(
                CalendarDayEntity(
                    date = "2026-12-01",
                    month = "2026-12",
                    type = "actual_period",
                    source = "actual",
                    period = true,
                    fertile = false,
                    ovulation = false,
                    cycleId = "c1",
                    cycleDayId = "d1",
                    flow = "MEDIUM",
                    updatedAt = 1_000L
                )
            )
        )
    }
}
