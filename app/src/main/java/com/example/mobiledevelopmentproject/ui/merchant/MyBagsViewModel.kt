package com.example.mobiledevelopmentproject.ui.merchant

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
import com.example.mobiledevelopmentproject.data.ReservationRepository
import com.example.mobiledevelopmentproject.data.model.Bag
import com.example.mobiledevelopmentproject.data.model.OrderStatus
import com.example.mobiledevelopmentproject.data.model.Reservation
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

// Om de minuut kijken we opnieuw welke ophaalvensters voorbij zijn.
private const val TICK_MS = 60_000L

// Zo lang tonen we "laden" nadat het internet terugkomt, als Firestore intussen niets stuurt.
private const val SERVER_WAIT_MS = 5_000L

// Status van een pakket voor de handelaar, met de tekst voor de chip.
enum class MyBagStatus(@StringRes val label: Int) {
    ACTIVE(R.string.my_bag_status_active),
    SOLD_OUT(R.string.my_bag_status_sold_out),
    EXPIRED(R.string.my_bag_status_expired),
    OFFLINE(R.string.my_bag_status_offline)
}

// Eén pakket in de lijst, met zijn reservaties (zonder geannuleerde).
data class MyBagItem(
    val bag: Bag,
    val status: MyBagStatus,
    val reservations: List<Reservation>
)

data class MyBagsUiState(
    // true tot de eerste lijst van Firestore binnen is.
    val isLoading: Boolean = true,
    val bags: List<MyBagItem> = emptyList(),
    // true zonder internetverbinding (NetworkChecker).
    val isOffline: Boolean = false,
    // Waarom het laden mislukte, of null.
    @StringRes val error: Int? = null
) {
    // G1: geen internet en niets om te tonen. Een lege lijst zegt dan niets over wat er echt
    // in Firestore staat, dus het scherm mag niet "Nog geen pakketten" tonen.
    val showNoInternet: Boolean
        get() = isOffline && !isLoading && bags.isEmpty()

    // G1: geen internet, maar wel pakketten uit de cache van Firestore.
    val showOfflineBanner: Boolean
        get() = isOffline && bags.isNotEmpty()
}

// ViewModel van "Mijn pakketten" (H5): de eigen pakketten met hun reservaties.
// De lijst zit hier en niet in het scherm, dus ze blijft bij een rotatie (G2).
class MyBagsViewModel(
    private val networkChecker: NetworkChecker,
    private val authRepository: AuthRepository = AuthRepository(),
    private val bagRepository: BagRepository = BagRepository(),
    private val reservationRepository: ReservationRepository = ReservationRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(MyBagsUiState())
    val uiState: StateFlow<MyBagsUiState> = _uiState.asStateFlow()

    // Het lopende volgen van de pakketten, zodat "Opnieuw proberen" het kan herstarten.
    private var bagsJob: Job? = null

    // Het wachten op Firestore nadat het internet terugkwam, zie waitForServer.
    private var waitJob: Job? = null

    init {
        observeBags()
        observeNetwork()
    }

    // Knop "Opnieuw proberen" na een fout.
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
                        previous.bags.isEmpty() && !previous.isLoading -> waitForServer()
                    }
                }
            }
        }
    }

    // De snapshots() lopen nog en sturen de pakketten vanzelf zodra Firestore weer verbonden is.
    // Dat duurt iets langer dan bij Android zelf: zonder "laden" stond er intussen ten onrechte
    // "Nog geen pakketten". Komt er niets binnen de tijd, dan zijn er echt geen pakketten.
    private fun waitForServer() {
        _uiState.update { it.copy(isLoading = true) }
        waitJob?.cancel()
        waitJob = viewModelScope.launch {
            delay(SERVER_WAIT_MS)
            _uiState.update { it.copy(isLoading = false) }
        }
    }

    // H5, realtime: twee snapshots(), één op de pakketten en één op de reservaties.
    // Als een klant reserveert, verandert zowel quantityLeft van het pakket als de lijst
    // met reservaties. combine rekent dan opnieuw, dus de handelaar ziet de nieuwe
    // reservatie meteen, zonder te verversen.
    private fun observeBags() {
        // Eerst de oude stoppen, anders luisteren er twee tegelijk naar Firestore.
        bagsJob?.cancel()
        waitJob?.cancel()

        // Het document-id van de winkel is de uid van de handelaar (zie StoreRepository).
        val storeId = authRepository.currentUserId()
        if (storeId == null) {
            // Niet ingelogd (bv. net uitgelogd): niets te tonen, maar ook geen fout.
            _uiState.update { it.copy(isLoading = false, bags = emptyList()) }
            return
        }

        bagsJob = viewModelScope.launch {
            combine(
                bagRepository.observeBagsForStore(storeId),
                reservationRepository.observeReservationsForStore(storeId),
                minuteTicker()
            ) { bags, reservations, now ->
                toMyBagItems(bags, reservations, now)
            }
                // Een fout van Firestore (bv. geen toegang door de security rules) stopt de Flow:
                // daarna komt er niets meer binnen. Daarom start "Opnieuw proberen" alles opnieuw.
                .catch {
                    _uiState.update {
                        it.copy(isLoading = false, error = R.string.error_my_bags_load_failed)
                    }
                }
                .collect { items ->
                    // De reservaties kunnen vóór de pakketten binnenkomen. De lijst is dan nog leeg:
                    // zolang waitForServer loopt, blijven we "laden" tonen.
                    val stillWaiting = items.isEmpty() && waitJob?.isActive == true
                    _uiState.update {
                        it.copy(isLoading = stillWaiting, bags = items, error = null)
                    }
                }
        }
    }

    // Van pakketten + reservaties naar de lijst voor het scherm.
    private fun toMyBagItems(
        bags: List<Bag>,
        reservations: List<Reservation>,
        now: Long
    ): List<MyBagItem> {
        // Per pakket de reservaties, zonder geannuleerde: die tellen niet meer mee.
        // groupBy geeft een Map: bagId -> lijst met reservaties van dat pakket.
        val reservationsByBag = reservations
            .filter { OrderStatus.fromValue(it.status) != OrderStatus.CANCELLED }
            .groupBy { it.bagId }

        return bags
            .map { bag ->
                MyBagItem(
                    bag = bag,
                    status = statusOf(bag, now),
                    reservations = reservationsByBag[bag.id].orEmpty()
                )
            }
            // Eerst actieve en uitverkochte, dan afgelopen en offline: wat vandaag telt staat bovenaan.
            // sortedBy is stabiel: binnen elke groep blijft "nieuwste eerst" uit BagRepository behouden.
            .sortedBy { it.status == MyBagStatus.EXPIRED || it.status == MyBagStatus.OFFLINE }
    }

    // De volgorde van de checks telt: een offline pakket is "Offline", ook als het venster voorbij is.
    private fun statusOf(bag: Bag, now: Long): MyBagStatus {
        return when {
            !bag.active -> MyBagStatus.OFFLINE
            bag.pickupEnd.toDate().time <= now -> MyBagStatus.EXPIRED
            bag.quantityLeft < 1 -> MyBagStatus.SOLD_OUT
            else -> MyBagStatus.ACTIVE
        }
    }

    // Gekopieerd uit CustomerHomeViewModel. Geeft meteen het huidige tijdstip, daarna elke minuut.
    // Nodig omdat Firestore niets stuurt als een ophaalvenster voorbij gaat: het document
    // zelf verandert niet. Zo wordt "Actief" vanzelf "Afgelopen" zonder te verversen.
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
                MyBagsViewModel(NetworkChecker(application))
            }
        }
    }
}
