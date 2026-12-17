package com.example.mobiledevelopmentproject.ui.map

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.data.BagRepository
import com.example.mobiledevelopmentproject.data.NetworkChecker
import com.example.mobiledevelopmentproject.data.location.ChosenLocation
import com.example.mobiledevelopmentproject.data.location.ChosenLocationRepository
import com.example.mobiledevelopmentproject.data.location.LocationSource
import com.example.mobiledevelopmentproject.data.model.Bag
import com.example.mobiledevelopmentproject.data.model.MapPoint
import com.example.mobiledevelopmentproject.data.model.isAvailable
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
// Firestore heeft ook een klasse GeoPoint (bag.location). Met een alias is duidelijk welke we bedoelen.
import org.osmdroid.util.GeoPoint as OsmGeoPoint

// Om de minuut kijken we opnieuw welke ophaalvensters voorbij zijn (zoals in de lijst).
private const val TICK_MS = 60_000L

// Zo lang tonen we "laden" nadat het internet terugkomt, als Firestore intussen niets stuurt.
private const val SERVER_WAIT_MS = 5_000L

private const val METERS_PER_KM = 1000.0

// Bij het openen tonen we de dichtste winkel, en hooguit twee andere die niet te ver liggen.
private const val EXTRA_STORES_TO_SHOW = 2
private const val MAX_EXTRA_STORE_KM = 10.0

// Eén pakket in de bottom sheet. Zonder foto: die is hier niet nodig.
data class MapBag(
    val bagId: String,
    val title: String,
    val price: Double,
    val quantityLeft: Int
)

// Eén winkel op de kaart, met haar beschikbare pakketten.
// Naam en ligging komen uit de pakketten zelf (kopie van de winkel), zo hoeven we
// de winkels niet apart op te vragen.
data class MapStore(
    val storeId: String,
    val storeName: String,
    val point: MapPoint,
    val distanceKm: Double,
    val bags: List<MapBag>
)

data class StoreMapUiState(
    // true tot de eerste lijst van Firestore binnen is.
    val isLoading: Boolean = true,
    // Enkel winkels met minstens één beschikbaar pakket, de dichtste eerst.
    val stores: List<MapStore> = emptyList(),
    // De winkel waarvan het kaartje open staat, of null. Een id en geen MapStore:
    // zo toont het kaartje altijd de nieuwste gegevens uit stores.
    val selectedStoreId: String? = null,
    // true als de bottom sheet met de pakketten van de gekozen winkel open is.
    val isSheetOpen: Boolean = false,
    val isOffline: Boolean = false,
    @StringRes val error: Int? = null,
    // Eenmalige opdracht: zoom zo dat al deze punten in beeld zijn. Het scherm roept daarna onPointsShown() op.
    val showPoints: List<MapPoint>? = null
) {
    // Geen internet en geen winkels uit de cache: we weten dan niet of er winkels zijn,
    // dus het scherm mag niet "Geen winkels" tonen (zelfde regel als in Ontdekken).
    val showNoInternet: Boolean
        get() = isOffline && !isLoading && stores.isEmpty()

    // Het aantal winkels, of null als we het nog niet weten (laden, geen internet, fout).
    // Anders stond er "0 winkels" naast "Geen internet".
    val knownStoreCount: Int?
        get() = if (stores.isEmpty() && (isLoading || isOffline || error != null)) null else stores.size

    // De gekozen winkel, of null als ze intussen geen pakketten meer heeft.
    val selectedStore: MapStore?
        get() = stores.firstOrNull { it.storeId == selectedStoreId }
}

// De punten die bij het openen in beeld moeten zijn: de locatie, de dichtste winkel (hoe ver ook)
// en hooguit twee andere binnen 10 km. Niet alle winkels: één winkel aan de andere kant van het land
// zou de kaart anders heel ver uitzoomen. stores is al gesorteerd op afstand.
internal fun pointsToShow(location: MapPoint, stores: List<MapStore>): List<MapPoint> {
    val others = stores.drop(1).filter { it.distanceKm <= MAX_EXTRA_STORE_KM }.take(EXTRA_STORES_TO_SHOW)
    return listOf(location) + (stores.take(1) + others).map { it.point }
}

// ViewModel van de winkels op de Kaart-tab (K4, K5).
// De locatie zelf (eigen locatie, pin) blijft in MapViewModel, deze ViewModel doet enkel de winkels.
// Staat de selectie hier, dan blijft het kaartje open na een rotatie.
class StoreMapViewModel(
    private val bagRepository: BagRepository,
    private val networkChecker: NetworkChecker
) : ViewModel() {

    private val _uiState = MutableStateFlow(StoreMapUiState())
    val uiState: StateFlow<StoreMapUiState> = _uiState.asStateFlow()

    // Het lopende volgen van de pakketten, zodat "Opnieuw proberen" het kan herstarten.
    private var storesJob: Job? = null

    // Het wachten op Firestore nadat het internet terugkwam, zie waitForServer.
    private var waitJob: Job? = null

    // De locatie waarvoor we de kaart al op de winkels ingezoomd hebben, zie pointsToShowOnce.
    private var shownLocation: ChosenLocation? = null

    // true zodra de klant zelf een plek op de kaart koos (verschuiven, zoomen of "Mijn locatie").
    // Dan zoomen we na een rotatie niet opnieuw op de winkels.
    private var movedByUser = false

    init {
        observeStores()
        observeNetwork()
    }

    // Geen internet: Firestore geeft dan de laatst bekende pakketten, die kunnen verouderd zijn.
    // Komt het internet terug terwijl er niets te zien is, dan tonen we opnieuw dat we laden.
    private fun observeNetwork() {
        viewModelScope.launch {
            networkChecker.observeOnline().collect { online ->
                val previous = _uiState.value
                _uiState.update { it.copy(isOffline = !online) }

                if (online && previous.isOffline) {
                    when {
                        // Na een fout is de Flow gestopt: opnieuw starten.
                        previous.error != null -> onRetry()
                        previous.stores.isEmpty() && !previous.isLoading -> waitForServer()
                    }
                }
            }
        }
    }

    // De snapshots() lopen nog en sturen de winkels vanzelf zodra Firestore weer verbonden is.
    // Dat duurt iets langer dan bij Android zelf: zonder "laden" stond er intussen ten onrechte
    // "Geen winkels". Komt er niets binnen de tijd, dan zijn er echt geen winkels.
    private fun waitForServer() {
        _uiState.update { it.copy(isLoading = true) }
        waitJob?.cancel()
        waitJob = viewModelScope.launch {
            delay(SERVER_WAIT_MS)
            _uiState.update { it.copy(isLoading = false) }
        }
    }

    // Tik op een marker. Nog eens op dezelfde marker tikken sluit het kaartje.
    fun onStoreClick(storeId: String) {
        _uiState.update {
            val newId = if (it.selectedStoreId == storeId) null else storeId
            it.copy(selectedStoreId = newId, isSheetOpen = false)
        }
    }

    // Tik op een lege plek van de kaart: het kaartje sluit.
    fun onMapTap() {
        _uiState.update { it.copy(selectedStoreId = null, isSheetOpen = false) }
    }

    // Knop "Bekijk" bij meerdere pakketten: de bottom sheet opent.
    // Bij één pakket navigeert het scherm meteen, dan komt het hier niet.
    fun onShowBags() {
        _uiState.update { it.copy(isSheetOpen = true) }
    }

    // De bottom sheet is gesloten (weggeveegd of een pakket gekozen).
    fun onSheetClosed() {
        _uiState.update { it.copy(isSheetOpen = false) }
    }

    // Het scherm heeft de kaart ingezoomd op showPoints.
    fun onPointsShown() {
        _uiState.update { it.copy(showPoints = null) }
    }

    // De klant verschoof of zoomde zelf, of koos "Mijn locatie".
    fun onMapMovedByUser() {
        movedByUser = true
    }

    // Er is een nieuwe kaart, bv. na een rotatie. De kaart heeft nu andere afmetingen,
    // dus we zoomen opnieuw passend, zolang de klant de kaart niet zelf verschoof.
    // De allereerste keer zijn er nog geen winkels: dan doet pointsToShowOnce het.
    fun onMapCreated() {
        val location = shownLocation ?: return
        val stores = _uiState.value.stores
        if (movedByUser || stores.isEmpty()) return
        _uiState.update { it.copy(showPoints = pointsToShow(location.point, stores)) }
    }

    fun onRetry() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        observeStores()
    }

    // K5, realtime: snapshots() stuurt een nieuwe lijst telkens een pakket verandert.
    // combine rekent opnieuw als de pakketten, de locatie of de minuut verandert.
    private fun observeStores() {
        storesJob?.cancel()
        waitJob?.cancel()
        storesJob = viewModelScope.launch {
            combine(
                bagRepository.observeAvailableBags(),
                ChosenLocationRepository.location,
                minuteTicker()
            ) { bags, location, now ->
                location to toStores(bags, location, now)
            }
                // Een fout van Firestore stopt de Flow. "Opnieuw proberen" start alles opnieuw.
                .catch {
                    _uiState.update { it.copy(isLoading = false, error = R.string.error_bags_load_failed) }
                }
                .collect { (location, stores) ->
                    val newPoints = pointsToShowOnce(location, stores)
                    _uiState.update { state ->
                        // Heeft de gekozen winkel geen pakketten meer, dan sluiten kaartje en sheet.
                        val stillThere = stores.any { it.storeId == state.selectedStoreId }
                        state.copy(
                            isLoading = false,
                            error = null,
                            stores = stores,
                            showPoints = newPoints ?: state.showPoints,
                            selectedStoreId = if (stillThere) state.selectedStoreId else null,
                            isSheetOpen = state.isSheetOpen && stillThere
                        )
                    }
                }
        }
    }

    // Geeft enkel punten de eerste keer dat er winkels zijn, en opnieuw na een nieuwe pin. Anders null:
    // bij elke wijziging in Firestore opnieuw zoomen zou de kaart onder de vingers van de klant verschuiven.
    // Na "Mijn locatie" niet: die knop zoomt zelf in op de eigen locatie (MapViewModel).
    private fun pointsToShowOnce(location: ChosenLocation?, stores: List<MapStore>): List<MapPoint>? {
        if (location == null || stores.isEmpty()) return null
        val isFirstTime = shownLocation == null
        val isNewPin = location.source == LocationSource.PIN && location != shownLocation
        shownLocation = location
        if (!isFirstTime && !isNewPin) return null
        // Nieuwe startpositie: een eerdere verschuiving telt niet meer.
        movedByUser = false
        return pointsToShow(location.point, stores)
    }

    // Van alle pakketten naar één winkel per storeId.
    private fun toStores(bags: List<Bag>, location: ChosenLocation?, now: Long): List<MapStore> {
        // Zonder locatie geen afstanden. Dat is geen fout: het scherm toont dan de locatie-flow.
        if (location == null) return emptyList()
        val customerPoint = OsmGeoPoint(location.point.latitude, location.point.longitude)

        return bags
            // Dezelfde regel als de lijst in Ontdekken.
            .filter { it.isAvailable(now) }
            .groupBy { it.storeId }
            .map { (storeId, storeBags) ->
                // Alle pakketten van een winkel hebben dezelfde naam en ligging (StoreRepository
                // werkt ze samen bij), dus het eerste pakket volstaat.
                val first = storeBags.first()
                val storePoint = OsmGeoPoint(first.location.latitude, first.location.longitude)
                MapStore(
                    storeId = storeId,
                    storeName = first.storeName,
                    point = MapPoint(first.location.latitude, first.location.longitude),
                    // Zelfde berekening als de lijst: meter in vogelvlucht, omgezet naar km.
                    distanceKm = customerPoint.distanceToAsDouble(storePoint) / METERS_PER_KM,
                    bags = storeBags
                        .sortedBy { it.pickupEnd }
                        .map { MapBag(it.id, it.title, it.price, it.quantityLeft) }
                )
            }
            .sortedBy { it.distanceKm }
    }

    // Geeft meteen het huidige tijdstip, en daarna elke minuut opnieuw: Firestore stuurt
    // niets als een ophaalvenster voorbij gaat, want het document zelf verandert niet.
    private fun minuteTicker(): Flow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(TICK_MS)
        }
    }

    companion object {
        // NetworkChecker heeft een Context nodig: de Application, die leeft even lang als de app.
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY])
                StoreMapViewModel(BagRepository(), NetworkChecker(application))
            }
        }
    }
}
