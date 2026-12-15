package com.drcmind.cleaapp.domain.sync

import com.drcmind.cleaapp.domain.model.OutboxOperation

/**
 * Résultat de l'envoi d'une opération de l'outbox (#6).
 */
sealed interface SyncPushResult {
    /** L'opération est acceptée ; [remoteId] est l'identifiant serveur si connu. */
    data class Success(val remoteId: String?) : SyncPushResult

    /**
     * L'opération ne peut pas encore partir (dépendance non synchronisée).
     * Elle reste en attente sans consommer de tentative.
     */
    data object Deferred : SyncPushResult

    /** Panne réseau, timeout, 5xx ou 429 : à rejouer avec backoff. */
    data class Retryable(val message: String) : SyncPushResult

    /** Refus définitif (validation, conflit, autorisation) : ne pas rejouer en boucle. */
    data class Permanent(val message: String) : SyncPushResult
}

/** Résultat d'un passage du moteur de synchronisation. */
sealed interface SyncRunResult {
    /** Toutes les opérations ont été traitées. */
    data object Completed : SyncRunResult

    /** Au moins une opération est rejouable : WorkManager doit réessayer. */
    data class Retry(val message: String) : SyncRunResult
}

/**
 * Accès persistant à la file d'attente. Les implémentations doivent mettre à
 * jour l'entité locale et supprimer l'opération dans **une seule transaction** :
 * c'est ce qui évite un doublon lorsque le processus meurt après l'envoi.
 */
interface OutboxStore {
    suspend fun pending(): List<OutboxOperation>

    suspend fun complete(operation: OutboxOperation, remoteId: String?)

    suspend fun registerTransient(operation: OutboxOperation, message: String)

    suspend fun registerPermanent(operation: OutboxOperation, message: String)
}

/** Envoi effectif d'une opération vers l'API. */
interface SyncRemote {
    suspend fun push(operation: OutboxOperation): SyncPushResult
}

/**
 * Moteur de synchronisation séquentiel (#6).
 *
 * Les opérations sont ordonnées : cycles avant jours, puis par date de
 * création. Une panne rejouable interrompt le passage (l'ordre est conservé) ;
 * un refus définitif marque l'opération en échec et n'empêche pas les suivantes.
 *
 * Chaque passage relit la file après un tour complet : une saisie effectuée
 * pendant l'envoi n'attend pas le prochain déclenchement. Le nombre de tours
 * est borné pour ne jamais boucler sur un serveur qui refuse silencieusement.
 */
class SyncEngine(
    private val store: OutboxStore,
    private val remote: SyncRemote
) {
    suspend fun syncOnce(): SyncRunResult {
        repeat(MAX_PASSES) {
            val pending = store.pending()
            if (pending.isEmpty()) return SyncRunResult.Completed

            var progressed = false
            for (operation in pending) {
                when (val result = remote.push(operation)) {
                    is SyncPushResult.Success -> {
                        store.complete(operation, result.remoteId)
                        progressed = true
                    }
                    SyncPushResult.Deferred -> Unit
                    is SyncPushResult.Retryable -> {
                        store.registerTransient(operation, result.message)
                        return SyncRunResult.Retry(result.message)
                    }
                    is SyncPushResult.Permanent -> {
                        store.registerPermanent(operation, result.message)
                        progressed = true
                    }
                }
            }

            // Rien n'a bougé : les opérations restantes attendent une
            // dépendance (cycle en échec) ou une action de l'utilisatrice.
            if (!progressed) return SyncRunResult.Completed
        }
        return SyncRunResult.Completed
    }

    private companion object {
        const val MAX_PASSES = 5
    }
}
