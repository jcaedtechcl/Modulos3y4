package com.example.modulos3y4.data

import androidx.work.WorkInfo
import kotlinx.coroutines.flow.Flow

/**
 * Unica fuente de verdad para la posicion de la ISS.
 *
 * La UI nunca habla con Retrofit ni con WorkManager directamente: pide la descarga
 * y observa los flows que expone este repositorio. Es una interfaz para que los
 * tests del ViewModel usen un doble en memoria sin Room, WorkManager ni red.
 */
interface IssRepository {

    /** Ultima posicion descargada; emite de nuevo cuando el Worker escribe en Room. */
    val lastPosition: Flow<IssPosition?>

    /** Registros que el usuario decidio conservar, del mas reciente al mas antiguo. */
    val history: Flow<List<IssPositionRecord>>

    /** Estado de la descarga manual, para saber si esta en curso o si fallo. */
    val syncInfo: Flow<List<WorkInfo>>

    /** Estado de la sincronizacion periodica; si hay un trabajo activo, esta encendida. */
    val periodicSyncInfo: Flow<List<WorkInfo>>

    fun download()

    /** Copia una lectura al historial y encola su subida a Firestore. */
    suspend fun saveToHistory(position: IssPosition)

    /** Encola la subida de todo lo pendiente. Es idempotente. */
    fun syncPendingToFirestore()

    suspend fun deleteFromHistory(id: Long)

    suspend fun clearHistory()

    /** Activa o desactiva la actualizacion automatica en segundo plano. */
    fun setPeriodicSyncEnabled(enabled: Boolean)

    companion object {
        /**
         * 15 minutos es el intervalo minimo que admite WorkManager
         * (PeriodicWorkRequest.MIN_PERIODIC_INTERVAL_MILLIS); pedir menos no
         * acelera nada, el sistema lo eleva a este valor igual.
         */
        const val SYNC_INTERVAL_MINUTES = 15L
    }
}
