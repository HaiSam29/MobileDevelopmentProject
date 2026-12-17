package com.example.mobiledevelopmentproject.ui.bagdetail

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.data.AuthRepository
import com.example.mobiledevelopmentproject.data.BagRepository
import com.example.mobiledevelopmentproject.data.FavoriteRepository
import com.example.mobiledevelopmentproject.data.NetworkChecker
import com.example.mobiledevelopmentproject.data.OrderRepository
import com.example.mobiledevelopmentproject.data.PhotoEncoder
import com.example.mobiledevelopmentproject.data.ReservationRepository
import com.example.mobiledevelopmentproject.data.StoreRepository
import com.example.mobiledevelopmentproject.data.local.AppDatabase
import com.example.mobiledevelopmentproject.data.location.ChosenLocation
import com.example.mobiledevelopmentproject.data.location.ChosenLocationRepository
import com.example.mobiledevelopmentproject.data.model.Bag
import com.example.mobiledevelopmentproject.data.model.Reservation
import com.example.mobiledevelopmentproject.data.model.Store
import com.example.mobiledevelopmentproject.data.model.StoreCategory
import com.google.firebase.FirebaseException
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.withContext
// Firestore heeft ook een klasse GeoPoint (bag.location). Met een alias is duidelijk welke we bedoelen.
import org.osmdroid.util.GeoPoint as OsmGeoPoint

// Naam van het argument in de route bag_detail/{bagId}, ook gebruikt in AppNavHost.
const val BAG_ID_ARG = "bagId"

// Om de minuut kijken we opnieuw of het ophaalvenster voorbij is.
private const val TICK_MS = 60_000L
private const val METERS_PER_KM = 1000.0

// Waarom een pakket niet meer gereserveerd kan worden.
enum class UnavailableReason(@StringRes val message: Int) {
    SOLD_OUT(R.string.bag_detail_sold_out),
    EXPIRED(R.string.bag_detail_expired),
    INACTIVE(R.string.bag_detail_inactive)
}

data class BagDetailUiState(
    // true tot het pakket voor het eerst binnen is.
    val isLoading: Boolean = true,
    // Geen internet of laden mislukt. Het scherm toont dan "Opnieuw proberen".
    @StringRes val error: Int? = null,
    // Het document bestaat niet meer: de handelaar heeft het pakket verwijderd.
    val isDeleted: Boolean = false,
    val bag: Bag? = null,
    // De gedecodeerde foto, of null: dan toont het scherm de placeholder.
    val photo: ImageBitmap? = null,
    // Uit de winkel (stores/{storeId}). null zolang de winkel niet geladen is.
    @StringRes val categoryLabel: Int? = null,
    val address: String? = null,
    // true als de winkel niet geladen kon worden: het scherm toont "Adres niet beschikbaar".
    val addressFailed: Boolean = false,
    // null als de klant nog geen locatie heeft.
    val distanceKm: Double? = null,
    // null: het pakket is beschikbaar en kan gereserveerd worden.
    val unavailableReason: UnavailableReason? = null,
    // Geen internet: het scherm toont de laatst bekende gegevens (uit de cache van Firestore).
    val isOffline: Boolean = false,
    // K12 (Mohamed): true als de winkel van dit pakket een favoriet is (gevuld hartje).
    val isFavorite: Boolean = false,
    // K8 (Mohamed): het gekozen aantal, tussen 1 en quantityLeft. In de ViewModel, dus het blijft bij een rotatie.
    val quantity: Int = 1,
    // K8 (Mohamed): true terwijl de transactie loopt: knop uit + spinner,
    // zodat twee keer tikken geen twee reservaties maakt.
    val isReserving: Boolean = false,
    // K8 (Mohamed): foutmelding na een mislukte reservatie, of null.
    @StringRes val reserveError: Int? = null,
    // K8 (Mohamed): de zojuist gemaakte reservatie: het scherm toont dan de bevestiging.
    // K9 toont hier later de ophaalcode uit.
    val reservation: Reservation? = null
) {
    // Het pakket kon niet geladen worden omdat er geen internet is: het scherm toont NoInternetState.
    val showNoInternet: Boolean
        get() = error == R.string.error_no_internet
}

// ViewModel van het detailscherm van een pakket (K7).
// Volgt het pakket realtime, zodat "Nog 3 over" meteen bijwerkt als iemand reserveert.
// Alles zit hier en niet in het scherm, dus het blijft bewaard bij een rotatie.
class BagDetailViewModel(
    savedStateHandle: SavedStateHandle,
    private val networkChecker: NetworkChecker,
    private val bagRepository: BagRepository = BagRepository(),
    private val storeRepository: StoreRepository = StoreRepository(),
    // K12 (Mohamed): favorieten in Room, voor het hartje.
    private val favoriteRepository: FavoriteRepository,
    // K8 (Mohamed): voor de transactie en de ingelogde klant. Met standaardwaarde,
    // daarom hoeft de Factory onderaan niet te veranderen.
    private val reservationRepository: ReservationRepository = ReservationRepository(),
    private val authRepository: AuthRepository = AuthRepository(),
    // K10 (Mohamed): om een nieuwe reservatie meteen in Room te bewaren, voor Bestellingen.
    private val orderRepository: OrderRepository
) : ViewModel() {

    // Navigation zet de argumenten van de route in de SavedStateHandle.
    private val bagId: String = checkNotNull(savedStateHandle[BAG_ID_ARG])

    private val _uiState = MutableStateFlow(BagDetailUiState())
    val uiState: StateFlow<BagDetailUiState> = _uiState.asStateFlow()

    private var bagJob: Job? = null

    // Welke Base64-tekst al gedecodeerd is: enkel een nieuwe foto wordt opnieuw gedecodeerd.
    private var decodedPhotoBase64: String? = null

    // Van welke winkel het adres al geladen is (of geladen wordt).
    private var loadedStoreId: String? = null

    // K12 (Mohamed): de geladen winkel, voor de naam en categorie van een nieuwe favoriet.
    private var loadedStore: Store? = null

    // K12 (Mohamed): voor welke winkel we het hartje al volgen, zodat het maar één keer start.
    private var favoriteStoreId: String? = null

    init {
        observeBag()
        observeNetwork()
    }

    // Knop "Opnieuw proberen" na een fout.
    fun onRetry() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        observeBag()
    }

    // combine rekent opnieuw als óf het pakket, óf de locatie van de klant, óf de minuut verandert.
    private fun observeBag() {
        // Eerst de oude stoppen, anders luisteren er twee tegelijk naar Firestore.
        bagJob?.cancel()
        bagJob = viewModelScope.launch {
            combine(
                bagRepository.observeBag(bagId),
                ChosenLocationRepository.location,
                minuteTicker()
            ) { bag, location, now -> BagUpdate(bag, location, now) }
                // Een fout van Firestore stopt de Flow, daarom start "Opnieuw proberen" alles opnieuw.
                .catch { showError() }
                .collect { update -> onBagUpdate(update) }
        }
    }

    // Houdt bij of er internet is, voor de melding bovenaan.
    // Komt het internet terug na een fout, dan proberen we vanzelf opnieuw.
    private fun observeNetwork() {
        viewModelScope.launch {
            networkChecker.observeOnline().collect { online ->
                val previous = _uiState.value
                _uiState.update { it.copy(isOffline = !online) }
                if (online && previous.error != null) {
                    onRetry()
                } else if (online && previous.addressFailed) {
                    // Het pakket kwam uit de cache, maar het adres van de winkel lukte niet.
                    previous.bag?.let { loadStore(it.storeId) }
                }
            }
        }
    }

    private suspend fun onBagUpdate(update: BagUpdate) {
        val bag = update.bag
        if (bag == null) {
            // Zonder internet krijg je ook null als het pakket niet in de cache zit.
            // Dan is het niet verwijderd, maar konden we het gewoon niet ophalen.
            if (networkChecker.isOnline()) {
                _uiState.update { it.copy(isLoading = false, error = null, isDeleted = true) }
            } else {
                showError()
            }
            return
        }

        _uiState.update {
            it.copy(
                isLoading = false,
                error = null,
                isDeleted = false,
                bag = bag,
                distanceKm = distanceKm(bag, update.location),
                unavailableReason = unavailableReason(bag, update.now),
                // K8 (Mohamed): realtime bijstellen. Reserveert iemand anders intussen en daalt
                // quantityLeft onder het gekozen aantal, dan zakt het aantal mee (minimum 1).
                // Bv. de klant kiest 3, iemand anders koopt er 2: het aantal springt naar 1.
                quantity = it.quantity.coerceAtMost(bag.quantityLeft).coerceAtLeast(1)
            )
        }
        loadStore(bag.storeId)
        observeFavorite(bag.storeId) // K12 (Mohamed)
        decodePhoto(bag.photoBase64)
    }

    // K12 (Mohamed): volgt in Room of deze winkel een favoriet is.
    // Room stuurt zelf een nieuwe waarde als de tabel verandert, ook als de klant
    // de winkel in de tab Favorieten verwijdert.
    private fun observeFavorite(storeId: String) {
        if (storeId == favoriteStoreId) return
        favoriteStoreId = storeId
        viewModelScope.launch {
            favoriteRepository.observeIsFavorite(storeId).collect { isFavorite ->
                _uiState.update { it.copy(isFavorite = isFavorite) }
            }
        }
    }

    // Hartje (K12): wisselt tussen favoriet en niet-favoriet. Enkel lokaal in Room, dus ook zonder internet.
    fun onFavoriteClick() {
        val state = _uiState.value
        val bag = state.bag ?: return
        viewModelScope.launch {
            if (state.isFavorite) {
                favoriteRepository.remove(bag.storeId)
            } else {
                favoriteRepository.add(
                    storeId = bag.storeId,
                    name = loadedStore?.name ?: bag.storeName,
                    category = loadedStore?.category.orEmpty(),
                    address = state.address.orEmpty()
                )
            }
        }
    }

    // K8 (Mohamed): knop "+". Nooit meer dan er nog over is.
    fun onIncreaseQuantity() {
        val quantityLeft = _uiState.value.bag?.quantityLeft ?: return
        _uiState.update {
            it.copy(quantity = (it.quantity + 1).coerceAtMost(quantityLeft), reserveError = null)
        }
    }

    // K8 (Mohamed): knop "–". Nooit minder dan 1.
    fun onDecreaseQuantity() {
        _uiState.update {
            it.copy(quantity = (it.quantity - 1).coerceAtLeast(1), reserveError = null)
        }
    }

    // K8 (Mohamed): knop "Reserveer".
    // De transactie verlaagt quantityLeft in Firestore. Omdat dit scherm het pakket al realtime volgt
    // (observeBag met snapshots()), springt "Nog 3 over" vanzelf naar "Nog 1 over", zonder extra code.
    fun onReserveClick() {
        val state = _uiState.value
        val bag = state.bag ?: return
        // Al bezig (dubbel tikken) of het pakket kan niet gereserveerd worden: niets doen.
        if (state.isReserving || state.unavailableReason != null) return

        // Een transactie werkt niet offline: Firestore moet het pakket op de server lezen.
        // Daarom meteen een duidelijke melding in plaats van te wachten op een fout.
        if (!networkChecker.isOnline()) {
            _uiState.update { it.copy(reserveError = R.string.error_no_internet) }
            return
        }

        val customerId = authRepository.currentUserId()
        if (customerId == null) {
            _uiState.update { it.copy(reserveError = R.string.error_general) }
            return
        }

        val quantity = state.quantity
        _uiState.update { it.copy(isReserving = true, reserveError = null) }
        viewModelScope.launch {
            // De naam komt bij de handelaar in "Mijn pakketten" (H5).
            // Reserveren mag niet mislukken omdat de naam niet geladen kan worden: dan blijft hij leeg.
            val customerName = try {
                authRepository.getUserRole().name
            } catch (e: FirebaseException) {
                ""
            }

            try {
                val reservation = reservationRepository.reserve(bag.id, customerId, quantity, customerName)
                // K10 (Mohamed): meteen in Room, zodat de bestelling in Bestellingen staat, ook als de
                // klant nu offline gaat (de sync met Firestore loopt enkel als Bestellingen open is).
                // Een eigen try/catch: lukt Room niet, dan is de reservatie toch gelukt en moet
                // de dialoog met de code gewoon verschijnen. De sync zet ze later alsnog in Room.
                try {
                    orderRepository.save(reservation)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Niets doen, zie hierboven.
                }
                _uiState.update {
                    it.copy(isReserving = false, reservation = reservation, quantity = 1)
                }
            } catch (e: FirebaseFirestoreException) {
                // De code zegt waarom het mislukte, zie de throw's in ReservationRepository.reserve.
                val message = when (e.code) {
                    FirebaseFirestoreException.Code.FAILED_PRECONDITION -> R.string.error_reserve_not_enough
                    FirebaseFirestoreException.Code.NOT_FOUND -> R.string.error_reserve_bag_gone
                    FirebaseFirestoreException.Code.UNAVAILABLE -> R.string.error_no_internet
                    else -> R.string.error_reserve_failed
                }
                _uiState.update { it.copy(isReserving = false, reserveError = message) }
            } catch (e: FirebaseException) {
                _uiState.update { it.copy(isReserving = false, reserveError = R.string.error_reserve_failed) }
            }
        }
    }

    // K8 (Mohamed): de klant tikt "OK" in de bevestiging. Hij blijft op het detailscherm.
    fun onReservationDialogDismiss() {
        _uiState.update { it.copy(reservation = null) }
    }

    private fun showError() {
        val error = if (networkChecker.isOnline()) R.string.error_bag_load_failed else R.string.error_no_internet
        _uiState.update { it.copy(isLoading = false, error = error) }
    }

    // Decoderen is zwaar werk: op Dispatchers.Default, zodat de main thread vrij blijft.
    // Enkel als de foto echt anders is, niet bij elke snapshot (bv. als enkel quantityLeft daalt).
    private suspend fun decodePhoto(photoBase64: String) {
        if (photoBase64 == decodedPhotoBase64) return
        decodedPhotoBase64 = photoBase64
        val photo = withContext(Dispatchers.Default) {
            // Geeft null bij een lege of kapotte foto: dan de placeholder.
            PhotoEncoder.decode(photoBase64)?.asImageBitmap()
        }
        _uiState.update { it.copy(photo = photo) }
    }

    // Het adres en de categorie staan in de winkel, niet in het pakket.
    // Eén keer ophalen is genoeg: een adres verandert niet terwijl de klant kijkt.
    // In een aparte coroutine, zodat het pakket intussen al getoond wordt.
    private fun loadStore(storeId: String) {
        if (storeId == loadedStoreId) return
        loadedStoreId = storeId
        // Opnieuw "Adres laden…" tonen, ook na een eerdere fout.
        _uiState.update { it.copy(addressFailed = false) }
        viewModelScope.launch {
            try {
                val store = storeRepository.getStore(storeId)
                loadedStore = store // K12 (Mohamed)
                _uiState.update {
                    it.copy(
                        address = store?.let(::fullAddress),
                        categoryLabel = store?.let { s -> StoreCategory.fromValue(s.category)?.label },
                        addressFailed = store == null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Elke fout (Firebase, of een veld met een verkeerd type) geeft "Adres niet beschikbaar".
                // Bij de volgende snapshot, of als het internet terugkomt, proberen we het opnieuw.
                loadedStoreId = null
                _uiState.update { it.copy(addressFailed = true) }
            }
        }
    }

    // Bijvoorbeeld "Bruul 42, 2800 Mechelen". De postcode is niet verplicht.
    private fun fullAddress(store: Store): String {
        val postalCodeAndCity = listOf(store.postalCode, store.city)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        return listOf(store.address, postalCodeAndCity)
            .filter { it.isNotBlank() }
            .joinToString(", ")
    }

    // Afstand in vogelvlucht tussen de klant en het pakket, in km.
    private fun distanceKm(bag: Bag, location: ChosenLocation?): Double? {
        if (location == null) return null
        val customerPoint = OsmGeoPoint(location.point.latitude, location.point.longitude)
        val bagPoint = OsmGeoPoint(bag.location.latitude, bag.location.longitude)
        // distanceToAsDouble geeft meter.
        return customerPoint.distanceToAsDouble(bagPoint) / METERS_PER_KM
    }

    private fun unavailableReason(bag: Bag, now: Long): UnavailableReason? {
        return when {
            !bag.active -> UnavailableReason.INACTIVE
            bag.quantityLeft < 1 -> UnavailableReason.SOLD_OUT
            bag.pickupEnd.toDate().time <= now -> UnavailableReason.EXPIRED
            else -> null
        }
    }

    // Firestore stuurt niets als het ophaalvenster voorbijgaat (het document verandert niet).
    // Daarom elke minuut opnieuw kijken. Stopt vanzelf als de Job geannuleerd wordt.
    private fun minuteTicker(): Flow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(TICK_MS)
        }
    }

    // Wat combine doorgeeft: het pakket, de locatie en het tijdstip samen.
    private data class BagUpdate(val bag: Bag?, val location: ChosenLocation?, val now: Long)

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY])
                BagDetailViewModel(
                    // Bevat het bagId uit de route, en overleeft een rotatie.
                    savedStateHandle = createSavedStateHandle(),
                    networkChecker = NetworkChecker(application),
                    // K12 (Mohamed): de DAO uit de ene Room-database van de app.
                    favoriteRepository = FavoriteRepository(AppDatabase.getInstance(application).favoriteStoreDao()),
                    // K10 (Mohamed): dezelfde Room-database, nu de DAO van de bestellingen.
                    orderRepository = OrderRepository(AppDatabase.getInstance(application).cachedReservationDao())
                )
            }
        }
    }
}
