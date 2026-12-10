package com.example.modulos3y4.fakes

import androidx.work.WorkInfo
import com.example.modulos3y4.data.IssPosition
import com.example.modulos3y4.data.IssPositionRecord
import com.example.modulos3y4.data.IssRepository
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Doble en memoria de [IssRepository]: sin Room, WorkManager, Firebase ni red.
 *
 * Los flows son MutableStateFlow para que cada test fije el estado de entrada,
 * y las llamadas se registran para verificar que el ViewModel delega bien.
 */
class FakeIssRepository : IssRepository {
    override val lastPosition = MutableStateFlow<IssPosition?>(null)
    override val history = MutableStateFlow<List<IssPositionRecord>>(emptyList())
    override val syncInfo = MutableStateFlow<List<WorkInfo>>(emptyList())
    override val periodicSyncInfo = MutableStateFlow<List<WorkInfo>>(emptyList())

    var downloadCalls = 0
    var syncPendingCalls = 0
    var clearHistoryCalls = 0
    val saved = mutableListOf<IssPosition>()
    val deletedIds = mutableListOf<Long>()
    val periodicSyncRequests = mutableListOf<Boolean>()

    override fun download() {
        downloadCalls++
    }

    /** Igual que Room, lo guardado reaparece en [history] para que la UI lo vea. */
    override suspend fun saveToHistory(position: IssPosition) {
        saved += position
        history.value = listOf(
            IssPositionRecord(
                id = (history.value.maxOfOrNull { it.id } ?: 0) + 1,
                latitude = position.latitude,
                longitude = position.longitude,
                timestamp = position.timestamp,
                savedAt = 0,
                isSynced = false
            )
        ) + history.value
    }

    override fun syncPendingToFirestore() {
        syncPendingCalls++
    }

    override suspend fun deleteFromHistory(id: Long) {
        deletedIds += id
    }

    override suspend fun clearHistory() {
        clearHistoryCalls++
    }

    override fun setPeriodicSyncEnabled(enabled: Boolean) {
        periodicSyncRequests += enabled
    }
}
