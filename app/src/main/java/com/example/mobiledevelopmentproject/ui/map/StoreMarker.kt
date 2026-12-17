package com.example.mobiledevelopmentproject.ui.map

import androidx.core.content.ContextCompat
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.data.model.MapPoint
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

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

// Winkels die dichter bij elkaar liggen, overlappen ook bij maximaal inzoomen: een marker (40 dp)
// is dan ongeveer 20 meter breed.
private const val SAME_PLACE_METERS = 25.0

// Afstand tussen twee markers naast elkaar, in markerbreedtes. Iets meer dan 1: een kleine opening.
private const val SPREAD_DISTANCE = 1.1

// Waar een marker komt: het punt op de kaart, en hoeveel markerbreedtes hij daarvan opschuift
// (x naar rechts, y naar onder).
internal data class MarkerSpot(val point: MapPoint, val shiftX: Double = 0.0, val shiftY: Double = 0.0)

// Geeft per storeId de plek van de marker. Een winkel alleen staat gewoon op haar eigen punt.
// Winkels op (bijna) dezelfde plek komen in een kring rond hun gemiddelde punt, zodat je ze allemaal
// ziet en kan aantikken. Twee winkels staan naast elkaar.
internal fun spreadStores(stores: List<MapStore>): Map<String, MarkerSpot> {
    val groups = mutableListOf<MutableList<MapStore>>()
    // Altijd dezelfde volgorde, zodat markers niet van plaats wisselen als de afstanden veranderen.
    stores.sortedBy { it.storeId }.forEach { store ->
        val group = groups.firstOrNull { distanceMeters(it.first().point, store.point) <= SAME_PLACE_METERS }
        if (group == null) groups.add(mutableListOf(store)) else group.add(store)
    }

    val spots = mutableMapOf<String, MarkerSpot>()
    groups.forEach { group ->
        if (group.size == 1) {
            spots[group.first().storeId] = MarkerSpot(group.first().point)
        } else {
            val center = MapPoint(
                latitude = group.map { it.point.latitude }.average(),
                longitude = group.map { it.point.longitude }.average()
            )
            // De straal waarbij twee buren op de kring SPREAD_DISTANCE uit elkaar staan.
            val radius = SPREAD_DISTANCE / 2 / sin(PI / group.size)
            group.forEachIndexed { index, store ->
                // Verdeeld over de cirkel, te beginnen links (PI).
                val angle = PI + 2 * PI * index / group.size
                spots[store.storeId] = MarkerSpot(center, radius * cos(angle), radius * sin(angle))
            }
        }
    }
    return spots
}

private fun distanceMeters(a: MapPoint, b: MapPoint): Double =
    GeoPoint(a.latitude, a.longitude).distanceToAsDouble(GeoPoint(b.latitude, b.longitude))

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
    val spots = spreadStores(stores)

    stores.forEach { store ->
        val markerId = STORE_MARKERS_PREFIX + store.storeId
        val marker = existing[markerId] ?: Marker(mapView).apply {
            id = markerId
            // Geen tekstballon van osmdroid: het kaartje bovenaan is in Compose gemaakt.
            infoWindow = null
            mapView.overlays.add(this)
        }
        val spot = spots.getValue(store.storeId)
        marker.position = GeoPoint(spot.point.latitude, spot.point.longitude)
        // Het anker is het punt van het icoon dat op de positie staat. Schuiven we het anker op, dan
        // schuift het icoon de andere kant op, op elk zoomniveau evenveel. Een tik schuift mee.
        marker.setAnchor(
            Marker.ANCHOR_CENTER - spot.shiftX.toFloat(),
            Marker.ANCHOR_CENTER - spot.shiftY.toFloat()
        )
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
