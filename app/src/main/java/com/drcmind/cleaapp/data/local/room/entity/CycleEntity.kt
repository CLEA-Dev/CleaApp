package com.drcmind.cleaapp.data.local.room.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Cycle local (#6).
 *
 * [id] est toujours l'identifiant local (UUID généré sur l'appareil pour une
 * création hors ligne, identifiant serveur pour un cycle déjà synchronisé).
 * [remoteId] porte l'identifiant serveur : les jours référencent l'identifiant
 * local, ce qui permet de créer un cycle et ses jours en mode avion.
 */
@Entity(tableName = "cycles")
data class CycleEntity(
    @PrimaryKey val id: String,
    val startDate: String,
    val endDate: String?,
    val cycleLength: Int?,
    val periodLength: Int?,
    val status: String,
    val notes: String?,
    val remoteId: String? = null,
    val syncStatus: String = "SYNCED",
    val updatedAt: Long = 0L
)
