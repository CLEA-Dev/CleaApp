package com.drcmind.cleaapp.data.local.room.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Dernière prédiction connue pour le compte courant (#31).
 *
 * Une seule ligne (clé fixe) : le cache appartient à la session et est purgé à
 * la déconnexion comme le reste des données de santé. Les dates sont stockées
 * en `yyyy-MM-dd`, comme l'API.
 */
@Entity(tableName = "prediction_cache")
data class PredictionEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    val averageCycleLength: Int,
    val averagePeriodLength: Int,
    val medianCycleLength: Int?,
    val lutealPhaseLength: Int,
    val method: String?,
    val cycleVariation: Int,
    val predictedPeriodStart: String,
    val predictedPeriodEnd: String,
    val predictedOvulation: String,
    val fertilityStart: String,
    val fertilityEnd: String,
    val confidence: Float,
    val sampleSize: Int,
    val outliersExcluded: Int,
    val source: String,
    val calculatedAt: String?,
    val updatedAt: Long
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}
