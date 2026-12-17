package com.example.mobiledevelopmentproject.ui.map

import androidx.core.content.ContextCompat
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.data.model.MapPoint
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker

// Herkent de winkelmarker tussen de andere markers.
private const val STORE_MARKER_ID = "store"

// Toont één winkel als groene marker (stijl uit het ontwerp). Bedoeld voor de update-callback
// van OsmMap, op dezelfde manier als showMyLocation: maakt de marker aan als hij er nog niet is
// en zet hem op de juiste plek.
fun showStoreMarker(mapView: MapView, store: MapPoint) {
    var marker = mapView.overlays.filterIsInstance<Marker>().firstOrNull { it.id == STORE_MARKER_ID }
    if (marker == null) {
        marker = createStoreMarker(mapView)
        mapView.overlays.add(marker)
    }
    marker.position = GeoPoint(store.latitude, store.longitude)
    // Opnieuw tekenen, anders zie je de nieuwe plek pas bij de volgende beweging.
    mapView.invalidate()
}

private fun createStoreMarker(mapView: MapView): Marker {
    return Marker(mapView).apply {
        id = STORE_MARKER_ID
        icon = ContextCompat.getDrawable(mapView.context, R.drawable.ic_store_marker)
        // Het midden van de cirkel staat op de winkel.
        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        // Geen tekstballon bij een tik.
        infoWindow = null
        setOnMarkerClickListener { _, _ -> true }
    }
}

// Begin van het id van een marker op de Kaart-tab, gevolgd door het storeId.
private const val STORE_MARKERS_PREFIX = "store_"

// Toont alle winkels met beschikbare pakketten op de Kaart-tab (K4). Bedoeld voor de
// update-callback van OsmMap: de kaart zelf blijft dezelfde, enkel de markers veranderen.
// - winkels die er niet meer zijn: marker weg
// - nieuwe winkels: nieuwe marker
// - bestaande winkels: enkel plek, icoon (gekozen of niet) en klik bijwerken
fun showStoreMarkers(
    mapView: MapView,
    stores: List<MapStore>,
    selectedStoreId: String?,
    onStoreClick: (storeId: String) -> Unit
) {
    val existing = mapView.overlays
        .filterIsInstance<Marker>()
        .filter { it.id.orEmpty().startsWith(STORE_MARKERS_PREFIX) }
        .associateBy { it.id }
    val wantedIds = stores.map { STORE_MARKERS_PREFIX + it.storeId }.toSet()

    existing.values
        .filter { it.id !in wantedIds }
        .forEach { mapView.overlays.remove(it) }

    val context = mapView.context
    val normalIcon = ContextCompat.getDrawable(context, R.drawable.ic_store_marker)
    val selectedIcon = ContextCompat.getDrawable(context, R.drawable.ic_store_marker_selected)

    stores.forEach { store ->
        val markerId = STORE_MARKERS_PREFIX + store.storeId
        val marker = existing[markerId] ?: Marker(mapView).apply {
            id = markerId
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            // Geen tekstballon van osmdroid: het kaartje bovenaan is in Compose gemaakt.
            infoWindow = null
            mapView.overlays.add(this)
        }
        marker.position = GeoPoint(store.point.latitude, store.point.longitude)
        marker.icon = if (store.storeId == selectedStoreId) selectedIcon else normalIcon
        // Elke keer opnieuw zetten, zodat de marker altijd de nieuwste callback gebruikt.
        // true: de tik is afgehandeld, osmdroid verschuift de kaart dan niet.
        marker.setOnMarkerClickListener { _, _ ->
            onStoreClick(store.storeId)
            true
        }
    }
    mapView.invalidate()
}

// Voegt een marker (blauwe stip of gekozen pin) toe onder de winkels. osmdroid geeft een tik eerst aan
// de bovenste marker: lag de stip boven een winkel, dan ving ze de tik op die winkel op.
// Zijn er nog geen winkels, dan komt de marker achteraan: winkels komen er later vanzelf boven.
fun addBelowStoreMarkers(mapView: MapView, marker: Marker) {
    val firstStore = mapView.overlays.indexOfFirst {
        it is Marker && it.id.orEmpty().startsWith(STORE_MARKERS_PREFIX)
    }
    if (firstStore == -1) mapView.overlays.add(marker) else mapView.overlays.add(firstStore, marker)
}

// Een tik op een lege plek van de kaart roept onTap op (bv. om het kaartje te sluiten).
// Eén keer toevoegen: de listener leest de nieuwste callback via de lambda van de aanroeper.
fun addMapTapListener(mapView: MapView, onTap: () -> Unit) {
    if (mapView.overlays.any { it is MapEventsOverlay }) return
    val receiver = object : MapEventsReceiver {
        override fun singleTapConfirmedHelper(point: GeoPoint): Boolean {
            onTap()
            return true
        }

        override fun longPressHelper(point: GeoPoint): Boolean = false
    }
    // Index 0 = onderste overlay: de markers liggen erboven en krijgen een tik dus eerst.
    mapView.overlays.add(0, MapEventsOverlay(receiver))
}
