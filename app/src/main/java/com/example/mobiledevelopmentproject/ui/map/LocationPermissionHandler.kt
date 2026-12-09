package com.example.mobiledevelopmentproject.ui.map

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

// FINE en COARSE altijd samen vragen: dan kiest de gebruiker zelf tussen precies en benadering.
val LOCATION_PERMISSIONS = arrayOf(
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION
)

// De knoppen die een scherm nodig heeft om toestemming te vragen.
class LocationPermissionActions(
    val onAllowLocation: () -> Unit,
    val onAllowPrecise: () -> Unit,
    val onOpenSettings: () -> Unit
)

// Gedeeld door Ontdekken en Kaart, zodat de code voor toestemming er maar één keer staat.
// Hier staat enkel wat een ViewModel niet kan: het venster tonen, de instellingen openen en
// shouldShowRequestPermissionRationale lezen (die hebben een Activity nodig).
// Wát er moet gebeuren, beslist de MapViewModel.
@Composable
fun rememberLocationPermissionActions(viewModel: MapViewModel): LocationPermissionActions {
    val activity = LocalActivity.current

    // false = het venster komt niet meer, óf we hebben nog nooit gevraagd (de ViewModel weet welke).
    // FINE volstaat: zonder toestemming hebben FINE en COARSE dezelfde status,
    // en bij "Bij benadering" gaat het net om FINE.
    fun canAskAgain(): Boolean =
        activity?.shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION) == true

    // Activity Result API: Android toont het venster en geeft per permissie terug of ze toegestaan is.
    // Bij "Bij benadering" is enkel COARSE true. De launcher wordt na een rotatie opnieuw
    // geregistreerd, het antwoord komt dus altijd aan.
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        viewModel.onPermissionResult(
            fine = result[Manifest.permission.ACCESS_FINE_LOCATION] == true,
            coarse = result[Manifest.permission.ACCESS_COARSE_LOCATION] == true,
            canAskAgain = canAskAgain()
        )
    }

    // Bij elke ON_RESUME (tab geopend, rotatie, terug uit de instellingen) de toestemming opnieuw bekijken.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onScreenResumed(canAskAgain())
    }

    fun perform(action: PermissionAction) {
        when (action) {
            PermissionAction.REQUEST -> launcher.launch(LOCATION_PERMISSIONS)
            PermissionAction.OPEN_SETTINGS -> openAppSettings(activity)
            PermissionAction.NONE -> Unit
        }
    }

    return LocationPermissionActions(
        onAllowLocation = { perform(viewModel.onAllowLocationClick(canAskAgain())) },
        onAllowPrecise = { perform(viewModel.onAllowPreciseClick(canAskAgain())) },
        onOpenSettings = { openAppSettings(activity) }
    )
}

// Opent de instellingen van deze app (met daarin Machtigingen › Locatie).
private fun openAppSettings(activity: Activity?) {
    if (activity == null) return
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", activity.packageName, null)
    )
    activity.startActivity(intent)
}
