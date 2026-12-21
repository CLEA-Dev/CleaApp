package com.drcmind.cleaapp.data.local.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.drcmind.cleaapp.domain.repository.ConnectivityProvider
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Observateur de connectivité pour le bandeau hors-ligne (#6).
 *
 * On ne se contente pas de `activeNetwork != null` : un Wi-Fi captif ou un
 * réseau sans accès Internet doit être annoncé hors ligne. L'état est réémis à
 * chaque changement de capacité pour que le bandeau disparaisse dès le retour
 * d'une connexion validée.
 */
class AndroidConnectivityProvider(
    context: Context
) : ConnectivityProvider {

    private val manager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    override val isOnline: Flow<Boolean> = callbackFlow {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(isOnlineNow())
            }

            override fun onLost(network: Network) {
                trySend(isOnlineNow())
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                trySend(isOnlineNow())
            }

            override fun onUnavailable() {
                trySend(false)
            }
        }

        trySend(isOnlineNow())
        runCatching { manager.registerDefaultNetworkCallback(callback) }
            .onFailure { trySend(false) }

        awaitClose {
            runCatching { manager.unregisterNetworkCallback(callback) }
        }
    }.distinctUntilChanged()

    private fun isOnlineNow(): Boolean {
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}
