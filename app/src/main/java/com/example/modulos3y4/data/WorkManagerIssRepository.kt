package com.example.modulos3y4.data

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.modulos3y4.work.FirestoreSyncWorker
import com.example.modulos3y4.work.IssSyncWorker
import kotlinx.coroutines.flow.Flow
import java.util.concurrent.TimeUnit

/**
 * Implementacion real de [IssRepository]: delega la descarga y la subida a
 * WorkManager y lee lo persistido desde Room.
 */
class WorkManagerIssRepository(
    private val workManager: WorkManager,
    private val issPositionDao: IssPositionDao,
    private val issHistoryDao: IssHistoryDao
) : IssRepository {

    /** Ultima posicion descargada; emite de nuevo cuando el Worker escribe en Room. */
    override val lastPosition: Flow<IssPosition?> = issPositionDao.observeLatest()

    /** Registros que el usuario decidio conservar, del mas reciente al mas antiguo. */
    override val history: Flow<List<IssPositionRecord>> = issHistoryDao.observeAll()

    /** Estado de la descarga manual, para saber si esta en curso o si fallo. */
    override val syncInfo: Flow<List<WorkInfo>> =
        workManager.getWorkInfosForUniqueWorkFlow(WORK_NAME)

    /**
     * Estado de la sincronizacion periodica. La UI deriva de aqui si la casilla
     * esta marcada: WorkManager ya persiste si el trabajo existe, de modo que no
     * hace falta guardar la preferencia por separado y no hay dos fuentes de
     * verdad que puedan quedar desincronizadas.
     */
    override val periodicSyncInfo: Flow<List<WorkInfo>> =
        workManager.getWorkInfosForUniqueWorkFlow(PERIODIC_WORK_NAME)

    /** Si no hay red, WorkManager espera a que haya en lugar de fallar. */
    private val networkConstraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    override fun download() {
        val request = OneTimeWorkRequestBuilder<IssSyncWorker>()
            .setConstraints(networkConstraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .build()

        // KEEP: si el usuario toca "Descargar" varias veces no se encolan descargas
        // duplicadas, se respeta la que ya esta corriendo.
        workManager.enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }

    /**
     * Copia una lectura al historial. La descarga por si sola no almacena nada
     * permanente: solo lo que pasa por aqui queda guardado.
     */
    override suspend fun saveToHistory(position: IssPosition) {
        issHistoryDao.insert(
            IssPositionRecord(
                latitude = position.latitude,
                longitude = position.longitude,
                timestamp = position.timestamp,
                savedAt = System.currentTimeMillis(),
                // Nace pendiente: primero se asegura el dato en local y recien
                // despues se intenta subir, nunca al reves.
                isSynced = false
            )
        )
        syncPendingToFirestore()
    }

    /**
     * Encola la subida de todo lo pendiente.
     *
     * REPLACE y no KEEP a proposito: si ya hay una sincronizacion corriendo, esa
     * ejecucion leyo la lista de pendientes antes de que existiera este registro
     * nuevo y lo dejaria sin subir. Reemplazarla es seguro porque la subida es
     * idempotente y cada registro se marca apenas se sube.
     */
    override fun syncPendingToFirestore() {
        val request = OneTimeWorkRequestBuilder<FirestoreSyncWorker>()
            .setConstraints(networkConstraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()

        workManager.enqueueUniqueWork(
            FIRESTORE_SYNC_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    override suspend fun deleteFromHistory(id: Long) = issHistoryDao.deleteById(id)

    override suspend fun clearHistory() = issHistoryDao.clear()

    /**
     * Activa o desactiva la actualizacion automatica en segundo plano.
     *
     * Reutiliza el mismo IssSyncWorker de la descarga manual: el trabajo a
     * realizar es identico, solo cambia quien lo dispara.
     */
    override fun setPeriodicSyncEnabled(enabled: Boolean) {
        if (!enabled) {
            workManager.cancelUniqueWork(PERIODIC_WORK_NAME)
            return
        }

        val request = PeriodicWorkRequestBuilder<IssSyncWorker>(
            IssRepository.SYNC_INTERVAL_MINUTES,
            TimeUnit.MINUTES
        )
            .setConstraints(networkConstraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .build()

        // KEEP para no reiniciar el ciclo si ya estaba activo: con UPDATE, volver
        // a marcar la casilla retrasaria la siguiente ejecucion.
        workManager.enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    companion object {
        private const val WORK_NAME = "iss_sync"
        private const val PERIODIC_WORK_NAME = "iss_sync_periodic"
        private const val FIRESTORE_SYNC_WORK_NAME = "firestore_sync"
    }
}
