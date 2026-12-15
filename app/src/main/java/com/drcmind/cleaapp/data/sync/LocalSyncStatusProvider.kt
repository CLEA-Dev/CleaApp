package com.drcmind.cleaapp.data.sync

import com.drcmind.cleaapp.data.local.room.dao.MenstrualDao
import com.drcmind.cleaapp.domain.model.SyncUiInfo
import com.drcmind.cleaapp.domain.repository.ConnectivityProvider
import com.drcmind.cleaapp.domain.repository.SyncScheduler
import com.drcmind.cleaapp.domain.repository.SyncStatusProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class LocalSyncStatusProvider(
    private val dao: MenstrualDao,
    private val connectivity: ConnectivityProvider,
    private val scheduler: SyncScheduler,
    private val clock: () -> Long = { System.currentTimeMillis() }
) : SyncStatusProvider {

    override fun observeSyncInfo(): Flow<SyncUiInfo> = combine(
        dao.observePendingOutboxCount(),
        dao.observeFailedOutboxCount(),
        dao.observeLastSyncError(),
        connectivity.isOnline
    ) { pending, failed, lastError, online ->
        SyncUiInfo(
            pendingCount = pending,
            failedCount = failed,
            lastError = lastError,
            isOnline = online
        )
    }

    /** Remet les opérations refusées en file, puis relance un passage. */
    override suspend fun retryFailed() {
        dao.resetFailedOutbox(clock())
        scheduler.requestSync()
    }
}
