package com.example.mobiledevelopmentproject.ui.map

import android.annotation.SuppressLint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.data.model.MapPoint
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsDisplay
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker

// Herkent de pin tussen de andere markers op de kaart (bv. de eigen locatie).
private const val PIN_MARKER_ID = "pin"

// Zo ver blijft de punt van de pin van de bovenrand: de hoogte van ic_pin_marker (44 dp) en wat ruimte.
// internal: MapScreen houdt dezelfde ruimte vrij boven een gekozen pin.
internal val PIN_SPACE_TOP = 52.dp
// En van de andere randen: de halve breedte van de pin en wat ruimte.
private val PIN_SPACE = 24.dp

// Kaart waarop de gebruiker één pin zet met een tik, of de pin versleept
// (lang drukken op de pin en dan slepen).
// onPinPlaced wordt enkel opgeroepen na een tik (op de kaart of op de pin) of als de pin losgelaten wordt,
// nooit tijdens het slepen of het verschuiven van de kaart. Zo vraagt de ViewModel
// niet bij elke beweging een adres op.
// De pin zelf staat in de ViewModel: deze composable tekent enkel wat in pin staat.
// recenterRequest: verandert dit getal, dan schuift de kaart naar de pin
// (bv. nadat de ViewModel de pin op een getypt adres gezet heeft).
@Composable
fun PinMap(
    pin: MapPoint?,
    center: MapPoint,
    zoom: Double,
    onPinPlaced: (MapPoint) -> Unit,
    modifier: Modifier = Modifier,
    onPositionChange: (latitude: Double, longitude: Double, zoom: Double) -> Unit = { _, _, _ -> },
    recenterRequest: Int = 0,
    // false: de pin ligt vast (bv. terwijl "Mijn winkel" opslaat). De kaart zelf blijft beweegbaar.
    enabled: Boolean = true,
    // Hoeveel pixels bovenaan bedekt zijn door een kop die over de kaart ligt.
    coveredTop: Int = 0
) {
    // De overlays blijven bestaan over recomposities heen en moeten toch de laatste callback gebruiken.
    val currentOnPinPlaced by rememberUpdatedState { point: MapPoint -> if (enabled) onPinPlaced(point) }
    // Welke recenterRequest al uitgevoerd is. Start op de huidige waarde: een nieuwe kaart
    // (bv. na een rotatie) start al op center en hoeft dus niet nog eens te schuiven.
    // Een gewone holder en geen mutableStateOf: het scherm hoeft niet te hertekenen als dit verandert.
    val recenter = remember { RecenterTracker(handled = recenterRequest) }
    val visibility = remember { ChangeTracker() }
    val density = LocalDensity.current
    val spaceTop = with(density) { PIN_SPACE_TOP.roundToPx() }
    val space = with(density) { PIN_SPACE.roundToPx() }

    OsmMap(
        latitude = center.latitude,
        longitude = center.longitude,
        zoom = zoom,
        modifier = modifier,
        onPositionChange = onPositionChange,
        update = { mapView ->
            // De eerste keer (en na een rotatie, want dan is er een nieuwe MapView)
            // is er nog geen tik-overlay.
            if (mapView.overlays.none { it is MapEventsOverlay }) {
                addTapListener(mapView) { currentOnPinPlaced(it) }
                keepTouchesInMap(mapView)
            }
            // De zoomknoppen van osmdroid rechts in het midden, zoals op de Kaart-tab:
            // onderaan vielen ze achter de uitleg "Tik op de kaart of versleep de pin".
            mapView.zoomController.display.setPositions(
                false,
                CustomZoomButtonsDisplay.HorizontalPosition.RIGHT,
                CustomZoomButtonsDisplay.VerticalPosition.CENTER
            )
            showPin(mapView, pin, isDraggable = enabled) { currentOnPinPlaced(it) }
            if (recenterRequest != recenter.handled) {
                recenter.handled = recenterRequest
                pin?.let { mapView.controller.animateTo(GeoPoint(it.latitude, it.longitude)) }
                // De pin komt al in het midden: hieronder niet nog eens opschuiven.
                visibility.isNew(pin to coveredTop)
            }
            // Een nieuwe plek dicht bij de rand, of na een rotatie: de pin helemaal in beeld brengen.
            if (visibility.isNew(pin to coveredTop) && pin != null) {
                keepPointVisible(mapView, pin, top = coveredTop + spaceTop, margin = space)
            }
        }
    )
}

private class RecenterTracker(var handled: Int)

// Een tik op de kaart zet de pin op die plek.
private fun addTapListener(mapView: MapView, onTap: (MapPoint) -> Unit) {
    val receiver = object : MapEventsReceiver {
        override fun singleTapConfirmedHelper(point: GeoPoint): Boolean {
            onTap(MapPoint(point.latitude, point.longitude))
            return true
        }

        // false: lang drukken laten we over aan de pin, om die te verslepen.
        override fun longPressHelper(point: GeoPoint): Boolean = false
    }
    // Index 0 = onderste overlay. De pin ligt erboven en krijgt een tik dus eerst.
    mapView.overlays.add(0, MapEventsOverlay(receiver))
}

// De kaart staat in een scrollbaar formulier. Zonder dit pikt het formulier
// het slepen af en scrollt het scherm in plaats van de kaart.
@SuppressLint("ClickableViewAccessibility")
private fun keepTouchesInMap(mapView: MapView) {
    mapView.setOnTouchListener { view, _ ->
        view.parent.requestDisallowInterceptTouchEvent(true)
        // false: de MapView verwerkt de aanraking daarna zelf nog.
        false
    }
}

// Zet de pin op de juiste plek, maakt hem aan als hij er nog niet is,
// of haalt hem weg als pin null is.
private fun showPin(mapView: MapView, pin: MapPoint?, isDraggable: Boolean, onDragEnd: (MapPoint) -> Unit) {
    // Zoeken op id en niet op "de eerste Marker": er kunnen meer markers op de kaart staan.
    var marker = mapView.overlays.filterIsInstance<Marker>().firstOrNull { it.id == PIN_MARKER_ID }

    if (pin == null) {
        marker?.let { mapView.overlays.remove(it) }
    } else {
        if (marker == null) {
            marker = createMarker(mapView, onDragEnd)
            mapView.overlays.add(marker)
        }
        marker.position = GeoPoint(pin.latitude, pin.longitude)
        marker.isDraggable = isDraggable
    }
    // Opnieuw tekenen, anders zie je de nieuwe plek pas bij de volgende beweging.
    mapView.invalidate()
}

private fun createMarker(mapView: MapView, onDragEnd: (MapPoint) -> Unit): Marker {
    return Marker(mapView).apply {
        id = PIN_MARKER_ID
        icon = ContextCompat.getDrawable(mapView.context, R.drawable.ic_pin_marker)
        // De punt onderaan de pin staat op de gekozen plek.
        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
        // Geen tekstballon bij een tik op de pin.
        infoWindow = null
        // Een tik op de pin zelf doet hetzelfde als loslaten: het adres opnieuw opzoeken.
        // Handig als de vorige opzoeking mislukte (bv. zonder internet).
        // true: osmdroid moet de tik niet meer zelf afhandelen (anders centreert het de kaart).
        setOnMarkerClickListener { clickedMarker, _ ->
            onDragEnd(MapPoint(clickedMarker.position.latitude, clickedMarker.position.longitude))
            true
        }
        setOnMarkerDragListener(object : Marker.OnMarkerDragListener {
            override fun onMarkerDragStart(marker: Marker) {}

            override fun onMarkerDrag(marker: Marker) {}

            override fun onMarkerDragEnd(marker: Marker) {
                onDragEnd(MapPoint(marker.position.latitude, marker.position.longitude))
            }
        })
    }
}
