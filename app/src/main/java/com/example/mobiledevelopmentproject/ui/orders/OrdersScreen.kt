package com.example.mobiledevelopmentproject.ui.orders

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.data.local.CachedReservation
import com.example.mobiledevelopmentproject.data.model.OrderStatus
import com.example.mobiledevelopmentproject.ui.common.EmptyState
import com.example.mobiledevelopmentproject.ui.common.NoInternetState
import com.example.mobiledevelopmentproject.ui.common.OfflineBanner
import com.example.mobiledevelopmentproject.ui.common.PickupCodeBox
import com.example.mobiledevelopmentproject.ui.common.formatDate
import com.example.mobiledevelopmentproject.ui.common.formatTime
import com.example.mobiledevelopmentproject.ui.common.isToday
import com.example.mobiledevelopmentproject.ui.theme.MobileDevelopmentProjectTheme
import java.util.Date

private val CardShape = RoundedCornerShape(16.dp)
private val ChipShape = RoundedCornerShape(50)

// K10 (Mohamed): tab Bestellingen (ontwerp 06). Ophaalcode en status, enkel uit Room, dus ook offline.
// Geen Firebase hier: alles komt uit de ViewModel.
@Composable
fun OrdersScreen(
    onDiscoverClick: () -> Unit,
    viewModel: OrdersViewModel = viewModel(factory = OrdersViewModel.Factory)
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Bewaart de scrollpositie, ook bij een rotatie (G2).
    val listState = rememberLazyListState()

    OrdersContent(
        uiState = uiState,
        listState = listState,
        onRetry = viewModel::onRetry,
        onDiscoverClick = onDiscoverClick
    )
}

// Stateless: toont enkel de uiState. Zo werkt de preview zonder ViewModel.
@Composable
fun OrdersContent(
    uiState: OrdersUiState,
    onRetry: () -> Unit,
    onDiscoverClick: () -> Unit,
    listState: LazyListState = rememberLazyListState()
) {
    Scaffold(
        // Grijze achtergrond, zodat de witte kaarten opvallen.
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        // De kop zelf blijft wit.
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                OrdersTopBar()
            }
        }
    ) { innerPadding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)

        // Precies één van de vijf: laden, geen internet, fout, leeg of de lijst.
        when {
            uiState.isLoading -> Box(modifier = contentModifier, contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            // G1: offline en niets bewaard. "Nog geen bestellingen" zou misschien niet kloppen.
            uiState.showNoInternet -> NoInternetState(
                title = stringResource(R.string.no_internet_title),
                text = stringResource(R.string.orders_no_internet_text),
                retryText = stringResource(R.string.button_retry),
                onRetryClick = onRetry,
                modifier = contentModifier
            )
            // Wel internet, maar laden mislukte (bv. security rules). NoInternetState zou liegen.
            uiState.showSyncFailed -> EmptyState(
                icon = R.drawable.ic_error,
                title = stringResource(R.string.orders_sync_failed),
                text = "",
                buttonText = stringResource(R.string.button_retry),
                onButtonClick = onRetry,
                modifier = contentModifier
            )
            // Een lege lijst is geen fout: we tonen uitleg en een weg naar Ontdekken (G1).
            uiState.isEmpty -> EmptyState(
                icon = R.drawable.ic_tab_orders,
                title = stringResource(R.string.orders_empty_title),
                text = stringResource(R.string.orders_empty_text),
                buttonText = stringResource(R.string.orders_empty_button),
                onButtonClick = onDiscoverClick,
                modifier = contentModifier
            )
            else -> OrdersList(uiState = uiState, listState = listState, modifier = contentModifier)
        }
    }
}

@Composable
private fun OrdersList(uiState: OrdersUiState, listState: LazyListState, modifier: Modifier) {
    LazyColumn(
        modifier = modifier,
        state = listState,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Bovenaan: waarom de lijst misschien niet actueel is.
        if (uiState.showOfflineBanner) {
            item { OfflineBanner(text = stringResource(R.string.orders_offline)) }
        } else if (uiState.showSyncFailedBanner) {
            item { OfflineBanner(text = stringResource(R.string.orders_sync_failed_banner)) }
        }

        if (uiState.active.isNotEmpty()) {
            item { SectionHeader(text = stringResource(R.string.orders_section_active)) }
            // key: zo weet Compose welke kaart welke is als een bestelling verschuift.
            items(uiState.active, key = { it.id }) { order ->
                ActiveOrderCard(order = order)
            }
        }

        if (uiState.past.isNotEmpty()) {
            item { SectionHeader(text = stringResource(R.string.orders_section_past)) }
            items(uiState.past, key = { it.id }) { order ->
                PastOrderCard(order = order)
            }
        }
    }
}

// Kop "Bestellingen" met een lijn eronder, zoals bij Favorieten.
@Composable
private fun OrdersTopBar() {
    Column(modifier = Modifier.statusBarsPadding()) {
        Text(
            text = stringResource(R.string.orders_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp)
        )
        HorizontalDivider()
    }
}

// "Actief" of "Vroeger" boven een groep kaarten.
@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp)
    )
}

// Een actieve bestelling: winkel, pakket, status, ophaalcode en ophaaluur. Groene rand.
@Composable
fun ActiveOrderCard(order: CachedReservation, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = order.storeName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.order_title_quantity, order.bagTitle, order.quantity),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                OrderStatusChip(status = order.status, isExpired = false)
            }

            // Oude of kapotte gegevens zonder code: geen leeg vak tonen.
            if (order.pickupCode.isNotEmpty()) {
                PickupCodeBox(code = order.pickupCode)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.ic_clock),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = pickupText(order),
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
    }
}

// Een vroegere bestelling: pakket, "Winkel · 24/10" en de status. Dunne grijze rand.
@Composable
fun PastOrderCard(order: CachedReservation, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = order.bagTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(
                        R.string.order_store_date,
                        order.storeName,
                        formatDate(Date(order.pickupStart))
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            // Gereserveerd maar in Vroeger: het venster is voorbij zonder ophalen, dus "Verlopen".
            OrderStatusChip(status = order.status, isExpired = order.status == OrderStatus.RESERVED)
        }
    }
}

// Klein afgerond label met de status.
// "Verlopen" is enkel een label op het scherm: in Room en Firestore blijft de status "reserved".
// De status aanpassen is werk voor de handelaar of de server, niet voor het scherm van de klant.
@Composable
fun OrderStatusChip(status: OrderStatus, isExpired: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    // Tekst, achtergrond en tekstkleur per status. Kleuren uit het thema, zodat ze overal kloppen.
    val (label, background, content) = when {
        isExpired -> Triple(R.string.order_status_expired, colors.surfaceVariant, colors.onSurfaceVariant)
        status == OrderStatus.RESERVED ->
            Triple(R.string.order_status_reserved, colors.primaryContainer, colors.onPrimaryContainer)
        status == OrderStatus.COLLECTED ->
            Triple(R.string.order_status_collected, colors.surfaceVariant, colors.onSurfaceVariant)
        else -> Triple(R.string.order_status_cancelled, colors.errorContainer, colors.onErrorContainer)
    }
    StatusLabel(text = stringResource(label), background = background, content = content, modifier = modifier)
}

@Composable
private fun StatusLabel(text: String, background: Color, content: Color, modifier: Modifier) {
    Surface(modifier = modifier, shape = ChipShape, color = background) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = content,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

// "Ophalen vandaag 17:00 – 18:30" of "Ophalen op 24/12, 17:00 – 18:30".
@Composable
private fun pickupText(order: CachedReservation): String {
    val start = Date(order.pickupStart)
    val end = Date(order.pickupEnd)
    return if (isToday(start)) {
        stringResource(R.string.order_pickup_today, formatTime(start), formatTime(end))
    } else {
        stringResource(R.string.order_pickup_date, formatDate(start), formatTime(start), formatTime(end))
    }
}

@Preview(showBackground = true)
@Composable
private fun OrdersContentPreview() {
    val now = System.currentTimeMillis()
    val hour = 60 * 60 * 1000L
    val day = 24 * hour
    MobileDevelopmentProjectTheme {
        OrdersContent(
            uiState = OrdersUiState(
                isLoading = false,
                active = listOf(
                    previewOrder("1", "Verrassingspakket brood", "Bakkerij Het Korenaar", "K7P2QX",
                        start = now + hour, status = OrderStatus.RESERVED)
                ),
                past = listOf(
                    previewOrder("2", "Groenten en fruit", "Superette Van Dyck", "A3B4C5",
                        start = now - 3 * day, status = OrderStatus.COLLECTED),
                    previewOrder("3", "Pizza- en pastabox", "Pizzeria Da Luca", "Z9Y8X7",
                        start = now - 8 * day, status = OrderStatus.CANCELLED)
                )
            ),
            onRetry = {},
            onDiscoverClick = {}
        )
    }
}

// Voorbeeldbestelling voor de preview, ophaalvenster van anderhalf uur.
private fun previewOrder(
    id: String,
    title: String,
    store: String,
    code: String,
    start: Long,
    status: OrderStatus
): CachedReservation {
    return CachedReservation(
        id = id,
        userId = "preview",
        bagId = "bag$id",
        bagTitle = title,
        storeName = store,
        quantity = 1,
        pickupCode = code,
        pickupStart = start,
        pickupEnd = start + 90 * 60 * 1000L,
        status = status,
        createdAt = start
    )
}
