package com.example.mobiledevelopmentproject.ui.store

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.data.AuthRepository
import com.example.mobiledevelopmentproject.data.BagRepository
import com.example.mobiledevelopmentproject.data.GeocodingException
import com.example.mobiledevelopmentproject.data.GeocodingRepository
import com.example.mobiledevelopmentproject.data.NetworkChecker
import com.example.mobiledevelopmentproject.data.StoreRepository
import com.example.mobiledevelopmentproject.data.cleanStreet
import com.example.mobiledevelopmentproject.data.isValidBelgianPostcode
import com.example.mobiledevelopmentproject.data.local.AppDatabase
import com.example.mobiledevelopmentproject.data.model.GeocodedAddress
import com.example.mobiledevelopmentproject.data.model.MapPoint
import com.example.mobiledevelopmentproject.data.model.Store
import com.example.mobiledevelopmentproject.data.model.StoreCategory
import com.example.mobiledevelopmentproject.ui.auth.toErrorMessage
import com.google.firebase.FirebaseException
import com.google.firebase.firestore.GeoPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// Zoom 17 toont een paar straten, genoeg om de juiste gevel te kiezen.
private const val STORE_ZOOM = 17.0

// De velden van het formulier, van boven naar onder.
enum class MyStoreField { NAME, CATEGORY, LOCATION, STREET, POSTCODE, CITY }

data class MyStoreUiState(
    // Formulier
    val name: String = "",
    val category: StoreCategory? = null,
    val street: String = "",
    val postcode: String = "",
    val city: String = "",
    // Kaart: de pin en waar de kaart naar kijkt, zodat beide een rotatie overleven.
    val pin: MapPoint? = null,
    val mapCenter: MapPoint = MapPoint.ANTWERP,
    val mapZoom: Double = STORE_ZOOM,
    // Verhoogt telkens een getypt adres gevonden is. De kaart centreert dan op de pin.
    // Een teller en geen true/false: zo werkt ook twee keer na elkaar hetzelfde adres zoeken.
    val recenterRequest: Int = 0,
    // Laden, adres opzoeken en opslaan
    val isLoadingStore: Boolean = true,
    val isLookingUpAddress: Boolean = false,
    // "Toon op kaart": het getypte adres wordt opgezocht.
    val isSearchingAddress: Boolean = false,
    val isSaving: Boolean = false,
    // true als het adres net automatisch ingevuld is, het scherm toont dan een hint.
    val addressAutoFilled: Boolean = false,
    // true als de pin net op het getypte adres gezet is, het scherm toont dan een hint.
    val pinFromAddress: Boolean = false,
    // Foutmeldingen bij een veld
    @StringRes val nameError: Int? = null,
    @StringRes val categoryError: Int? = null,
    @StringRes val locationError: Int? = null,
    @StringRes val streetError: Int? = null,
    @StringRes val postcodeError: Int? = null,
    @StringRes val cityError: Int? = null,
    // Verhoogt telkens opslaan mislukt. Het scherm scrolt dan naar de eerste fout bij een veld,
    // of naar de melding boven de knop.
    // Een teller, zoals recenterRequest: zo werkt ook twee keer na elkaar dezelfde fout.
    val scrollToErrorRequest: Int = 0,
    // Algemene foutmeldingen
    @StringRes val loadError: Int? = null,
    @StringRes val addressLookupError: Int? = null,
    // Fout bij "Toon op kaart", getoond bij de adresvelden.
    @StringRes val addressSearchError: Int? = null,
    @StringRes val saveError: Int? = null,
    // true na een geslaagde opslag, het scherm toont dan één keer een melding.
    val isSaved: Boolean = false
) {
    // "Toon op kaart" kan pas als alle drie de adresvelden ingevuld zijn (net als bij opslaan)
    // en er geen andere opzoeking of opslag bezig is.
    val canSearchAddress: Boolean
        get() = street.isNotBlank() && postcode.isNotBlank() && city.isNotBlank() &&
            !isSearchingAddress && !isLookingUpAddress && !isSaving

    // Het bovenste veld met een fout, of null. Naar dat veld scrolt het scherm.
    val firstErrorField: MyStoreField?
        get() = when {
            nameError != null -> MyStoreField.NAME
            categoryError != null -> MyStoreField.CATEGORY
            locationError != null -> MyStoreField.LOCATION
            streetError != null -> MyStoreField.STREET
            postcodeError != null -> MyStoreField.POSTCODE
            cityError != null -> MyStoreField.CITY
            else -> null
        }

    // De winkel kon niet geladen worden omdat er geen internet is: het scherm toont NoInternetState.
    val showNoInternet: Boolean
        get() = loadError == R.string.error_no_internet
}

class MyStoreViewModel(
    private val geocodingRepository: GeocodingRepository,
    private val networkChecker: NetworkChecker,
    private val storeRepository: StoreRepository = StoreRepository(),
    private val bagRepository: BagRepository = BagRepository(),
    private val authRepository: AuthRepository = AuthRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(MyStoreUiState())
    val uiState: StateFlow<MyStoreUiState> = _uiState.asStateFlow()

    // De lopende opzoeking (pin -> adres of adres -> pin). Bij een nieuwe stoppen we de vorige,
    // anders kan een oud antwoord later binnenkomen en de pin of het adres overschrijven.
    private var lookupJob: Job? = null

    // De pin waarvan we het adres niet konden opzoeken omdat er geen internet was, of null.
    // Komt het internet terug, dan zoeken we het alsnog op (zie retryPendingAddress).
    private var pendingAddressPin: MapPoint? = null

    // De winkel zoals ze nu in Firestore staat (na laden of opslaan).
    // Zo zien we bij opslaan of de naam of de locatie echt veranderd is.
    private var savedStore: Store? = null

    // init loopt één keer: na een rotatie bestaat deze ViewModel nog,
    // dus de winkel wordt niet opnieuw geladen en de ingevulde velden blijven staan.
    init {
        loadStore()
        observeNetwork()
    }

    // Komt het internet terug, dan wissen we de meldingen "Geen internetverbinding".
    // Is het laden mislukt, dan laden we ook vanzelf opnieuw. Enkel na een laadfout:
    // dan is er nog geen formulier, dus we overschrijven nooit iets.
    // Staat er een pin zonder adres, dan zoeken we dat adres opnieuw op.
    private fun observeNetwork() {
        viewModelScope.launch {
            networkChecker.observeOnline().collect { online ->
                if (online) {
                    _uiState.update { it.withoutNetworkErrors() }
                    if (_uiState.value.loadError != null) loadStore()
                    retryPendingAddress()
                }
            }
        }
    }

    // Laadt de winkel van de handelaar. Heeft hij er nog geen, dan blijft het formulier leeg.
    // Ook gebruikt door de knop "Opnieuw proberen" als laden mislukte.
    fun loadStore() {
        val uid = authRepository.currentUserId()
        if (uid == null) {
            _uiState.update { it.copy(isLoadingStore = false, loadError = R.string.error_general) }
            return
        }

        _uiState.update { it.copy(isLoadingStore = true, loadError = null) }

        viewModelScope.launch {
            try {
                // Het document-id van een winkel is de uid van de eigenaar.
                val store = storeRepository.getStore(uid)
                savedStore = store
                _uiState.update { state ->
                    if (store == null) state.copy(isLoadingStore = false) else state.withStore(store)
                }
            } catch (e: FirebaseException) {
                _uiState.update { it.copy(isLoadingStore = false, loadError = e.toErrorMessage()) }
            } catch (e: CancellationException) {
                // De coroutine wordt gestopt (scherm weg), dat is geen fout.
                throw e
            } catch (e: Exception) {
                // Vangnet, hier en hieronder: een onverwachte fout (bv. een veld met een verkeerd
                // type in Firestore) geeft een algemene melding in plaats van een crash.
                _uiState.update { it.copy(isLoadingStore = false, loadError = R.string.error_general) }
            }
        }
    }

    fun onNameChange(name: String) {
        _uiState.update { it.copy(name = name, nameError = null, saveError = null) }
    }

    fun onCategoryChange(category: StoreCategory) {
        _uiState.update { it.copy(category = category, categoryError = null, saveError = null) }
    }

    // Typt de handelaar zelf een adres, dan is een eerdere fout bij het opzoeken niet meer van toepassing.
    fun onStreetChange(street: String) {
        _uiState.update { it.copy(street = street, streetError = null, saveError = null, addressLookupError = null, addressSearchError = null, pinFromAddress = false) }
    }

    fun onPostcodeChange(postcode: String) {
        _uiState.update { it.copy(postcode = postcode, postcodeError = null, saveError = null, addressLookupError = null, addressSearchError = null, pinFromAddress = false) }
    }

    fun onCityChange(city: String) {
        _uiState.update { it.copy(city = city, cityError = null, saveError = null, addressLookupError = null, addressSearchError = null, pinFromAddress = false) }
    }

    // Opgeroepen na een tik op de kaart of als de pin losgelaten wordt, nooit tijdens het slepen.
    // Zet de pin en vraagt het adres op. GeocodingRepository kijkt eerst in de cache
    // en houdt zich aan max 1 aanvraag per seconde.
    fun onPinPlaced(point: MapPoint) {
        // Tijdens het opslaan ligt de pin vast, anders hoort hij niet bij de bewaarde winkel.
        if (_uiState.value.isSaving) return

        // Het adres van vóór deze pin, zie showLookupError.
        val before = _uiState.value
        pendingAddressPin = null

        _uiState.update {
            it.copy(
                pin = point,
                locationError = null,
                saveError = null,
                isLookingUpAddress = true,
                addressAutoFilled = false,
                addressLookupError = null,
                // Stopt hieronder ook een lopende "Toon op kaart".
                isSearchingAddress = false,
                pinFromAddress = false,
                addressSearchError = null
            )
        }

        lookupJob?.cancel()
        lookupJob = viewModelScope.launch {
            try {
                val address = geocodingRepository.getStreetAddress(point.latitude, point.longitude)
                // Een nieuwe plek is een nieuw adres: alle drie de velden worden overschreven.
                // De handelaar kan ze daarna nog aanpassen.
                _uiState.update {
                    it.copy(
                        street = address.street,
                        postcode = address.postcode.orEmpty(),
                        city = address.city,
                        streetError = null,
                        postcodeError = null,
                        cityError = null,
                        isLookingUpAddress = false,
                        addressAutoFilled = true
                    )
                }
            } catch (e: GeocodingException) {
                if (e.reason == GeocodingException.Reason.NO_INTERNET) pendingAddressPin = point
                showLookupError(e.toErrorMessage(), before)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showLookupError(R.string.error_general, before)
            }
        }
    }

    // De pin blijft staan, de handelaar kan het adres zelf intypen.
    // De velden worden leeggemaakt: het oude adres hoort niet bij de nieuwe pin.
    // Zo vangt de validatie het op als de handelaar meteen op Opslaan drukt.
    // Wat de handelaar tijdens het opzoeken zelf typte (anders dan before), blijft staan.
    private fun showLookupError(@StringRes error: Int, before: MyStoreUiState) {
        _uiState.update {
            it.copy(
                street = if (it.street == before.street) "" else it.street,
                postcode = if (it.postcode == before.postcode) "" else it.postcode,
                city = if (it.city == before.city) "" else it.city,
                isLookingUpAddress = false,
                addressLookupError = error
            )
        }
    }

    // Het internet is terug: zoek het adres van de pin alsnog op. Anders dan bij een nieuwe pin vullen
    // we enkel lege velden in: wat de handelaar intussen zelf typte, overschrijven we nooit.
    private fun retryPendingAddress() {
        val point = pendingAddressPin ?: return
        val current = _uiState.value
        // Alles al ingevuld (dus ook tijdens het opslaan): een aanvraag heeft geen zin meer.
        if (current.street.isNotBlank() && current.postcode.isNotBlank() && current.city.isNotBlank()) {
            pendingAddressPin = null
            return
        }

        _uiState.update { it.copy(isLookingUpAddress = true, addressLookupError = null) }

        lookupJob?.cancel()
        lookupJob = viewModelScope.launch {
            try {
                val address = geocodingRepository.getStreetAddress(point.latitude, point.longitude)
                pendingAddressPin = null
                // Pas hier kijken welke velden leeg zijn: de handelaar kan tijdens het opzoeken typen.
                _uiState.update { it.withEmptyFieldsFrom(address) }
            } catch (e: GeocodingException) {
                // Nog altijd geen internet: de pin blijft wachten op de volgende keer.
                if (e.reason != GeocodingException.Reason.NO_INTERNET) pendingAddressPin = null
                _uiState.update { it.copy(isLookingUpAddress = false, addressLookupError = e.toErrorMessage()) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                pendingAddressPin = null
                _uiState.update { it.copy(isLookingUpAddress = false, addressLookupError = R.string.error_general) }
            }
        }
    }

    // Knop "Toon op kaart" of Klaar in het veld gemeente: zoekt het getypte adres op
    // en zet de pin daar. Omgekeerd aan onPinPlaced.
    // Belangrijk: we roepen onPinPlaced hier NIET op. Er volgt dus geen reverse-opzoeking,
    // en de tekst die de handelaar typte blijft staan zoals hij is.
    fun onShowOnMapClick() {
        // Ook Klaar op het toetsenbord komt hier binnen, daarom hier nog eens controleren.
        val current = _uiState.value
        if (current.isSearchingAddress || current.isLookingUpAddress || current.isSaving) return

        // Eerst voorloopnullen uit het huisnummer halen, zodat "039" als "39" gezocht en getoond wordt.
        _uiState.update { it.copy(street = cleanStreet(it.street)) }
        val checked = _uiState.value.validateAddress()
        if (checked.hasAddressErrors()) {
            // Een veld is leeg of de postcode klopt niet: toon de fout bij dat veld en zoek niet.
            _uiState.value = checked
            return
        }

        _uiState.update {
            it.copy(
                isSearchingAddress = true,
                addressSearchError = null,
                addressLookupError = null,
                addressAutoFilled = false,
                pinFromAddress = false,
                saveError = null
            )
        }

        val state = _uiState.value
        // De pin komt nu van het getypte adres: de vorige pin hoeft geen adres meer.
        pendingAddressPin = null
        lookupJob?.cancel()
        lookupJob = viewModelScope.launch {
            try {
                val point = geocodingRepository.searchAddress(state.street, state.postcode, state.city)
                // Enkel de pin en de kaart veranderen, de adresvelden niet.
                // mapCenter mee aanpassen: na een rotatie start de nieuwe kaart dan meteen op de pin.
                _uiState.update {
                    it.copy(
                        pin = point,
                        mapCenter = point,
                        recenterRequest = it.recenterRequest + 1,
                        locationError = null,
                        isSearchingAddress = false,
                        pinFromAddress = true
                    )
                }
            } catch (e: GeocodingException) {
                // De pin blijft waar hij stond, de handelaar kan het adres aanpassen of zelf een pin zetten.
                _uiState.update {
                    it.copy(isSearchingAddress = false, addressSearchError = e.toSearchErrorMessage())
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isSearchingAddress = false, addressSearchError = R.string.error_general) }
            }
        }
    }

    // De kaart meldt waar ze naar kijkt wanneer het scherm pauzeert (bv. bij een rotatie).
    fun onMapPositionChange(latitude: Double, longitude: Double, zoom: Double) {
        _uiState.update { it.copy(mapCenter = MapPoint(latitude, longitude), mapZoom = zoom) }
    }

    // Het scherm heeft de melding "opgeslagen" getoond.
    fun onSavedMessageShown() {
        _uiState.update { it.copy(isSaved = false) }
    }

    fun save() {
        val current = _uiState.value
        // Tijdens het opzoeken nog niet opslaan, anders bewaren we het oude adres bij de nieuwe pin.
        if (current.isLoadingStore || current.isLookingUpAddress || current.isSearchingAddress || current.isSaving) return

        // Voorloopnullen uit het huisnummer halen, de handelaar ziet de schoongemaakte waarde in het veld.
        _uiState.update { it.copy(street = cleanStreet(it.street)) }
        val state = _uiState.value

        val validated = state.validate()
        if (validated.hasFieldErrors()) {
            _uiState.value = validated.withScrollToError()
            return
        }

        val uid = authRepository.currentUserId()
        if (uid == null) {
            _uiState.update { it.copy(saveError = R.string.error_general).withScrollToError() }
            return
        }

        // Zonder internet roepen we set() niet aan. Firestore zou de winkel anders in een
        // wachtrij zetten en later toch opslaan, terwijl we "geen internet" gemeld hebben.
        if (!networkChecker.isOnline()) {
            // Eerst de andere "Geen internetverbinding" weg, anders staat dezelfde melding er twee keer.
            _uiState.update { it.withoutNetworkErrors().copy(saveError = R.string.error_no_internet).withScrollToError() }
            return
        }

        // validate() heeft gecontroleerd dat category en pin niet null zijn.
        val pin = requireNotNull(state.pin)
        val store = Store(
            ownerId = uid,
            name = state.name.trim(),
            category = requireNotNull(state.category).value,
            location = GeoPoint(pin.latitude, pin.longitude),
            address = state.street.trim(),
            postalCode = state.postcode.trim(),
            city = state.city.trim()
        )

        _uiState.update { it.copy(isSaving = true, saveError = null) }

        viewModelScope.launch {
            try {
                // De pakketten bewaren een kopie van de naam, de locatie en de categorie van de winkel.
                // Enkel als één daarvan veranderd is, werken we ook de pakketten bij.
                val bagsToUpdate = if (copiedFieldsChanged(store)) {
                    bagRepository.getBagRefsForStore(uid)
                } else {
                    emptyList()
                }
                // Maakt de winkel aan, of overschrijft de bestaande (zelfde document-id),
                // samen met de pakketten in één batch.
                storeRepository.saveStore(store, bagsToUpdate)
                savedStore = store
                // Een oude fout bij het opzoeken van het adres is niet meer van toepassing.
                _uiState.update {
                    it.copy(isSaving = false, isSaved = true, addressLookupError = null, addressSearchError = null)
                }
            } catch (e: FirebaseException) {
                _uiState.update { it.copy(isSaving = false, saveError = e.toErrorMessage()).withScrollToError() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isSaving = false, saveError = R.string.error_general).withScrollToError() }
            }
        }
    }

    // Een nieuwe winkel heeft nog geen pakketten, de query geeft dan een lege lijst.
    // Is de winkel niet geladen (savedStore null), dan weten we niet wat er stond: dan ook bijwerken.
    // K6 (Mohamed): heette nameOrLocationChanged. De pakketten kopiëren nu ook de categorie, dus de naam
    // zegt nu wat de functie echt controleert: is een van de gekopieerde velden veranderd?
    private fun copiedFieldsChanged(store: Store): Boolean {
        val old = savedStore ?: return true
        return old.name != store.name ||
            old.location != store.location ||
            old.category != store.category
    }

    companion object {
        // GeocodingRepository (DAO uit Room) en NetworkChecker hebben een Context nodig.
        // Een factory geeft de ViewModel die mee, zonder dat de ViewModel zelf een Context bijhoudt.
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY])
                val dao = AppDatabase.getInstance(application).cachedAddressDao()
                MyStoreViewModel(GeocodingRepository(dao), NetworkChecker(application))
            }
        }
    }
}

// Kiest de melding bij een fout tijdens het opzoeken van een adres.
@StringRes
private fun GeocodingException.toErrorMessage(): Int = when (reason) {
    GeocodingException.Reason.NO_INTERNET -> R.string.error_no_internet
    GeocodingException.Reason.NOT_FOUND -> R.string.error_address_not_found
    GeocodingException.Reason.SERVER_ERROR -> R.string.error_address_lookup_failed
}

// Zelfde meldingen, maar "niet gevonden" gaat hier over een getypt adres en niet over een plek op de kaart.
@StringRes
private fun GeocodingException.toSearchErrorMessage(): Int = when (reason) {
    GeocodingException.Reason.NOT_FOUND -> R.string.error_address_search_not_found
    else -> toErrorMessage()
}

// Vult het formulier met een winkel uit Firestore en zet de kaart op de pin.
private fun MyStoreUiState.withStore(store: Store): MyStoreUiState {
    val pin = MapPoint(store.location.latitude, store.location.longitude)
    return copy(
        name = store.name,
        category = StoreCategory.fromValue(store.category),
        street = store.address,
        postcode = store.postalCode,
        city = store.city,
        pin = pin,
        mapCenter = pin,
        isLoadingStore = false
    )
}

// Vult enkel de velden in die nog leeg zijn. De hint "automatisch ingevuld" klopt enkel als het hele
// adres van de kaart komt.
private fun MyStoreUiState.withEmptyFieldsFrom(address: GeocodedAddress): MyStoreUiState {
    val allEmpty = street.isBlank() && postcode.isBlank() && city.isBlank()
    return copy(
        street = street.ifBlank { address.street },
        postcode = postcode.ifBlank { address.postcode.orEmpty() },
        city = city.ifBlank { address.city },
        streetError = if (street.isBlank()) null else streetError,
        postcodeError = if (postcode.isBlank()) null else postcodeError,
        cityError = if (city.isBlank()) null else cityError,
        isLookingUpAddress = false,
        addressAutoFilled = allEmpty
    )
}

private fun MyStoreUiState.withScrollToError(): MyStoreUiState =
    copy(scrollToErrorRequest = scrollToErrorRequest + 1)

// Wist "Geen internetverbinding" bij de kaart, bij "Toon op kaart" en bij Opslaan. Andere fouten blijven.
// loadError hoort hier niet bij: die verdwijnt pas als de winkel echt geladen is.
private fun MyStoreUiState.withoutNetworkErrors(): MyStoreUiState {
    fun keepOther(error: Int?): Int? = error.takeIf { it != R.string.error_no_internet }
    return copy(
        addressLookupError = keepOther(addressLookupError),
        addressSearchError = keepOther(addressSearchError),
        saveError = keepOther(saveError)
    )
}

// Zet een foutmelding bij elk verplicht veld dat leeg of ongeldig is.
private fun MyStoreUiState.validate(): MyStoreUiState = validateAddress().copy(
    nameError = if (name.isBlank()) R.string.error_store_name_required else null,
    categoryError = if (category == null) R.string.error_category_required else null,
    locationError = if (pin == null) R.string.error_location_required else null
)

// Enkel de drie adresvelden controleren, voor "Toon op kaart" (en als deel van validate).
private fun MyStoreUiState.validateAddress(): MyStoreUiState = copy(
    streetError = if (street.isBlank()) R.string.error_street_required else null,
    postcodeError = when {
        postcode.isBlank() -> R.string.error_postcode_required
        !isValidBelgianPostcode(postcode) -> R.string.error_postcode_invalid
        else -> null
    },
    cityError = if (city.isBlank()) R.string.error_city_required else null
)

private fun MyStoreUiState.hasAddressErrors(): Boolean {
    return listOf(streetError, postcodeError, cityError).any { it != null }
}

private fun MyStoreUiState.hasFieldErrors(): Boolean = firstErrorField != null
