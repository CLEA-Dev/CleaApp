package com.drcmind.cleaapp.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.drcmind.cleaapp.domain.repository.SyncScheduler
import com.drcmind.cleaapp.domain.sync.SyncEngine
import com.drcmind.cleaapp.domain.sync.SyncRunResult
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.concurrent.TimeUnit

/**
 * Planificateur unique de synchronisation (#6).
 *
 * `KEEP` évite d'empiler plusieurs passages ; la contrainte réseau fait
 * repartir automatiquement le travail au retour d'Internet. Le backoff est
 * exponentiel à partir de 10 s (minimum WorkManager), ce qui laisse le temps
 * à un serveur saturé de récupérer.
 */
class WorkManagerSyncScheduler(
    context: Context
) : SyncScheduler {

    private val workManager = WorkManager.getInstance(context.applicationContext)

    override fun requestSync() {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .addTag(WORK_TAG)
            .build()

        workManager.enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }

    companion object {
        const val WORK_NAME = "clea-sync-outbox"
        const val WORK_TAG = "sync"
    }
}

/**
 * Exécute un passage du moteur. `Result.retry()` applique le backoff WorkManager
 * pour les pannes réelles ; un refus métier est déjà marqué en échec visible,
 * on ne le rejoue pas.
 */
class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params), KoinComponent {

    private val engine: SyncEngine by inject()

    override suspend fun doWork(): Result = when (val result = engine.syncOnce()) {
        SyncRunResult.Completed -> Result.success()
        is SyncRunResult.Retry -> Result.retry()
    }
}
