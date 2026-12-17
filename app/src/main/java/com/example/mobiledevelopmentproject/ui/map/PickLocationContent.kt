package com.example.mobiledevelopmentproject.ui.map

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.data.model.MapPoint
import com.example.mobiledevelopmentproject.ui.theme.WarningText

// "Kies je locatie" (scherm 12 in SCHERMEN.md): de klant zet zelf een pin op de kaart.
// Hergebruikt PinMap van "Mijn winkel": tik om de pin te zetten, lang drukken om te verslepen.
// Stateless: de pin en de kaartpositie staan in MapViewModel.
@Composable
fun PickLocationContent(
    pin: MapPoint?,
    center: MapPoint,
    zoom: Double,
    permissionDenied: Boolean,
    isOffline: Boolean,
    onPinPlaced: (MapPoint) -> Unit,
    onPositionChange: (latitude: Double, longitude: Double, zoom: Double) -> Unit,
    onBackClick: () -> Unit,
    onUsePinClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
        // Liggend: kop en knop links, de kaart rechts over de volle hoogte. Boven en onder
        // elkaar bedekte de kop de kaart en bleef er te weinig hoogte over om een pin te zetten.
        Row(
            modifier = modifier.padding(horizontal = MAP_MARGIN, vertical = MAP_MARGIN_LANDSCAPE_VERTICAL),
            horizontalArrangement = Arrangement.spacedBy(MAP_MARGIN)
        ) {
            Column(
                modifier = Modifier
                    .width(MAP_LANDSCAPE_PANEL_WIDTH)
                    .fillMaxHeight()
            ) {
                // Na een weigering en zonder internet is de kop hoger: dan scrolt hij, de knop blijft staan.
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    PickLocationHeader(
                        permissionDenied = permissionDenied,
                        isOffline = isOffline,
                        onBackClick = onBackClick,
                        // Anders snijdt verticalScroll de schaduw af.
                        modifier = Modifier.padding(MAP_SHADOW_SPACE)
                    )
                }
                Spacer(modifier = Modifier.height(MAP_SPACING))
                UsePinButton(
                    enabled = pin != null,
                    onClick = onUsePinClick,
                    modifier = Modifier.padding(horizontal = MAP_SHADOW_SPACE)
                )
            }
            PinMap(
                pin = pin,
                center = center,
                zoom = zoom,
                onPinPlaced = onPinPlaced,
                onPositionChange = onPositionChange,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(MapShape)
            )
        }
    } else {
        // Dezelfde marge en afgeronde hoeken als de Kaart-tab.
        // De knop staat ónder de kaart en niet erover: zo blijft de verplichte bronvermelding
        // van OpenStreetMap (rechtsonder op de kaart) altijd zichtbaar.
        Column(
            modifier = modifier.padding(MAP_MARGIN),
            verticalArrangement = Arrangement.spacedBy(MAP_MARGIN)
        ) {
            // De hoogte van de kop over de kaart: de pin mag er niet achter vallen.
            var headerHeight by remember { mutableIntStateOf(0) }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(MapShape)
            ) {
                PinMap(
                    pin = pin,
                    center = center,
                    zoom = zoom,
                    onPinPlaced = onPinPlaced,
                    onPositionChange = onPositionChange,
                    modifier = Modifier.fillMaxSize(),
                    coveredTop = headerHeight
                )
                PickLocationHeader(
                    permissionDenied = permissionDenied,
                    isOffline = isOffline,
                    onBackClick = onBackClick,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .onSizeChanged { headerHeight = it.height }
                        .padding(MAP_EDGE)
                )
            }
            UsePinButton(enabled = pin != null, onClick = onUsePinClick)
        }
    }
}

// Kaartje bovenaan met pijl terug, titel en uitleg.
// Na een weigering staat er één korte regel bij, zodat er (ook liggend) genoeg kaart zichtbaar blijft.
@Composable
private fun PickLocationHeader(
    permissionDenied: Boolean,
    isOffline: Boolean,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBackClick) {
                Icon(
                    painter = painterResource(R.drawable.ic_back),
                    contentDescription = stringResource(R.string.action_back)
                )
            }
            Column {
                Text(
                    text = stringResource(R.string.pick_location_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.map_pin_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                // Waarom de klant nu zelf een plek kiest.
                if (permissionDenied) {
                    Text(
                        text = stringResource(R.string.location_permission_denied),
                        style = MaterialTheme.typography.bodyMedium,
                        color = WarningText
                    )
                }
                // Zonder internet laadt osmdroid enkel kaartdelen uit zijn cache.
                if (isOffline) {
                    Text(
                        text = stringResource(R.string.map_pin_offline),
                        style = MaterialTheme.typography.bodyMedium,
                        color = WarningText
                    )
                }
            }
        }
    }
}

// "Gebruik deze locatie". Uitgeschakeld zolang er nog geen pin staat.
@Composable
private fun UsePinButton(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        Text(text = stringResource(R.string.button_use_location), fontWeight = FontWeight.SemiBold)
    }
}
