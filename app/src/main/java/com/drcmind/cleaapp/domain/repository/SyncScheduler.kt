package com.drcmind.cleaapp.domain.repository

import com.drcmind.cleaapp.domain.model.SyncUiInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Déclenche une tentative de synchronisation (#6).
 *
 * L'implémentation utilise WorkManager avec la contrainte réseau : demander
 * la synchronisation hors ligne est sans effet immédiat, mais le travail reste
 * planifié et repart dès le retour du réseau.
 */
interface SyncScheduler {
    fun requestSync()
}

/** Implémentation neutre pour les tests et les contextes sans WorkManager. */
object NoopSyncScheduler : SyncScheduler {
    override fun requestSync() = Unit
}

/** État de connectivité exposé à l'UI (bandeau hors ligne). */
interface ConnectivityProvider {
    val isOnline: Flow<Boolean>
}

/**
 * Expose l'état agrégé de la file d'attente et permet de relancer les
 * opérations en échec depuis le bandeau de synchronisation.
 */
interface SyncStatusProvider {
    fun observeSyncInfo(): Flow<SyncUiInfo>

    suspend fun retryFailed()
}

/** Implémentation neutre pour les tests de ViewModel. */
object NoopSyncStatusProvider : SyncStatusProvider {
    override fun observeSyncInfo(): Flow<SyncUiInfo> = flowOf(SyncUiInfo())

    override suspend fun retryFailed() = Unit
}
