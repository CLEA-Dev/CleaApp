package com.drcmind.cleaapp.data.local.room.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Jour du calendrier mis en cache (#11).
 *
 * La clé est la date : une journée n'a qu'un état logique. `month` est
 * dénormalisé (`yyyy-MM`) pour remplacer un mois consulté en une transaction
 * sans toucher aux autres mois. Comme le reste des données de santé, la table
 * est purgée à la déconnexion (#15) et vit dans la base chiffrée (#3).
 */
@Entity(
    tableName = "calendar_days",
    indices = [Index("month")]
)
data class CalendarDayEntity(
    @PrimaryKey val date: String,
    val month: String,
    val type: String,
    val source: String?,
    val period: Boolean,
    val fertile: Boolean,
    val ovulation: Boolean,
    val cycleId: String?,
    val cycleDayId: String?,
    val flow: String?,
    val updatedAt: Long
)
