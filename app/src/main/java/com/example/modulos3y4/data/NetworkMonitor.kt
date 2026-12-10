package com.example.modulos3y4.data

import kotlinx.coroutines.flow.Flow

/**
 * Informa si hay conexion util a internet.
 *
 * Existe para poder diferenciar en la UI dos situaciones que WorkManager
 * representa igual (estado ENQUEUED): el trabajo esta a punto de ejecutarse, o
 * esta detenido esperando que aparezca la red.
 */
interface NetworkMonitor {
    val isOnline: Flow<Boolean>
}
