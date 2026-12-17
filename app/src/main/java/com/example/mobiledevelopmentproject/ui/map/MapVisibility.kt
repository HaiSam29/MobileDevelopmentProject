package com.example.mobiledevelopmentproject.ui.map

import com.example.mobiledevelopmentproject.data.model.MapPoint
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView

// Hulpfuncties om iets op de kaart in beeld te brengen. Alle afmetingen zijn in pixels.

// Onthoudt de vorige waarde. De update van de kaart loopt bij elke recompositie, maar de kaart mag
// maar één keer opschuiven per verandering: anders kan de gebruiker zelf niet meer verschuiven.
// Een gewone klasse en geen mutableStateOf: het scherm hoeft niet te hertekenen als dit verandert.
class ChangeTracker {
    private var last: Any? = null

    fun isNew(value: Any): Boolean {
        if (value == last) return false
        last = value
        return true
    }
}

// Schuift de kaart net genoeg op zodat point in beeld staat: minstens top onder de bovenrand
// (daar kunnen kaartjes over de kaart liggen) en minstens margin van de andere randen.
// Staat het punt al goed, dan beweegt de kaart niet.
fun keepPointVisible(mapView: MapView, point: MapPoint, top: Int, margin: Int) {
    whenLaidOut(mapView) {
        val projection = mapView.projection
        val position = projection.toPixels(GeoPoint(point.latitude, point.longitude), null)
        val moveX = distanceToRange(position.x, margin, mapView.width - margin)
        val moveY = distanceToRange(position.y, top, mapView.height - margin)
        if (moveX != 0 || moveY != 0) {
            // Moet het punt naar beneden, dan ligt het nieuwe midden even ver naar boven.
            val newCenter = projection.fromPixels(mapView.width / 2 - moveX, mapView.height / 2 - moveY)
            mapView.controller.animateTo(newCenter)
        }
    }
}

// Zoomt en verschuift de kaart zodat alle punten in beeld zijn, in het vrije stuk tussen
// top en bottom (daar liggen kaartjes en knoppen over de kaart). Nooit verder in dan maxZoom.
fun showAllPoints(mapView: MapView, points: List<MapPoint>, top: Int, bottom: Int, margin: Int, maxZoom: Double) {
    whenLaidOut(mapView) {
        val box = BoundingBox.fromGeoPoints(points.map { GeoPoint(it.latitude, it.longitude) })
        val freeWidth = mapView.width - 2 * margin
        val freeHeight = mapView.height - top - bottom - 2 * margin
        if (freeWidth > 0 && freeHeight > 0) {
            val fitZoom = MapView.getTileSystem().getBoundingBoxZoom(box, freeWidth, freeHeight)
            // Liggen alle punten op dezelfde plek, dan is er geen zoom te berekenen (bijna 0).
            val zoom = if (fitZoom < 1.0) maxZoom else minOf(fitZoom, maxZoom)

            // Een lopende beweging stoppen, anders overschrijft die onze positie.
            mapView.controller.stopAnimation(false)
            mapView.controller.setZoom(zoom)
            mapView.controller.setCenter(box.centerWithDateLine)
            // Nu staat het midden in het midden van de hele kaart. Opschuiven naar het midden van het vrije stuk.
            val center = mapView.projection.fromPixels(mapView.width / 2, mapView.height / 2 - (top - bottom) / 2)
            mapView.controller.setCenter(center)
        }
    }
}

// Hoeveel value moet opschuiven om tussen min en max te liggen. 0 als dat al zo is.
internal fun distanceToRange(value: Int, min: Int, max: Int): Int = when {
    value < min -> min - value
    value > max -> max - value
    else -> 0
}

// Vóór de eerste layout (bv. net na een rotatie) kent de kaart haar grootte nog niet: dan wachten we even.
private fun whenLaidOut(mapView: MapView, action: () -> Unit) {
    if (mapView.isLayoutOccurred) {
        action()
    } else {
        // post: tijdens de eerste layout zelf staat de kaart nog niet op haar definitieve plek.
        mapView.addOnFirstLayoutListener { _, _, _, _, _ -> mapView.post { action() } }
    }
}
