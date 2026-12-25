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
import com.example.mobiledevelopmentproject.data.PICKUP_CODE_LENGTH
import com.example.mobiledevelopmentproject.data.ReservationRepository
import com.example.mobiledevelopmentproject.data.model.Bag
import com.example.mobiledevelopmentproject.data.model.OrderStatus
import com.example.mobiledevelopmentproject.data.model.Reservation
import com.google.firebase.FirebaseException
import com.google.firebase.firestore.FirebaseFirestoreException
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

// H6 (Mohamed): de dialoog "Ophaalcode controleren".
// Een aparte StateFlow naast MyBagsUiState: zo verandert de staat van de lijst (H5) niet.
data class CheckCodeUiState(
    val isOpen: Boolean = false,
    val code: String = "",                   // wat de handelaar typt, al in hoofdletters
    val found: FoundReservation? = null,     // na "Controleren": de gevonden reservatie
    @StringRes val error: Int? = null,       // niet gevonden, al opgehaald, geen internet...
    val isSaving: Boolean = false            // tijdens de transactie (G3)
) {
    // H6 (Mohamed): "Controleren" kan pas bij een volledige code, en niet tijdens het opslaan.
    val canCheck: Boolean get() = code.length == PICKUP_CODE_LENGTH && !isSaving
}

// H6 (Mohamed): wat de dialoog over de gevonden reservatie toont.
data class FoundReservation(val reservation: Reservation, val bag: Bag)

// H6 (Mohamed): de tekst voor de Snackbar na "Markeer als opgehaald".
// name is leeg als de reservatie geen naam heeft: het scherm toont dan "Klant".
data class CollectedMessage(val name: String, val quantity: Int)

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

    // H6 (Mohamed): de staat van de dialoog. In de ViewModel, dus ze overleeft een rotatie (G2).
    private val _checkCodeState = MutableStateFlow(CheckCodeUiState())
    val checkCodeState: StateFlow<CheckCodeUiState> = _checkCodeState.asStateFlow()

    // H6 (Mohamed): eenmalige melding voor de Snackbar. Het scherm toont ze en roept daarna
    // onCollectedMessageShown() op, dan wordt ze weer null. Zo komt ze niet terug na een rotatie.
    private val _collectedMessage = MutableStateFlow<CollectedMessage?>(null)
    val collectedMessage: StateFlow<CollectedMessage?> = _collectedMessage.asStateFlow()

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

    // H6 (Mohamed): knop "Ophaalcode controleren": dialoog openen met een lege code.
    fun onCheckCodeClick() {
        _checkCodeState.value = CheckCodeUiState(isOpen = true)
    }

    // H6 (Mohamed): de handelaar typt. Alleen letters en cijfers, in hoofdletters, maximaal 6 tekens.
    // Een oude melding of gevonden reservatie hoort niet meer bij de nieuwe code: wissen.
    fun onCodeChange(value: String) {
        val code = value.filter { it.isLetterOrDigit() }.uppercase().take(PICKUP_CODE_LENGTH)
        _checkCodeState.update { it.copy(code = code, found = null, error = null) }
    }

    // H6 (Mohamed): knop "Controleren". We zoeken in de reservaties die al realtime binnen zijn
    // (observeBags), een extra query naar Firestore is niet nodig.
    // Geannuleerde reservaties zitten niet in de lijst (toMyBagItems): die geven "niet gevonden".
    // Het ophaalvenster mag voorbij zijn: een klant die 5 minuten te laat komt, krijgt zijn pakket nog.
    fun onCheckClick() {
        val state = _checkCodeState.value
        if (!state.canCheck) return

        // Alle (reservatie, pakket)-paren met deze code.
        val matches = _uiState.value.bags
            .flatMap { item -> item.reservations.map { it to item.bag } }
            .filter { (reservation, _) -> reservation.pickupCode == state.code }

        // De code is niet gegarandeerd uniek (zie generatePickupCode). Bij meerdere resultaten
        // nemen we bij voorkeur een reservatie die nog "gereserveerd" is: die moet nog opgehaald worden.
        val match = matches.firstOrNull { (reservation, _) ->
            OrderStatus.fromValue(reservation.status) == OrderStatus.RESERVED
        } ?: matches.firstOrNull()

        _checkCodeState.update {
            when {
                match == null -> it.copy(error = R.string.check_code_not_found)
                OrderStatus.fromValue(match.first.status) == OrderStatus.COLLECTED ->
                    it.copy(error = R.string.check_code_already_collected)
                else -> it.copy(found = FoundReservation(match.first, match.second), error = null)
            }
        }
    }

    // H6 (Mohamed): knop "Markeer als opgehaald".
    // Wordt de reservatie intussen op een ander toestel opgehaald, dan vangt de transactie dat op
    // (FAILED_PRECONDITION) en tonen we "al opgehaald".
    fun onMarkCollectedClick() {
        val state = _checkCodeState.value
        val found = state.found ?: return
        if (state.isSaving) return

        // H6 (Mohamed): offline meteen een melding. Anders wacht de transactie lang voor ze faalt.
        if (_uiState.value.isOffline) {
            _checkCodeState.update { it.copy(error = R.string.check_code_offline) }
            return
        }

        _checkCodeState.update { it.copy(isSaving = true, error = null) }
        // viewModelScope: de transactie loopt door als het scherm draait (G2).
        viewModelScope.launch {
            try {
                reservationRepository.markCollected(found.reservation.id)
                // Gelukt: dialoog dicht en een Snackbar. De rij in de lijst wordt vanzelf
                // "Opgehaald", want snapshots() stuurt de nieuwe status.
                _checkCodeState.value = CheckCodeUiState()
                _collectedMessage.value = CollectedMessage(
                    name = found.reservation.customerName,
                    quantity = found.reservation.quantity
                )
            } catch (e: FirebaseFirestoreException) {
                // H6 (Mohamed): de code zegt waarom het mislukte, zoals in BagDetailViewModel (K8).
                val message = when (e.code) {
                    FirebaseFirestoreException.Code.FAILED_PRECONDITION -> R.string.check_code_already_collected
                    FirebaseFirestoreException.Code.NOT_FOUND -> R.string.check_code_not_found
                    FirebaseFirestoreException.Code.UNAVAILABLE -> R.string.check_code_offline
                    FirebaseFirestoreException.Code.PERMISSION_DENIED -> R.string.check_code_no_permission
                    else -> R.string.check_code_failed
                }
                _checkCodeState.update { it.copy(isSaving = false, error = message) }
            } catch (e: FirebaseException) {
                // Enkel Firebase-fouten opvangen: een CancellationException gaat zo gewoon door.
                _checkCodeState.update { it.copy(isSaving = false, error = R.string.check_code_failed) }
            }
        }
    }

    // H6 (Mohamed): dialoog sluiten (Annuleren, of naast de dialoog tikken), maar niet tijdens het opslaan.
    fun onCheckCodeDismiss() {
        if (_checkCodeState.value.isSaving) return
        _checkCodeState.value = CheckCodeUiState()
    }

    // H6 (Mohamed): het scherm heeft de Snackbar getoond.
    fun onCollectedMessageShown() {
        _collectedMessage.value = null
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
