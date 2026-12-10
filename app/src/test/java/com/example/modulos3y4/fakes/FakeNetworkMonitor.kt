package com.example.modulos3y4.fakes

import com.example.modulos3y4.data.NetworkMonitor
import kotlinx.coroutines.flow.MutableStateFlow

/** Conectividad controlada por el test, sin ConnectivityManager. */
class FakeNetworkMonitor(online: Boolean = true) : NetworkMonitor {
    override val isOnline = MutableStateFlow(online)
}
