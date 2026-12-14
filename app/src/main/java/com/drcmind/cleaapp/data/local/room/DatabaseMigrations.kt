package com.drcmind.cleaapp.data.local.room

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Migrations Room déclaratives (#31).
 *
 * La version 2 ajoute uniquement le cache de prédictions : aucune donnée de
 * santé existante n'est touchée. Pas de `fallbackToDestructiveMigration` :
 * perdre l'historique d'une utilisatrice n'est jamais acceptable.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `prediction_cache` (
                `id` INTEGER NOT NULL,
                `averageCycleLength` INTEGER NOT NULL,
                `averagePeriodLength` INTEGER NOT NULL,
                `medianCycleLength` INTEGER,
                `lutealPhaseLength` INTEGER NOT NULL,
                `method` TEXT,
                `cycleVariation` INTEGER NOT NULL,
                `predictedPeriodStart` TEXT NOT NULL,
                `predictedPeriodEnd` TEXT NOT NULL,
                `predictedOvulation` TEXT NOT NULL,
                `fertilityStart` TEXT NOT NULL,
                `fertilityEnd` TEXT NOT NULL,
                `confidence` REAL NOT NULL,
                `sampleSize` INTEGER NOT NULL,
                `outliersExcluded` INTEGER NOT NULL,
                `source` TEXT NOT NULL,
                `calculatedAt` TEXT,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `calendar_days` (
                `date` TEXT NOT NULL,
                `month` TEXT NOT NULL,
                `type` TEXT NOT NULL,
                `source` TEXT,
                `period` INTEGER NOT NULL,
                `fertile` INTEGER NOT NULL,
                `ovulation` INTEGER NOT NULL,
                `cycleId` TEXT,
                `cycleDayId` TEXT,
                `flow` TEXT,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`date`)
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_calendar_days_month` ON `calendar_days` (`month`)"
        )
    }
}

val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3)
