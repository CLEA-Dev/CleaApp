package com.drcmind.cleaapp.data.local.room

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.drcmind.cleaapp.data.local.room.entity.CalendarDayEntity
import com.drcmind.cleaapp.data.local.room.entity.PredictionEntity
import com.drcmind.cleaapp.data.local.security.DatabaseKeyProvider
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SQLiteDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Preuves sur appareil du cache de prédictions (#31) :
 * - le cache survit à la fermeture/réouverture de la base chiffrée ;
 * - une base v1 (sans cache) migre vers v3 : prédiction et calendrier sans perte ;
 * - le cache reste opportunément vidable (déconnexion, prédiction supprimée).
 */
@RunWith(AndroidJUnit4::class)
class PredictionCacheDeviceTest {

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
        preferencesNames.forEach {
            context.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    @Test
    fun leCacheSurvitALaReouvertureChiffree() = runBlocking {
        val harness = newHarness()
        val database = harness.factory.create()
        database.menstrualDao.upsertPrediction(predictionEntity())
        database.close()

        val reopened = harness.factory.create()
        val cached = reopened.menstrualDao.getPrediction()
        assertNotNull("La prédiction doit être relue après réouverture", cached)
        assertEquals("2026-08-26", cached!!.predictedPeriodStart)
        assertEquals("median_robust", cached.method)
        assertEquals("REMOTE", cached.source)

        reopened.menstrualDao.clearPrediction()
        assertNull(reopened.menstrualDao.getPrediction())
        reopened.close()

        val file = context.getDatabasePath(harness.databaseName)
        assertTrue(file.exists())
        assertTrue(
            "La base chiffrée ne doit pas exposer les dates de prédiction",
            !file.containsText("2026-08-26")
        )
    }

    @Test
    fun laMigrationV1VersV4ConserveLHistoriqueEtPrepareLaSynchronisation() = runBlocking {
        val harness = newHarness()
        createV1Database(harness.databaseName, harness.passphrase)

        val migrated = harness.factory.create()

        val cycles = migrated.menstrualDao.getAllCycles()
        assertEquals(1, cycles.size)
        assertEquals("2025-12-01", cycles.first().startDate)
        assertEquals(1, migrated.menstrualDao.getDaysForCycle("c1").size)
        assertNull("Une base v1 n'a pas encore de cache", migrated.menstrualDao.getPrediction())
        assertTrue(
            "La table du calendrier doit être vide après migration",
            migrated.menstrualDao.getCalendarDays("2026-08").isEmpty()
        )

        migrated.menstrualDao.upsertPrediction(predictionEntity())
        assertEquals(
            "Le cache est utilisable après migration",
            "2026-08-26",
            migrated.menstrualDao.getPrediction()?.predictedPeriodStart
        )

        migrated.menstrualDao.upsertCalendarDays(
            listOf(
                CalendarDayEntity(
                    date = "2026-08-02",
                    month = "2026-08",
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
        assertEquals(
            "La table du calendrier doit être utilisable après migration",
            "2026-08-02",
            migrated.menstrualDao.getCalendarDays("2026-08").single().date
        )
        migrated.menstrualDao.replaceCalendarMonth("2026-08", emptyList())
        assertTrue(
            "Un mois remplacé par une réponse vide doit être effacé",
            migrated.menstrualDao.getCalendarDays("2026-08").isEmpty()
        )

        val migratedCycle = cycles.first()
        assertEquals("c1", migratedCycle.remoteId)
        assertEquals("SYNCED", migratedCycle.syncStatus)
        assertEquals("d1", migrated.menstrualDao.getDayById("d1")?.remoteId)
        assertTrue(
            "La file de synchronisation doit exister et être vide",
            migrated.menstrualDao.getPendingOutbox().isEmpty()
        )

        migrated.menstrualDao.insertCycle(
            com.drcmind.cleaapp.data.local.room.entity.CycleEntity(
                id = "local-offline",
                startDate = "2026-05-01",
                endDate = null,
                cycleLength = null,
                periodLength = null,
                status = "ACTIVE",
                notes = null,
                remoteId = null,
                syncStatus = "PENDING",
                updatedAt = 1_000L
            )
        )
        migrated.menstrualDao.upsertOutbox(
            com.drcmind.cleaapp.data.local.room.entity.OutboxEntity(
                id = "op-1",
                entityType = "CYCLE",
                entityId = "local-offline",
                operationType = "UPSERT",
                payload = "{}",
                priority = 0,
                state = "PENDING",
                attempts = 0,
                lastError = null,
                createdAt = 1_000L,
                updatedAt = 1_000L
            )
        )
        assertEquals(1, migrated.menstrualDao.getPendingOutbox().size)

        assertEquals(4, migrated.openHelper.writableDatabase.version)
        migrated.close()
    }

    private fun createV1Database(databaseName: String, passphrase: String) {
        val file = context.getDatabasePath(databaseName)
        file.parentFile?.mkdirs()
        file.delete()

        val database = SQLiteDatabase.openOrCreateDatabase(file, passphrase, null, null)
        database.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `cycles` (
                `id` TEXT NOT NULL,
                `startDate` TEXT NOT NULL,
                `endDate` TEXT,
                `cycleLength` INTEGER,
                `periodLength` INTEGER,
                `status` TEXT NOT NULL,
                `notes` TEXT,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        database.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `cycle_days` (
                `id` TEXT NOT NULL,
                `cycleId` TEXT NOT NULL,
                `date` TEXT NOT NULL,
                `flow` TEXT NOT NULL,
                `painLevel` INTEGER,
                `mood` TEXT,
                `temperature` REAL,
                `weight` REAL,
                `medications` TEXT,
                `notes` TEXT,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`cycleId`) REFERENCES `cycles`(`id`)
                    ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_cycle_days_cycleId` ON `cycle_days` (`cycleId`)")
        database.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `symptoms` (
                `id` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `slug` TEXT NOT NULL,
                `description` TEXT,
                `icon` TEXT,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        database.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `day_symptoms` (
                `dayId` TEXT NOT NULL,
                `symptomId` TEXT NOT NULL,
                PRIMARY KEY(`dayId`, `symptomId`),
                FOREIGN KEY(`dayId`) REFERENCES `cycle_days`(`id`)
                    ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(`symptomId`) REFERENCES `symptoms`(`id`)
                    ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_day_symptoms_dayId` ON `day_symptoms` (`dayId`)")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_day_symptoms_symptomId` ON `day_symptoms` (`symptomId`)")
        database.execSQL(
            "INSERT INTO `cycles` (`id`, `startDate`, `status`) VALUES ('c1', '2025-12-01', 'ACTIVE')"
        )
        database.execSQL(
            "INSERT INTO `cycle_days` (`id`, `cycleId`, `date`, `flow`) VALUES ('d1', 'c1', '2025-12-01', 'MEDIUM')"
        )
        database.version = 1
        database.close()
    }

    private fun predictionEntity() = PredictionEntity(
        averageCycleLength = 29,
        averagePeriodLength = 5,
        medianCycleLength = 28,
        lutealPhaseLength = 14,
        method = "median_robust",
        cycleVariation = 2,
        predictedPeriodStart = "2026-08-26",
        predictedPeriodEnd = "2026-08-30",
        predictedOvulation = "2026-08-12",
        fertilityStart = "2026-08-07",
        fertilityEnd = "2026-08-13",
        confidence = 83.5f,
        sampleSize = 6,
        outliersExcluded = 0,
        source = "REMOTE",
        calculatedAt = "2026-07-20T10:00:00.000000Z",
        updatedAt = 1_000L
    )

    private fun newHarness(): Harness {
        val name = "clea_db_prediction_${System.nanoTime()}"
        databaseNames += name
        val preferencesName = "clea_db_prediction_security_${System.nanoTime()}"
        preferencesNames += preferencesName
        val provider = DatabaseKeyProvider(
            context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
        )
        return Harness(
            databaseName = name,
            passphrase = provider.passphrase(),
            factory = EncryptedDatabaseFactory(context, provider, name)
        )
    }

    private fun databaseDirectory(): File = context.getDatabasePath("placeholder").parentFile!!

    private fun File.containsText(text: String): Boolean {
        val needle = text.toByteArray(Charsets.UTF_8)
        val candidates = listOf(this, File(path + "-wal"), File(path + "-shm"))
        return candidates.filter { it.exists() }.any { candidate ->
            val bytes = candidate.readBytes()
            bytes.indexOfSlice(needle) >= 0
        }
    }

    private fun ByteArray.indexOfSlice(needle: ByteArray): Int {
        if (needle.isEmpty() || size < needle.size) return -1
        outer@ for (i in 0..size - needle.size) {
            for (j in needle.indices) {
                if (this[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }

    private class Harness(
        val databaseName: String,
        val passphrase: String,
        val factory: EncryptedDatabaseFactory
    )
}
