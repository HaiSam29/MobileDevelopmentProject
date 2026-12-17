package com.example.mobiledevelopmentproject.ui.map

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.data.NetworkChecker
import com.example.mobiledevelopmentproject.data.location.ChosenLocation
import com.example.mobiledevelopmentproject.data.location.ChosenLocationRepository
import com.example.mobiledevelopmentproject.data.location.LocationPermissionStore
import com.example.mobiledevelopmentproject.data.location.LocationProvider
import com.example.mobiledevelopmentproject.data.location.LocationResult
import com.example.mobiledevelopmentproject.data.location.LocationSource
import com.example.mobiledevelopmentproject.data.model.MapPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val DEFAULT_ZOOM = 14.0

// Zoom 16 toont een paar straten rond de eigen locatie.
// internal: MapScreen zoomt ook bij de winkels nooit verder in dan dit.
internal const val MY_LOCATION_ZOOM = 16.0

// Wat het kaartscherm toont.
enum class LocationMode {
    // Uitleg waarom we de locatie vragen, met "Locatie toestaan" en "Zelf kiezen op de kaart".
    ASK,
    // De locatie wordt opgehaald.
    LOADING,
    // De kaart met de gekozen locatie: de eigen locatie als blauwe stip, of de gekozen pin.
    SHOW_LOCATION,
    // Toestemming is er, maar er is geen locatie (locatie staat uit of nog niet gevonden).
    UNAVAILABLE,
    // De pin-kaart: de klant zet of verplaatst zelf een pin.
    PICK_PIN,
    // Definitief geweigerd: Android toont het venster niet meer (scherm 13 in SCHERMEN.md).
    // Uitleg met "Open instellingen" en "Zelf kiezen op de kaart".
    DENIED_FOREVER
}

// Wat het scherm moet doen na een tik op "Locatie toestaan" of "Precieze locatie toestaan".
// De ViewModel beslist, het scherm voert enkel uit (een ViewModel kan zelf geen venster tonen).
enum class PermissionAction {
    // Het venster van Android tonen.
    REQUEST,
    // De app-instellingen openen: het venster komt niet meer.
    OPEN_SETTINGS,
    // Niets te doen: de ViewModel heeft het zelf afgehandeld.
    NONE
}

data class MapUiState(
    // Waar de kaart naar kijkt, zodat dat een rotatie overleeft.
    val mapCenter: MapPoint = MapPoint.ANTWERP,
    val mapZoom: Double = DEFAULT_ZOOM,
    val mode: LocationMode = LocationMode.ASK,
    // De eigen locatie, null zolang die er niet is.
    val myLocation: MapPoint? = null,
    // true bij toestemming "Bij benadering".
    val isApproximate: Boolean = false,
    // De pin op de pin-kaart, terwijl de klant hem zet of verplaatst.
    val pin: MapPoint? = null,
    // De bevestigde pin (na "Gebruik deze locatie"), getoond bij mode SHOW_LOCATION.
    val chosenPin: MapPoint? = null,
    // true als de toestemming geweigerd is: het scherm legt dan uit waarom de klant een pin zet.
    val permissionDenied: Boolean = false,
    // Waarom er geen locatie is, bij mode UNAVAILABLE.
    @StringRes val locationError: Int? = null,
    // Eenmalige opdracht: centreer de kaart op dit punt. Het scherm roept daarna onCentered() op.
    // Nodig omdat OsmMap mapCenter enkel gebruikt als startpositie.
    val centerOn: MapPoint? = null,
    // true na "Gebruik deze locatie", het scherm toont dan één keer een melding.
    val isPinSaved: Boolean = false,
    // Geen internet: de pin-kaart legt dan uit waarom de kaart leeg kan zijn.
    val isOffline: Boolean = false
)

// De ViewModel overleeft een rotatie, de MapView niet.
// Daarom staan de kaartpositie, de locatie en de pin hier en niet in de MapView.
class MapViewModel(
    private val locationProvider: LocationProvider,
    private val permissionStore: LocationPermissionStore,
    private val networkChecker: NetworkChecker
) : ViewModel() {

    private val _uiState = MutableStateFlow(MapUiState())
    val uiState: StateFlow<MapUiState> = _uiState.asStateFlow()

    // Het lopende ophalen van de locatie. Kiest de klant intussen "Zelf kiezen op de kaart",
    // dan stoppen we het, anders springt het scherm later toch naar de eigen locatie.
    private var locationJob: Job? = null

    // true zolang de toestemming definitief geweigerd is. Annuleert de klant de pin-kaart,
    // dan gaan we hiermee terug naar de uitleg van scherm 13 in plaats van de gewone uitleg.
    private var isDeniedForever = false

    // init loopt één keer: na een rotatie bestaat deze ViewModel nog.
    // We vragen hier nooit toestemming: dat gebeurt pas na een tik op "Locatie toestaan".
    init {
        val chosen = ChosenLocationRepository.location.value
        when {
            // Al een locatie gekozen (bv. eerder op dit scherm): die meteen tonen.
            chosen != null -> showChosenLocation(chosen)
            // Toestemming al eerder gegeven: geen uitleg nodig, meteen ophalen.
            locationProvider.hasAnyLocation() -> fetchMyLocation()
            // Anders blijft mode ASK: het scherm toont de uitleg.
            // Is de toestemming definitief geweigerd, dan past onScreenResumed dat meteen aan
            // (hier kunnen we dat nog niet weten, daarvoor is de Activity nodig).
        }

        viewModelScope.launch {
            networkChecker.observeOnline().collect { online ->
                _uiState.update { it.copy(isOffline = !online) }
            }
        }

        observeLocationEnabled()
    }

    // Zet de klant de locatie aan of uit via het snelmenu, dan komt er geen ON_RESUME.
    // Daarom luisteren we hier zelf, maar enkel zolang een scherm naar uiState kijkt
    // (collectAsStateWithLifecycle stopt op de achtergrond). Op de achtergrond geeft Android geen
    // locatie: ophalen zou dan ten onrechte "niet gevonden" geven.
    // collectLatest stopt het luisteren zodra er geen kijkers meer zijn.
    private fun observeLocationEnabled() {
        viewModelScope.launch {
            _uiState.subscriptionCount
                .map { count -> count > 0 }
                .distinctUntilChanged()
                .collectLatest { isVisible ->
                    if (isVisible) {
                        locationProvider.observeLocationEnabled().collect { onLocationEnabledChanged(it) }
                    }
                }
        }
    }

    private fun onLocationEnabledChanged(enabled: Boolean) {
        val state = _uiState.value
        if (enabled) {
            // Enkel als we op de locatie wachtten. Staat er al een locatie of pin, dan blijft die staan.
            if (isWaitingForLocationOn(state) && locationProvider.hasAnyLocation()) fetchMyLocation()
        } else if (state.mode == LocationMode.LOADING) {
            // Uitgezet tijdens het zoeken: meteen melden in plaats van te wachten tot de tijd om is.
            locationJob?.cancel()
            showUnavailable(R.string.error_location_off)
        }
    }

    // Het scherm toont "Locatie staat uit op je toestel".
    private fun isWaitingForLocationOn(state: MapUiState): Boolean =
        state.mode == LocationMode.UNAVAILABLE && state.locationError == R.string.error_location_off

    // canAskAgain komt overal van shouldShowRequestPermissionRationale(FINE) van de Activity:
    // false = Android toont het venster niet meer, óf we hebben nog nooit gevraagd.
    // Met permissionStore.hasAsked() houden we die twee uit elkaar.

    // Knop "Locatie toestaan" (uitleg) en "Mijn locatie" (Kaart).
    fun onAllowLocationClick(canAskAgain: Boolean): PermissionAction {
        return when {
            // De locatie wordt al opgehaald: een tweede tik doet niets.
            _uiState.value.mode == LocationMode.LOADING -> PermissionAction.NONE
            // Precies is er al: geen venster nodig.
            locationProvider.hasPreciseLocation() -> {
                fetchMyLocation()
                PermissionAction.NONE
            }
            // Eerste keer, of het venster kan nog komen.
            canAskAgain || !permissionStore.hasAsked() -> PermissionAction.REQUEST
            // Bij benadering, en het venster voor precies komt niet meer: dan de benaderde locatie.
            locationProvider.hasAnyLocation() -> {
                fetchMyLocation()
                PermissionAction.NONE
            }
            // Geweigerd en het venster komt niet meer.
            else -> {
                showDeniedForever()
                PermissionAction.NONE
            }
        }
    }

    // Knop "Precieze locatie toestaan" in de melding bij benadering.
    // Komt het venster niet meer, dan kan de klant het enkel nog in de app-instellingen aanzetten.
    fun onAllowPreciseClick(canAskAgain: Boolean): PermissionAction {
        return when {
            // De locatie wordt al opgehaald: een tweede tik doet niets.
            _uiState.value.mode == LocationMode.LOADING -> PermissionAction.NONE
            locationProvider.hasPreciseLocation() -> {
                fetchMyLocation()
                PermissionAction.NONE
            }
            canAskAgain || !permissionStore.hasAskedPrecise() -> PermissionAction.REQUEST
            else -> PermissionAction.OPEN_SETTINGS
        }
    }

    // Het resultaat van de vraag om toestemming. Het scherm vraagt FINE en COARSE samen.
    // fine = "Precies", enkel coarse = "Bij benadering", geen van beide = geweigerd.
    fun onPermissionResult(fine: Boolean, coarse: Boolean, canAskAgain: Boolean) {
        // Was het venster vóór deze vraag al eens beantwoord? Zo telt de eerste weigering nooit als definitief.
        val askedBefore = permissionStore.hasAsked()
        // Enkel onthouden als de klant echt geantwoord heeft: toegestaan, of geweigerd
        // (dan wordt canAskAgain true). Tikt de klant het venster weg, dan blijft canAskAgain false
        // en telt het niet: anders zou de volgende tik ten onrechte "definitief geweigerd" geven.
        if (fine || coarse || canAskAgain) {
            permissionStore.markAsked()
        }
        // Enkel "Bij benadering" en canAskAgain true: de klant weigerde de stap naar precies.
        // Bij de eerste keer "Bij benadering" is canAskAgain false, dat telt dus niet.
        if (coarse && !fine && canAskAgain) {
            permissionStore.markAskedPrecise()
        }

        when {
            fine || coarse -> fetchMyLocation()
            askedBefore && !canAskAgain -> showDeniedForever()
            else -> showPinPicker(permissionDenied = true)
        }
    }

    // Het scherm wordt (opnieuw) zichtbaar: bij het openen van de tab, na een rotatie,
    // en als de klant terugkomt uit de instellingen.
    // Is de toestemming of de locatie van het toestel intussen veranderd, dan werken we het scherm bij. Anders blijft alles zoals het was.
    fun onScreenResumed(canAskAgain: Boolean) {
        // Eerst: is een eerder gegeven toestemming ingetrokken, dan is ze niet "definitief geweigerd".
        permissionStore.onPermissionState(
            hasAny = locationProvider.hasAnyLocation(),
            hasPrecise = locationProvider.hasPreciseLocation(),
            canAskAgain = canAskAgain
        )

        val state = _uiState.value
        val chosen = ChosenLocationRepository.location.value
        val waitingForPermission = state.mode == LocationMode.ASK ||
            state.mode == LocationMode.DENIED_FOREVER ||
            (state.mode == LocationMode.PICK_PIN && state.permissionDenied)

        // De locatie van het toestel stond uit en staat nu weer aan. Enkel bij die fout: bij "niet gevonden"
        // zou elke rotatie opnieuw beginnen zoeken.
        val isLocationBackOn = isWaitingForLocationOn(state) && locationProvider.isLocationEnabled()

        when {
            // Toestemming gegeven in de instellingen: meteen de eigen locatie.
            locationProvider.hasAnyLocation() && waitingForPermission -> fetchMyLocation()
            locationProvider.hasAnyLocation() && isLocationBackOn -> fetchMyLocation()
            // Van "Bij benadering" naar "Precies" gezet in de instellingen.
            locationProvider.hasPreciseLocation() && chosen?.source == LocationSource.APPROXIMATE -> fetchMyLocation()
            // Na een herstart weet init niet dat het venster niet meer komt: hier wel.
            !locationProvider.hasAnyLocation() && state.mode == LocationMode.ASK &&
                permissionStore.hasAsked() && !canAskAgain -> showDeniedForever()
        }
    }

    // Terugknop op het scherm "Locatie staat uit" (Kaart): is er al een locatie, dan die weer tonen.
    fun onDeniedForeverBack() {
        val chosen = ChosenLocationRepository.location.value ?: return
        showChosenLocation(chosen)
    }

    // Knop "Opnieuw proberen" als er geen locatie was.
    fun onRetryLocation() {
        fetchMyLocation()
    }

    // Knop "Zelf kiezen op de kaart" (uitleg, Kaart) en "Wijzig" (Ontdekken).
    // Werkt ook met toestemming. Is er al een locatie, dan start de pin daar.
    fun onChooseOnMap() {
        val chosen = ChosenLocationRepository.location.value
        if (chosen != null) {
            _uiState.update { it.copy(pin = chosen.point, mapCenter = chosen.point, mapZoom = MY_LOCATION_ZOOM) }
        }
        // Bij definitief geweigerd tonen we op de pin-kaart waarom de klant zelf kiest.
        showPinPicker(permissionDenied = isDeniedForever)
    }

    // Annuleren op de pin-kaart (pijl terug of de terugknop van het toestel).
    // Er verandert niets: is er al een locatie, dan tonen we die opnieuw.
    // Anders gaan we terug naar de uitleg, waar de klant alsnog toestemming kan geven.
    fun onPickPinBack() {
        val chosen = ChosenLocationRepository.location.value
        if (chosen != null) {
            showChosenLocation(chosen)
        } else {
            val mode = if (isDeniedForever) LocationMode.DENIED_FOREVER else LocationMode.ASK
            _uiState.update { it.copy(mode = mode, permissionDenied = false) }
        }
    }

    // Opgeroepen na een tik op de kaart of als de pin losgelaten wordt.
    fun onPinPlaced(point: MapPoint) {
        _uiState.update { it.copy(pin = point) }
    }

    // Knop "Gebruik deze locatie": de pin wordt de gekozen locatie voor de hele app.
    // Daarna sluit de pin-kaart en tonen Ontdekken en Kaart die pin.
    fun onUsePin() {
        val pin = _uiState.value.pin ?: return
        val chosen = ChosenLocation(pin, LocationSource.PIN)
        ChosenLocationRepository.set(chosen)
        showChosenLocation(chosen)
        _uiState.update { it.copy(isPinSaved = true) }
    }

    // Het scherm heeft de melding "locatie opgeslagen" getoond.
    fun onPinSavedMessageShown() {
        _uiState.update { it.copy(isPinSaved = false) }
    }

    // Het scherm heeft de kaart gecentreerd.
    fun onCentered() {
        _uiState.update { it.copy(centerOn = null) }
    }

    // De kaart meldt waar ze naar kijkt wanneer het scherm pauzeert (bv. bij een rotatie).
    fun onMapPositionChange(latitude: Double, longitude: Double, zoom: Double) {
        _uiState.update { it.copy(mapCenter = MapPoint(latitude, longitude), mapZoom = zoom) }
    }

    private fun fetchMyLocation() {
        isDeniedForever = false
        _uiState.update { it.copy(mode = LocationMode.LOADING, locationError = null, permissionDenied = false) }

        locationJob?.cancel()
        locationJob = viewModelScope.launch {
            when (val result = locationProvider.getCurrentLocation()) {
                is LocationResult.Found -> {
                    val source = if (result.approximate) LocationSource.APPROXIMATE else LocationSource.PRECISE
                    val chosen = ChosenLocation(result.point, source)
                    ChosenLocationRepository.set(chosen)
                    showChosenLocation(chosen)
                }
                LocationResult.LocationOff -> showUnavailable(R.string.error_location_off)
                LocationResult.NotFound -> showUnavailable(R.string.error_location_not_found)
                // Toestemming intussen ingetrokken: de klant kan nog altijd een pin zetten.
                LocationResult.NoPermission -> showPinPicker(permissionDenied = true)
            }
        }
    }

    // Toont een locatie uit ChosenLocationRepository op de kaart:
    // een eigen locatie als blauwe stip, een gekozen pin als pin.
    // Zo staat er altijd maar één van de twee: de locatie waarmee de app rekent.
    private fun showChosenLocation(chosen: ChosenLocation) {
        val isPin = chosen.source == LocationSource.PIN
        _uiState.update {
            it.copy(
                mode = LocationMode.SHOW_LOCATION,
                myLocation = if (isPin) null else chosen.point,
                chosenPin = if (isPin) chosen.point else null,
                isApproximate = chosen.source == LocationSource.APPROXIMATE,
                permissionDenied = false,
                locationError = null,
                mapCenter = chosen.point,
                mapZoom = MY_LOCATION_ZOOM,
                centerOn = chosen.point
            )
        }
    }

    private fun showDeniedForever() {
        locationJob?.cancel()
        isDeniedForever = true
        _uiState.update {
            it.copy(mode = LocationMode.DENIED_FOREVER, permissionDenied = false, locationError = null)
        }
    }

    private fun showUnavailable(@StringRes error: Int) {
        _uiState.update { it.copy(mode = LocationMode.UNAVAILABLE, locationError = error) }
    }

    private fun showPinPicker(permissionDenied: Boolean) {
        locationJob?.cancel()
        _uiState.update {
            it.copy(mode = LocationMode.PICK_PIN, permissionDenied = permissionDenied, locationError = null)
        }
    }

    companion object {
        // LocationProvider heeft een Context nodig. We geven de Application mee: die leeft
        // even lang als de app. Een Activity zou na een rotatie al weg zijn, terwijl deze
        // ViewModel dan nog bestaat.
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY])
                MapViewModel(
                    locationProvider = LocationProvider(application),
                    permissionStore = LocationPermissionStore(application),
                    networkChecker = NetworkChecker(application)
                )
            }
        }
    }
}
