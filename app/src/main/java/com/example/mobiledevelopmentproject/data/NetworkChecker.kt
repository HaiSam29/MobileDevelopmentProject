package com.example.mobiledevelopmentproject.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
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
        return hasWorkingInternet(capabilities)
    }

    // Meldt meteen of er nu internet is, en daarna telkens het verandert.
    // callbackFlow zet de callbacks van Android om in een Flow. awaitClose meldt de callback
    // weer af zodra niemand meer luistert (bv. als de ViewModel verdwijnt).
    fun observeOnline(): Flow<Boolean> = callbackFlow {
        val callback = object : ConnectivityManager.NetworkCallback() {
            // Komt meteen na het verbinden, en opnieuw zodra Android het internet gecontroleerd heeft.
            // Niet onAvailable: dan is die controle meestal nog niet klaar.
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                trySend(hasWorkingInternet(capabilities))
            }

            // Pas vanaf Android 8 volgt na onAvailable altijd onCapabilitiesChanged. Daarvoor kijken we zelf.
            override fun onAvailable(network: Network) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) trySend(isOnline())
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

    // INTERNET: het netwerk is bedoeld om op internet te gaan.
    // VALIDATED: Android heeft gecontroleerd dat er ook echt internet is. Dit is false bij bv. wifi
    // zonder werkend internet of een wifi waar je eerst nog moet aanmelden.
    private fun hasWorkingInternet(capabilities: NetworkCapabilities): Boolean =
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}
