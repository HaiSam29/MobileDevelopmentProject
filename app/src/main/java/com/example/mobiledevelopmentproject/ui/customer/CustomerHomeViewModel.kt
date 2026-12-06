package com.example.mobiledevelopmentproject.ui.customer

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.data.AuthRepository
import com.example.mobiledevelopmentproject.data.BagRepository
import com.example.mobiledevelopmentproject.data.location.ChosenLocation
import com.example.mobiledevelopmentproject.data.location.ChosenLocationRepository
import com.example.mobiledevelopmentproject.data.model.Bag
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

private const val METERS_PER_KM = 1000.0

// Eén pakket in de lijst, met de afstand tot de klant.
data class NearbyBag(val bag: Bag, val distanceKm: Double)

data class CustomerHomeUiState(
    // true tot de eerste lijst van Firestore binnen is: het scherm toont dan skeleton-kaarten.
    val isLoading: Boolean = true,
    val bags: List<NearbyBag> = emptyList(),
    // Waarom het laden mislukte, of null.
    @StringRes val error: Int? = null
)

// ViewModel van de lijst op Ontdekken: beschikbare pakketten, gesorteerd op afstand (K3),
// realtime bijgewerkt (K5). De lijst zit hier en niet in het scherm, dus ze blijft bij een rotatie.
class CustomerHomeViewModel(
    private val repository: AuthRepository = AuthRepository(),
    private val bagRepository: BagRepository = BagRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(CustomerHomeUiState())
    val uiState: StateFlow<CustomerHomeUiState> = _uiState.asStateFlow()

    // Het lopende volgen van de pakketten, zodat "Opnieuw proberen" het kan herstarten.
    private var bagsJob: Job? = null

    init {
        observeBags()
    }

    // Knop "Opnieuw proberen" na een fout.
    fun onRetry() {
        _uiState.update { it.copy(isLoading = true, error = null) }
        observeBags()
    }

    fun logout() {
        repository.logout()
        // Een volgende gebruiker op dit toestel mag de locatie van de vorige niet zien.
        ChosenLocationRepository.clear()
    }

    // K5, realtime: snapshots() in BagRepository stuurt een nieuwe lijst telkens een pakket in
    // Firestore verandert (nieuw pakket, iemand reserveert en quantityLeft daalt, uitverkocht).
    // combine rekent opnieuw als óf de pakketten, óf de locatie, óf de minuut verandert.
    private fun observeBags() {
        // Eerst de oude stoppen, anders luisteren er twee tegelijk naar Firestore.
        bagsJob?.cancel()
        bagsJob = viewModelScope.launch {
            combine(
                bagRepository.observeAvailableBags(),
                ChosenLocationRepository.location,
                minuteTicker()
            ) { bags, location, now ->
                toNearbyBags(bags, location, now)
            }
                // Een fout van Firestore (bv. geen toegang door de security rules) stopt de Flow:
                // daarna komt er niets meer binnen. Daarom start "Opnieuw proberen" alles opnieuw.
                .catch {
                    _uiState.update {
                        it.copy(isLoading = false, error = R.string.error_bags_load_failed)
                    }
                }
                .collect { nearbyBags ->
                    _uiState.update {
                        it.copy(isLoading = false, bags = nearbyBags, error = null)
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
}
