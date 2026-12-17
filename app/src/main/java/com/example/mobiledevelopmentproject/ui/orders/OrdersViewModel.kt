package com.example.mobiledevelopmentproject.ui.orders

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.data.AuthRepository
import com.example.mobiledevelopmentproject.data.NetworkChecker
import com.example.mobiledevelopmentproject.data.OrderRepository
import com.example.mobiledevelopmentproject.data.local.AppDatabase
import com.example.mobiledevelopmentproject.data.local.CachedReservation
import com.example.mobiledevelopmentproject.data.model.OrderStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// Om de minuut kijken we opnieuw welke ophaalvensters voorbij zijn.
private const val TICK_MS = 60_000L

data class OrdersUiState(
    // true tot Room de eerste lijst stuurt (G3).
    val isLoading: Boolean = true,
    // Gereserveerd en het ophaalvenster loopt nog. Eerstvolgende bovenaan.
    val active: List<CachedReservation> = emptyList(),
    // Opgehaald, geannuleerd of verlopen. Nieuwste eerst.
    val past: List<CachedReservation> = emptyList(),
    // true zonder internetverbinding (NetworkChecker).
    val isOffline: Boolean = false,
    // Bijwerken uit Firestore mislukt, of null. De lijst uit Room blijft dan gewoon staan.
    @StringRes val syncError: Int? = null
) {
    val isEmpty: Boolean
        get() = active.isEmpty() && past.isEmpty()

    // G1: geen internet en niets bewaard. Leeg zegt dan niets over wat er echt in Firestore staat,
    // dus het scherm mag niet "Nog geen bestellingen" tonen.
    val showNoInternet: Boolean
        get() = !isLoading && isEmpty && isOffline

    // Wel internet, maar bijwerken mislukte en er is niets bewaard.
    val showSyncFailed: Boolean
        get() = !isLoading && isEmpty && !isOffline && syncError != null

    // G1: geen internet, maar wel bestellingen uit Room.
    val showOfflineBanner: Boolean
        get() = isOffline && !isEmpty

    // Wel internet en bestellingen uit Room, maar bijwerken mislukte.
    val showSyncFailedBanner: Boolean
        get() = !isOffline && syncError != null && !isEmpty
}

// Wat niet uit Room komt: het netwerk en de fout van de sync.
private data class SyncState(
    val isOffline: Boolean = false,
    @StringRes val syncError: Int? = null
)

// K10 (Mohamed): ViewModel van de tab Bestellingen.
// Het scherm leest enkel uit Room. Firestore schrijft in Room (syncJob), het scherm merkt
// dat vanzelf omdat de Flow uit Room een nieuwe lijst stuurt.
// Alles zit hier en niet in het scherm, dus het blijft bij een rotatie (G2).
class OrdersViewModel(
    private val orderRepository: OrderRepository,
    private val networkChecker: NetworkChecker,
    private val authRepository: AuthRepository = AuthRepository()
) : ViewModel() {

    // De ingelogde klant. null: niemand ingelogd (bv. net uitgelogd).
    private val userId: String? = authRepository.currentUserId()

    private val syncState = MutableStateFlow(SyncState())

    // Het lopende volgen van Firestore, zodat "Opnieuw proberen" het kan herstarten.
    private var syncJob: Job? = null

    // Room filtert op userId: een andere klant op hetzelfde toestel ziet jouw bestellingen niet.
    // Niet ingelogd: een lege lijst, geen fout en geen crash.
    private val orders: Flow<List<CachedReservation>> =
        if (userId != null) orderRepository.observeOrders(userId) else flowOf(emptyList())

    // combine rekent opnieuw telkens één van de drie iets nieuws stuurt:
    // Room (andere lijst), de ticker (een minuut later) of het netwerk/de sync.
    // stateIn + WhileSubscribed(5_000): zoals bij Favorieten. Bij een rotatie start niets opnieuw.
    val uiState: StateFlow<OrdersUiState> = combine(
        orders,
        minuteTicker(),
        syncState
    ) { orders, now, sync ->
        // partition verdeelt in twee lijsten: wat aan de voorwaarde voldoet, en de rest.
        val (active, past) = orders.partition { isActive(it, now) }
        OrdersUiState(
            isLoading = false,
            active = active.sortedBy { it.pickupStart },
            past = past.sortedByDescending { it.pickupStart },
            isOffline = sync.isOffline,
            syncError = sync.syncError
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = OrdersUiState()
    )

    init {
        startSync()
        observeNetwork()
    }

    // Knop "Opnieuw proberen".
    fun onRetry() {
        syncState.update { it.copy(syncError = null) }
        startSync()
    }

    // Start (opnieuw) het bijhouden van Room vanuit Firestore.
    // Een fout stopt de snapshots(): daarna komt er niets meer binnen. Daarom een eigen Job
    // die we kunnen herstarten, los van de lijst uit Room (die blijft gewoon staan).
    private fun startSync() {
        val userId = userId ?: return
        // Eerst de oude stoppen, anders luisteren er twee tegelijk naar Firestore.
        syncJob?.cancel()
        syncJob = viewModelScope.launch {
            try {
                orderRepository.syncFromFirestore(userId)
            } catch (e: CancellationException) {
                // De Job werd gestopt (opnieuw starten of de ViewModel verdwijnt): geen fout.
                throw e
            } catch (e: Exception) {
                syncState.update { it.copy(syncError = R.string.orders_sync_failed) }
            }
        }
    }

    // G1: houdt bij of er internet is. Komt het terug na een fout, dan opnieuw proberen.
    // Zonder fout loopt de sync nog: Firestore stuurt de nieuwe gegevens dan zelf.
    private fun observeNetwork() {
        viewModelScope.launch {
            networkChecker.observeOnline().collect { online ->
                val previous = syncState.value
                syncState.update { it.copy(isOffline = !online) }
                if (online && previous.isOffline && previous.syncError != null) {
                    onRetry()
                }
            }
        }
    }

    // Actief: gereserveerd en het ophaalvenster is nog niet voorbij.
    private fun isActive(order: CachedReservation, now: Long): Boolean {
        return order.status == OrderStatus.RESERVED && order.pickupEnd > now
    }

    // Zelfde als in MyBagsViewModel. Geeft meteen het huidige tijdstip, daarna elke minuut.
    // Room stuurt niets als een ophaalvenster voorbijgaat (de rij verandert niet).
    // Zo schuift een bestelling vanzelf van Actief naar Vroeger.
    private fun minuteTicker(): Flow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(TICK_MS)
        }
    }

    companion object {
        // OrderRepository heeft de DAO uit Room nodig, NetworkChecker een Context.
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY])
                val dao = AppDatabase.getInstance(application).cachedReservationDao()
                OrdersViewModel(
                    orderRepository = OrderRepository(dao),
                    networkChecker = NetworkChecker(application)
                )
            }
        }
    }
}
