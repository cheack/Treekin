package app.familygem.geni.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * True while the device is known to have no network at all (airplane mode, no connection), false otherwise.
 * A connected network that cannot reach Geni counts as online: only a missing network is certain.
 * Emits false and stays quiet if the state cannot be read.
 */
fun offlineState(context: Context): Flow<Boolean> = callbackFlow {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    fun hasInternet(network: Network) = manager.getNetworkCapabilities(network)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

    @Suppress("DEPRECATION") // Other networks than the lost one: the active network is not updated yet inside onLost
    fun offline(without: Network? = null) = manager.allNetworks.none { it != without && hasInternet(it) }

    // Every state is read and sent under one lock: the snapshot taken after the registration and the callbacks cannot overwrite each other with an older state
    val lock = Any()
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { synchronized(lock) { trySend(false) } }
        override fun onLost(network: Network) { synchronized(lock) { trySend(offline(without = network)) } }
    }
    try {
        // Registered first: a network lost after this point reaches the callback, one lost before it is in the snapshot
        manager.registerNetworkCallback(NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), callback)
        synchronized(lock) { trySend(offline()) }
        awaitClose { manager.unregisterNetworkCallback(callback) }
    } catch (e: SecurityException) {
        trySend(false)
        awaitClose()
    }
}.distinctUntilChanged()
