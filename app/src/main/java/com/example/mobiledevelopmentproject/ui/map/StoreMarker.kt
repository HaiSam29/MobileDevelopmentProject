package com.example.mobiledevelopmentproject.ui.map

import androidx.core.content.ContextCompat
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.data.model.MapPoint
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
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
