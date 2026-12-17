package com.example.mobiledevelopmentproject.ui.map

import com.example.mobiledevelopmentproject.data.model.MapPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MapFitTest {

    private val location = MapPoint(51.0, 4.0)

    // De ligging doet er niet toe, enkel de afstand telt. De latitude maakt elk punt herkenbaar.
    private fun store(km: Double) = MapStore(
        storeId = "$km",
        storeName = "Winkel",
        point = MapPoint(km, 4.0),
        distanceKm = km,
        bags = emptyList()
    )

    @Test
    fun showsLocationAndThreeNearestStores() {
        val stores = listOf(store(1.0), store(2.0), store(3.0), store(4.0))
        val expected = listOf(location, stores[0].point, stores[1].point, stores[2].point)
        assertEquals(expected, pointsToShow(location, stores))
    }

    @Test
    fun skipsOtherStoresThatAreTooFar() {
        val stores = listOf(store(1.0), store(40.0))
        assertEquals(listOf(location, stores[0].point), pointsToShow(location, stores))
    }

    @Test
    fun alwaysShowsTheNearestStore() {
        val stores = listOf(store(40.0), store(50.0))
        assertEquals(listOf(location, stores[0].point), pointsToShow(location, stores))
    }

    @Test
    fun distanceToRangeOnlyMovesWhenOutside() {
        assertEquals(0, distanceToRange(50, 10, 90))
        assertEquals(5, distanceToRange(5, 10, 90))
        assertEquals(-10, distanceToRange(100, 10, 90))
    }

    @Test
    fun storeCountIsOnlyKnownWhenLoaded() {
        assertNull(StoreMapUiState(isLoading = true).knownStoreCount)
        assertNull(StoreMapUiState(isLoading = false, isOffline = true).knownStoreCount)
        assertNull(StoreMapUiState(isLoading = false, error = 1).knownStoreCount)
        assertEquals(0, StoreMapUiState(isLoading = false).knownStoreCount)
        // Offline met winkels uit de cache: die tellen we wel.
        val cached = StoreMapUiState(isLoading = false, isOffline = true, stores = listOf(store(1.0)))
        assertEquals(1, cached.knownStoreCount)
    }
}
