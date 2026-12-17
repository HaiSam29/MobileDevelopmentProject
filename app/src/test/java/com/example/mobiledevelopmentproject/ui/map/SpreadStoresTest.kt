package com.example.mobiledevelopmentproject.ui.map

import com.example.mobiledevelopmentproject.data.model.MapPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class SpreadStoresTest {

    private val place = MapPoint(51.2194, 4.4025)

    private fun store(id: String, point: MapPoint = place) = MapStore(
        storeId = id,
        storeName = "Winkel",
        point = point,
        distanceKm = 1.0,
        bags = emptyList()
    )

    @Test
    fun storeAloneStaysOnItsOwnPoint() {
        // 0.001 graden is ongeveer 110 meter: ver genoeg uit elkaar.
        val other = MapPoint(place.latitude + 0.001, place.longitude)
        val spots = spreadStores(listOf(store("a"), store("b", other)))
        assertEquals(MarkerSpot(place), spots["a"])
        assertEquals(MarkerSpot(other), spots["b"])
    }

    @Test
    fun twoStoresOnTheSamePlaceStandNextToEachOther() {
        val spots = spreadStores(listOf(store("a"), store("b")))
        assertEquals(-0.55, spots.getValue("a").shiftX, 0.001)
        assertEquals(0.55, spots.getValue("b").shiftX, 0.001)
        assertEquals(0.0, spots.getValue("a").shiftY, 0.001)
    }

    @Test
    fun noMarkersOverlapInAGroup() {
        for (count in 2..8) {
            val spots = spreadStores((1..count).map { store("$it") }).values.toList()
            for (i in spots.indices) for (j in i + 1 until spots.size) {
                val distance = hypot(spots[i].shiftX - spots[j].shiftX, spots[i].shiftY - spots[j].shiftY)
                assertTrue("$count winkels: $distance", distance > 1.0)
            }
        }
    }

    @Test
    fun orderOfTheListDoesNotMatter() {
        val stores = listOf(store("a"), store("b"), store("c"))
        assertEquals(spreadStores(stores), spreadStores(stores.reversed()))
    }
}
