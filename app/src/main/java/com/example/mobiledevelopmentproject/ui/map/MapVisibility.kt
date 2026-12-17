package com.example.mobiledevelopmentproject.ui.map

import com.example.mobiledevelopmentproject.data.model.MapPoint
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView

// Schuift de kaart net genoeg naar beneden zodat point minstens minTop pixels onder de bovenrand
// van de kaart staat. Nodig als er kaartjes over de bovenkant van de kaart liggen.
// Staat het punt al laag genoeg, dan beweegt de kaart niet.
fun keepPointBelow(mapView: MapView, point: MapPoint, minTop: Int) {
    val moveIfNeeded = {
        val projection = mapView.projection
        val y = projection.toPixels(GeoPoint(point.latitude, point.longitude), null).y
        if (y < minTop) {
            // Het nieuwe midden ligt even ver naar boven als het punt naar beneden moet.
            val newCenter = projection.fromPixels(mapView.width / 2, mapView.height / 2 - (minTop - y))
            mapView.controller.animateTo(newCenter)
        }
    }
    // Vóór de eerste layout (bv. net na een rotatie) kent de kaart haar grootte nog niet.
    if (mapView.isLayoutOccurred) {
        moveIfNeeded()
    } else {
        mapView.addOnFirstLayoutListener { _, _, _, _, _ -> moveIfNeeded() }
    }
}
