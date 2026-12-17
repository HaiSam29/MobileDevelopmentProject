package com.example.mobiledevelopmentproject.ui.map

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.data.model.MapPoint
import com.example.mobiledevelopmentproject.ui.common.formatDistance
import com.example.mobiledevelopmentproject.ui.common.formatPrice
import com.example.mobiledevelopmentproject.ui.discover.DiscoverUiState
import com.example.mobiledevelopmentproject.ui.theme.MobileDevelopmentProjectTheme

// De kaartjes bovenaan de Kaart-tab en de bottom sheet (ontwerp 04 in SCHERMEN.md).
// Allemaal stateless: de gegevens komen binnen als parameters, klikken worden gemeld.

private val CardShape = RoundedCornerShape(16.dp)

// Witte kaart met schaduw, zoals in het ontwerp. Gedeeld door alle kaartjes hieronder.
// widthIn: op een liggend scherm niet over de hele breedte, anders bedekken de kaartjes
// de knoppen onderaan de kaart.
// Geen eigen buitenmarge: de afstand tot de rand en tussen de kaartjes bepaalt MapScreen.
@Composable
private fun FloatingCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier
            .widthIn(max = 480.dp)
            .fillMaxWidth(),
        shape = CardShape,
        shadowElevation = 4.dp,
        content = content
    )
}

// "Pakketten in de buurt van {gemeente}" met rechts het aantal winkels.
// De gemeente komt uit DiscoverUiState: dezelfde als in Ontdekken.
@Composable
fun MapHeaderCard(
    state: DiscoverUiState,
    // null: nog niet bekend (laden of geen internet), dan tonen we geen aantal.
    storeCount: Int?,
    // false zonder internet: dan staat die melding al in een apart kaartje.
    showCityError: Boolean,
    onRetryCityClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FloatingCard(modifier = modifier) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // De gemeente wordt opgezocht: een spinner op de plaats van de pin.
            if (state.isLoadingCity) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_location_pin),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                val city = state.city
                if (city != null || state.isLoadingCity) {
                    Text(
                        text = stringResource(R.string.discover_nearby_label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = when {
                        city != null -> city
                        state.isLoadingCity -> stringResource(R.string.discover_city_loading)
                        // Geen gemeente (bv. geen internet): de algemene titel.
                        else -> stringResource(R.string.discover_nearby_fallback)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    // De algemene titel past niet op één lijn naast het aantal winkels.
                    maxLines = if (city == null) 2 else 1,
                    overflow = TextOverflow.Ellipsis
                )
                // Waarom er geen gemeente staat, zoals in de kop van Ontdekken.
                val cityError = state.cityError
                if (cityError != null && showCityError) {
                    Text(
                        text = stringResource(cityError),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                    if (state.canRetryCity) {
                        TextButton(onClick = onRetryCityClick, contentPadding = PaddingValues(0.dp)) {
                            Text(text = stringResource(R.string.button_retry), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            if (storeCount != null) {
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = pluralStringResource(R.plurals.map_store_count, storeCount, storeCount),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// Kaartje van de gekozen winkel: naam, "{n} pakketten · {afstand} km" en de knop "Bekijk".
@Composable
fun SelectedStoreCard(store: MapStore, onViewClick: () -> Unit, modifier: Modifier = Modifier) {
    FloatingCard(modifier = modifier) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = store.storeName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(
                        R.string.map_store_summary,
                        pluralStringResource(R.plurals.map_store_bags, store.bags.size, store.bags.size),
                        formatDistance(store.distanceKm)
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Button(onClick = onViewClick, shape = RoundedCornerShape(12.dp)) {
                Text(text = stringResource(R.string.button_view), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// Melding bovenaan de kaart: laden, geen winkels, geen internet of een fout.
// Met een spinner (laden) of een knop (bv. "Opnieuw proberen") als dat nodig is.
@Composable
fun MapMessageCard(
    text: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    showSpinner: Boolean = false,
    actionText: String? = null,
    onActionClick: () -> Unit = {}
) {
    FloatingCard(modifier = modifier) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showSpinner) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Icon(
                    painter = painterResource(if (isError) R.drawable.ic_error else R.drawable.ic_info),
                    contentDescription = null,
                    tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            if (actionText != null) {
                TextButton(onClick = onActionClick) {
                    Text(text = actionText, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

// Bottom sheet met de pakketten van één winkel: titel, aantal over en prijs.
// Een tik op een pakket opent het detail.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreBagsSheet(
    store: MapStore,
    onDismiss: () -> Unit,
    onBagClick: (bagId: String) -> Unit
) {
    // skipPartiallyExpanded: meteen helemaal open, de lijst is kort.
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        // verticalScroll: op een liggend scherm passen niet alle pakketten.
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            Text(
                text = stringResource(R.string.map_sheet_title, store.storeName),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
            )
            store.bags.forEachIndexed { index, bag ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 24.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
                SheetBagRow(bag = bag, onClick = { onBagClick(bag.bagId) })
            }
        }
    }
}

@Composable
private fun SheetBagRow(bag: MapBag, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = bag.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(R.string.bag_quantity_left, bag.quantityLeft),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = stringResource(R.string.bag_price, formatPrice(bag.price)),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun MapCardsPreview() {
    MobileDevelopmentProjectTheme {
        Column {
            MapHeaderCard(state = DiscoverUiState(hasLocation = true, city = "Mechelen"), storeCount = 3, showCityError = true, onRetryCityClick = {})
            SelectedStoreCard(
                store = MapStore(
                    storeId = "1",
                    storeName = "Bakkerij Het Korenaar",
                    point = MapPoint(51.03, 4.48),
                    distanceKm = 0.4,
                    bags = listOf(MapBag("a", "Broodpakket", 3.99, 2), MapBag("b", "Koekjes", 2.5, 1))
                ),
                onViewClick = {}
            )
        }
    }
}
