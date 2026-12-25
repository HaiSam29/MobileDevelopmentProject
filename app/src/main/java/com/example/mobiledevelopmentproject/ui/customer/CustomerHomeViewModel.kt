package com.example.mobiledevelopmentproject.ui.customer

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.data.AuthRepository
import com.example.mobiledevelopmentproject.data.BagRepository
import com.example.mobiledevelopmentproject.data.NetworkChecker
import com.example.mobiledevelopmentproject.data.location.ChosenLocation
import com.example.mobiledevelopmentproject.data.location.ChosenLocationRepository
import com.example.mobiledevelopmentproject.data.model.Bag
import com.example.mobiledevelopmentproject.data.model.StoreCategory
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

// Om de minuut kijken we opnieuw welke ophaalvensters voorbij zijn.
private const val TICK_MS = 60_000L

// Zo lang tonen we "laden" nadat het internet terugkomt, als Firestore intussen niets stuurt.
private const val SERVER_WAIT_MS = 5_000L

private const val METERS_PER_KM = 1000.0

// K6 (Mohamed): de stappen van de slider in km. null = geen grens ("Alles").
val DISTANCE_STEPS_KM: List<Int?> = listOf(1, 5, 10, 20, null)
// Standaard "Alles", zodat de lijst eerst alle beschikbare pakketten toont (K3).
private val DEFAULT_DISTANCE_STEP = DISTANCE_STEPS_KM.lastIndex

// Eén pakket in de lijst, met de afstand tot de klant.
data class NearbyBag(val bag: Bag, val distanceKm: Double)

// K6 (Mohamed): wat combine teruggeeft: de gekozen stap en grens, de volledige lijst en de gefilterde lijst.
private data class FilteredBags(
    val step: Int,
    val maxKm: Int?,
    // K6 categorie (Mohamed): de gekozen categorie, null = "Alle".
    val category: StoreCategory?,
    val all: List<NearbyBag>,
    // K6 categorie (Mohamed): heette inRange, maar is nu gefilterd op afstand én categorie.
    val filtered: List<NearbyBag>
)

data class CustomerHomeUiState(
    // true tot de eerste lijst van Firestore binnen is: het scherm toont dan skeleton-kaarten.
    val isLoading: Boolean = true,
    val bags: List<NearbyBag> = emptyList(),
    // true zonder internetverbinding (NetworkChecker).
    val isOffline: Boolean = false,
    // Waarom het laden mislukte, of null.
    @StringRes val error: Int? = null,
    // K6 (Mohamed): de gekozen stap van de slider, een index in DISTANCE_STEPS_KM.
    val distanceStep: Int = DEFAULT_DISTANCE_STEP,
    // K6 (Mohamed): de grens in km die bij die stap hoort, null = "Alles". Handig voor de teksten.
    val maxDistanceKm: Int? = null,
    // K6 categorie (Mohamed): de gekozen chip, null = "Alle".
    val selectedCategory: StoreCategory? = null,
    // K6 (Mohamed): hoeveel pakketten er zonder filter zijn. Zo ziet het scherm het verschil
    // tussen "nergens pakketten" en "wel pakketten, maar niet binnen de grens".
    val totalAvailable: Int = 0
) {
    // G1: geen internet en niets om te tonen. Een lege lijst zegt dan niets over wat er echt
    // in Firestore staat, dus het scherm mag niet "Geen pakketten in de buurt" tonen.
    // K6 (Mohamed): totalAvailable i.p.v. bags, want bags kan ook leeg zijn door de slider.
    val showNoInternet: Boolean
        get() = isOffline && !isLoading && totalAvailable == 0

    // G1: geen internet, maar wel pakketten uit de cache van Firestore.
    val showOfflineBanner: Boolean
        get() = isOffline && totalAvailable > 0
}

// ViewModel van de lijst op Ontdekken: beschikbare pakketten, gesorteerd op afstand (K3),
// realtime bijgewerkt (K5). De lijst zit hier en niet in het scherm, dus ze blijft bij een rotatie.
class CustomerHomeViewModel(
    private val networkChecker: NetworkChecker,
    private val repository: AuthRepository = AuthRepository(),
    private val bagRepository: BagRepository = BagRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(CustomerHomeUiState())
    val uiState: StateFlow<CustomerHomeUiState> = _uiState.asStateFlow()

    // Het lopende volgen van de pakketten, zodat "Opnieuw proberen" het kan herstarten.
    private var bagsJob: Job? = null

    // K6 (Mohamed): de gekozen stap van de slider. Een Flow, zodat combine opnieuw rekent als ze verandert.
    // Ze zit in de ViewModel, en die blijft bestaan bij een rotatie: de keuze blijft dus bewaard.
    private val distanceStep = MutableStateFlow(DEFAULT_DISTANCE_STEP)

    // K6 categorie (Mohamed): de gekozen categorie, null = "Alle". Zelfde idee als distanceStep:
    // combine rekent opnieuw als ze verandert, en ze blijft bewaard bij een rotatie.
    private val selectedCategory = MutableStateFlow<StoreCategory?>(null)

    // Het wachten op Firestore nadat het internet terugkwam, zie waitForServer.
    private var waitJob: Job? = null

    init {
        observeBags()
        observeNetwork()
    }

    // K6 (Mohamed): de klant schuift de slider. coerceIn houdt de index binnen de lijst met stappen.
    fun onDistanceStepChange(step: Int) {
        distanceStep.value = step.coerceIn(0, DISTANCE_STEPS_KM.lastIndex)
    }

    // K6 categorie (Mohamed): de klant tikt op een chip. null = "Alle".
    fun onCategoryChange(category: StoreCategory?) {
        selectedCategory.value = category
    }

    // K6 categorie (Mohamed): knop "Wis filters": afstand terug op "Alles" én categorie op "Alle".
    fun onClearFilters() {
        distanceStep.value = DEFAULT_DISTANCE_STEP
        selectedCategory.value = null
    }

    // Knop "Opnieuw proberen" na een fout.
    // K6 (Mohamed): distanceStep wordt hier niet aangeraakt, dus de gekozen afstand blijft.
    // K6 categorie (Mohamed): selectedCategory ook niet, dus de gekozen categorie blijft.
    fun onRetry() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        observeBags()
    }

    // G1: houdt bij of er internet is. Komt het terug terwijl er niets te zien is (leeg of een fout),
    // dan tonen we opnieuw dat we laden. Staat er al een lijst, dan werkt Firestore die zelf bij.
    private fun observeNetwork() {
        viewModelScope.launch {
            networkChecker.observeOnline().collect { online ->
                val previous = _uiState.value
                _uiState.update { it.copy(isOffline = !online) }

                if (online && previous.isOffline) {
                    when {
                        // Na een fout is de Flow gestopt: opnieuw starten.
                        previous.error != null -> onRetry()
                        // K6 (Mohamed): totalAvailable, want bags kan leeg zijn door de slider.
                        previous.totalAvailable == 0 && !previous.isLoading -> waitForServer()
                    }
                }
            }
        }
    }

    // De snapshots() lopen nog en sturen de pakketten vanzelf zodra Firestore weer verbonden is.
    // Dat duurt iets langer dan bij Android zelf: zonder "laden" stond er intussen ten onrechte
    // "Geen pakketten in de buurt". Komt er niets binnen de tijd, dan zijn er echt geen pakketten.
    private fun waitForServer() {
        _uiState.update { it.copy(isLoading = true) }
        waitJob?.cancel()
        waitJob = viewModelScope.launch {
            delay(SERVER_WAIT_MS)
            _uiState.update { it.copy(isLoading = false) }
        }
    }

    fun logout() {
        repository.logout()
        // Een volgende gebruiker op dit toestel mag de locatie van de vorige niet zien.
        ChosenLocationRepository.clear()
    }

    // K5, realtime: snapshots() in BagRepository stuurt een nieuwe lijst telkens een pakket in
    // Firestore verandert (nieuw pakket, iemand reserveert en quantityLeft daalt, uitverkocht).
    // combine rekent opnieuw als óf de pakketten, óf de locatie, óf de minuut verandert.
    // K6 (Mohamed): en ook als de klant de slider verschuift (vierde Flow). Firestore wordt daarbij niet opnieuw gevraagd:
    // de laatste lijst pakketten zit al in combine, enkel het filter rekent opnieuw.
    // K6 categorie (Mohamed): de gekozen categorie is de vijfde Flow. combine met een lambda kan
    // tot 5 Flows aan, dit is dus het maximum. Komt er een zesde bij, dan zou ik de stap en de
    // categorie samen in één data class BagFilter zetten, in één MutableStateFlow.
    private fun observeBags() {
        // Eerst de oude stoppen, anders luisteren er twee tegelijk naar Firestore.
        bagsJob?.cancel()
        waitJob?.cancel()
        bagsJob = viewModelScope.launch {
            combine(
                bagRepository.observeAvailableBags(),
                ChosenLocationRepository.location,
                minuteTicker(),
                distanceStep,
                selectedCategory
            ) { bags, location, now, step, category ->
                // K6 (Mohamed): eerst de volledige gesorteerde lijst, daarna het filter op afstand.
                val all = toNearbyBags(bags, location, now)
                val maxKm = DISTANCE_STEPS_KM[step]
                val inRange = filterByDistance(all, maxKm)
                // K6 categorie (Mohamed): als laatste het filter op categorie, op wat er overblijft.
                FilteredBags(step, maxKm, category, all, filterByCategory(inRange, category))
            }
                // Een fout van Firestore (bv. geen toegang door de security rules) stopt de Flow:
                // daarna komt er niets meer binnen. Daarom start "Opnieuw proberen" alles opnieuw.
                .catch {
                    _uiState.update {
                        it.copy(isLoading = false, error = R.string.error_bags_load_failed)
                    }
                }
                .collect { result ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            bags = result.filtered,
                            error = null,
                            // K6 (Mohamed): de slider, de grens en het aantal zonder filter.
                            distanceStep = result.step,
                            maxDistanceKm = result.maxKm,
                            // K6 categorie (Mohamed): totalAvailable hieronder blijft zonder filters.
                            selectedCategory = result.category,
                            totalAvailable = result.all.size
                        )
                    }
                }
        }
    }

    // Van alle pakketten naar de lijst voor het scherm: filteren, afstand berekenen, sorteren.
    private fun toNearbyBags(
        bags: List<Bag>,
        location: ChosenLocation?,
        now: Long
    ): List<NearbyBag> {
        // Geen locatie (bv. net uitgelogd): geen afstanden, dus een lege lijst. Dat is geen fout.
        if (location == null) return emptyList()

        val customerPoint = OsmGeoPoint(location.point.latitude, location.point.longitude)
        return bags
            // Minstens 1 over, nog actief, en het ophaalvenster is nog niet voorbij.
            .filter { it.isAvailable(now) }
            .map { bag ->
                val bagPoint = OsmGeoPoint(bag.location.latitude, bag.location.longitude)
                // distanceToAsDouble geeft meter in vogelvlucht.
                NearbyBag(bag, customerPoint.distanceToAsDouble(bagPoint) / METERS_PER_KM)
            }
            .sortedBy { it.distanceKm }
    }

    // K6 (Mohamed): enkel de pakketten binnen maxKm. null = "Alles", dan blijft de lijst zoals ze is.
    // De lijst is al gesorteerd, en filter behoudt de volgorde: dus nog altijd op afstand.
    private fun filterByDistance(all: List<NearbyBag>, maxKm: Int?): List<NearbyBag> {
        return if (maxKm == null) all else all.filter { it.distanceKm <= maxKm }
    }

    // K6 categorie (Mohamed): enkel de pakketten van deze categorie. null = "Alle".
    // Oude pakketten zonder categorie ("") passen bij geen enkele chip, enkel bij "Alle".
    private fun filterByCategory(bags: List<NearbyBag>, category: StoreCategory?): List<NearbyBag> {
        return if (category == null) bags else bags.filter { it.bag.category == category.value }
    }

    // Geeft meteen het huidige tijdstip, en daarna elke minuut opnieuw.
    // Nodig omdat Firestore niets stuurt als een ophaalvenster voorbij gaat: het document
    // zelf verandert niet. Dus kijken we elke minuut opnieuw welke pakketten nog geldig zijn.
    // De lus stopt vanzelf als de Job geannuleerd wordt (delay stopt dan).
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
                CustomerHomeViewModel(NetworkChecker(application))
            }
        }
    }
}