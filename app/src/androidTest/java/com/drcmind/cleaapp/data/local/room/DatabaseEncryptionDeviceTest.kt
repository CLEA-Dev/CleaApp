package com.drcmind.cleaapp.data.local.room

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.drcmind.cleaapp.data.local.room.entity.CycleEntity
import com.drcmind.cleaapp.data.local.room.entity.DayEntity
import com.drcmind.cleaapp.data.local.room.entity.DaySymptomCrossRef
import com.drcmind.cleaapp.data.local.room.entity.SymptomEntity
import com.drcmind.cleaapp.data.local.security.DatabaseKeyProvider
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Preuves sur appareil du chiffrement Room (#3) :
 * - la base ne contient plus de texte lisible sans la clé ;
 * - une clé erronée ne permet pas de lire les données ;
 * - une base v1 en clair est migrée sans perte ;
 * - une base illisible est mise en quarantaine, jamais supprimée.
 */
@RunWith(AndroidJUnit4::class)
class DatabaseEncryptionDeviceTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val databaseNames = mutableListOf<String>()
    private val preferencesNames = mutableListOf<String>()

    @Before
    fun setUp() {
        System.loadLibrary("sqlcipher")
    }

    @After
    fun tearDown() {
        databaseNames.forEach { name ->
            context.deleteDatabase(name)
            databaseDirectory().listFiles()
                ?.filter { it.name.startsWith("$name.unreadable") || it.name == "$name.enc-migration" }
                ?.forEach { it.delete() }
        }
        preferencesNames.forEach { context.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    @Test
    fun baseChiffreeNeContientPasDeTexteSanteEnClair() = runBlocking {
        val harness = newHarness()
        val database = harness.factory.create()
        seedHealthData(database)
        database.close()

        val file = context.getDatabasePath(harness.databaseName)
        assertTrue(file.exists())
        assertFalse("La base ne doit plus commencer par l'en-tête SQLite", isPlaintext(file))
        assertFalse("Le contenu de santé ne doit pas être lisible", file.containsHealthText("Crampes"))
        assertFalse("Les dates de santé ne doivent pas être lisibles", file.containsHealthText("2026-12-01"))

        val reopened = harness.factory.create()
        assertEquals(1, reopened.menstrualDao.getAllCycles().size)
        assertEquals(1, reopened.menstrualDao.getDaysForCycle("c1").size)
        reopened.close()
    }

    @Test
    fun ouvertureSansLaBonneCleEchoue() = runBlocking {
        val harness = newHarness()
        val database = harness.factory.create()
        seedHealthData(database)
        database.close()

        val wrongKey = Room.databaseBuilder(
            context,
            CleaDatabase::class.java,
            harness.databaseName
        )
            .openHelperFactory(SupportOpenHelperFactory("mauvaise-cle".toByteArray()))
            .build()

        val result = runCatching { wrongKey.menstrualDao.getAllCycles() }
        assertTrue("Lecture avec une clé erronée impossible", result.isFailure)
        wrongKey.close()
    }

    @Test
    fun migrationDepuisUneBaseV1EnClairConserveLesDonnees() = runBlocking {
        val harness = newHarness()

        // Base v1 telle que produite par l'application avant cette issue.
        val plaintext = Room.databaseBuilder(
            context,
            CleaDatabase::class.java,
            harness.databaseName
        ).build()
        seedHealthData(plaintext)
        plaintext.close()

        val file = context.getDatabasePath(harness.databaseName)
        assertTrue("La base de départ est bien en clair", isPlaintext(file))

        val encrypted = harness.factory.create()
        assertEquals(1, encrypted.menstrualDao.getAllCycles().size)
        assertEquals("2026-12-01", encrypted.menstrualDao.getAllCycles().first().startDate)
        encrypted.close()

        assertFalse("La base est chiffrée après migration", isPlaintext(file))
        assertFalse(file.containsHealthText("Crampes"))
        assertFalse(file.containsHealthText("2026-12-01"))
    }

    @Test
    fun clePerdueMetLaBaseEnQuarantaineSansLaSupprimer() = runBlocking {
        val harness = newHarness()
        val database = harness.factory.create()
        seedHealthData(database)
        database.close()

        // Simule un Keystore réinitialisé : nouvelle phrase secrète, base
        // existante chiffrée avec l'ancienne.
        val replacementProvider = DatabaseKeyProvider(newPreferences())
        val replacement = EncryptedDatabaseFactory(
            context,
            replacementProvider,
            harness.databaseName
        )

        val recovered = replacement.create()
        assertTrue(recovered.menstrualDao.getAllCycles().isEmpty())
        recovered.close()

        val quarantined = databaseDirectory().listFiles()
            ?.filter { it.name.startsWith("${harness.databaseName}.unreadable") }
            .orEmpty()
        assertTrue("La base illisible doit être conservée en quarantaine", quarantined.isNotEmpty())
    }

    @Test
    fun laCleEstPersisteeChiffreeEtStable() {
        val preferences = newPreferences()
        val first = DatabaseKeyProvider(preferences).passphrase()
        val second = DatabaseKeyProvider(preferences).passphrase()

        assertEquals(first, second)
        assertEquals(43, first.length)
        assertTrue(first.all { it.isLetterOrDigit() || it == '-' || it == '_' })

        val stored = preferences.getString(DatabaseKeyProvider.KEY_PASSPHRASE, null)
        assertNotNull(stored)
        assertNotEquals("La phrase ne doit jamais être stockée en clair", first, stored)
    }

    private fun newHarness(): Harness {
        val name = "clea_db_test_${System.nanoTime()}"
        databaseNames += name
        val provider = DatabaseKeyProvider(newPreferences())
        return Harness(name, EncryptedDatabaseFactory(context, provider, name))
    }

    private fun newPreferences(): android.content.SharedPreferences {
        val name = "clea_db_security_test_${System.nanoTime()}"
        preferencesNames += name
        return context.getSharedPreferences(name, Context.MODE_PRIVATE)
    }

    private fun databaseDirectory(): File = context.getDatabasePath("placeholder").parentFile!!

    private fun isPlaintext(file: File): Boolean {
        if (!file.exists()) return false
        val header = ByteArray(16)
        return file.inputStream().use { it.read(header) == 16 } &&
            header.contentEquals("SQLite format 3\u0000".toByteArray(Charsets.US_ASCII))
    }

    private fun File.containsHealthText(text: String): Boolean {
        // Un journal WAL peut contenir les dernières écritures : on inspecte
        // aussi les fichiers annexes pour ne pas se rassurer à bon compte.
        val candidates = listOf(this, File(path + "-wal"), File(path + "-shm"), File(path + "-journal"))
        return candidates.filter { it.exists() }.any { it.containsText(text) }
    }

    private fun File.containsText(text: String): Boolean {
        val needle = text.toByteArray(Charsets.UTF_8)
        val bytes = readBytes()
        return indexOf(bytes, needle) >= 0
    }

    private fun indexOf(haystack: ByteArray, needle: ByteArray): Int {
        if (needle.isEmpty() || haystack.size < needle.size) return -1
        outer@ for (i in 0..haystack.size - needle.size) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }

    private suspend fun seedHealthData(database: CleaDatabase) {
        database.menstrualDao.insertCycle(
            CycleEntity(
                id = "c1",
                startDate = "2026-12-01",
                endDate = null,
                cycleLength = null,
                periodLength = null,
                status = "ACTIVE",
                notes = "note privée"
            )
        )
        database.menstrualDao.insertDay(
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
                notes = "douleur bas-ventre"
            )
        )
        database.menstrualDao.insertSymptoms(
            listOf(
                SymptomEntity(
                    id = "s1",
                    name = "Crampes",
                    slug = "crampes",
                    description = null,
                    icon = "cramp"
                )
            )
        )
        database.menstrualDao.insertDaySymptomCrossRef(
            listOf(DaySymptomCrossRef(dayId = "d1", symptomId = "s1"))
        )
    }

    private class Harness(
        val databaseName: String,
        val factory: EncryptedDatabaseFactory
    )
}
