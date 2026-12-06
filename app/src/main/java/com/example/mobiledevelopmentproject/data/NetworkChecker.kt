package com.example.mobiledevelopmentproject.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

// Kijkt of het toestel nu een internetverbinding heeft.
// Nodig vóór een schrijfactie naar Firestore: zonder internet zet Firestore die in een
// wachtrij en voert ze later toch uit, ook als de app al "geen internet" gemeld heeft.
class NetworkChecker(context: Context) {

    // applicationContext, zodat we geen Activity vasthouden.
    private val connectivityManager =
        context.applicationContext.getSystemService(ConnectivityManager::class.java)

    fun isOnline(): Boolean {
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    // Meldt meteen of er nu internet is, en daarna telkens het verandert.
    // callbackFlow zet de callbacks van Android om in een Flow. awaitClose meldt de callback
    // weer af zodra niemand meer luistert (bv. als de ViewModel verdwijnt).
    fun observeOnline(): Flow<Boolean> = callbackFlow {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(true)
            }

            override fun onLost(network: Network) {
                trySend(false)
            }
        }
        trySend(isOnline())
        // De "default" netwerkverbinding: die gebruikt de app ook zelf.
        connectivityManager.registerDefaultNetworkCallback(callback)
        awaitClose { connectivityManager.unregisterNetworkCallback(callback) }
    }.distinctUntilChanged()
}
