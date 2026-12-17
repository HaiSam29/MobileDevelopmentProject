package com.example.mobiledevelopmentproject.ui.bagdetail

import android.content.res.Configuration
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.data.model.Bag
import com.example.mobiledevelopmentproject.data.model.MapPoint
import com.example.mobiledevelopmentproject.data.model.Reservation
import com.example.mobiledevelopmentproject.ui.common.NoInternetState
import com.example.mobiledevelopmentproject.ui.common.OfflineBanner
import com.example.mobiledevelopmentproject.ui.common.formatDate
import com.example.mobiledevelopmentproject.ui.common.formatDistance
import com.example.mobiledevelopmentproject.ui.common.formatPrice
import com.example.mobiledevelopmentproject.ui.common.formatTime
import com.example.mobiledevelopmentproject.ui.common.isToday
import com.example.mobiledevelopmentproject.ui.common.PickupCodeBox // K9 (Mohamed)
import com.example.mobiledevelopmentproject.ui.map.OsmMap
import com.example.mobiledevelopmentproject.ui.map.showStoreMarker
import com.example.mobiledevelopmentproject.ui.theme.FavoriteHeart
import com.example.mobiledevelopmentproject.ui.theme.MobileDevelopmentProjectTheme
import com.example.mobiledevelopmentproject.ui.theme.WarningBackground
import com.example.mobiledevelopmentproject.ui.theme.WarningText

// Staand: de foto over de volle breedte, in de verhouding van een gewone foto (4:3).
private const val PHOTO_ASPECT_RATIO = 4f / 3f
// Liggend: de foto links op 40% van de breedte, de info rechts op 60%.
private const val LANDSCAPE_PHOTO_WEIGHT = 0.4f
private const val LANDSCAPE_INFO_WEIGHT = 0.6f
// De kaart vult de lege ruimte onderaan, maar wordt nooit kleiner dan dit.
private val SmallMapMinHeight = 200.dp
private const val SMALL_MAP_ZOOM = 16.0
private val CardShape = RoundedCornerShape(16.dp)

// Detailscherm van een pakket (K7, ontwerp 05). Staat buiten de tabs, dus zonder navigatiebalk.
// Reserveren (K8) en het hartje (K12) zijn van Mohamed.
// K12 (Mohamed): het hartje werkt nu via viewModel::onFavoriteClick, de parameter onFavoriteClick is weg.
// K8 (Mohamed): de aantal-knoppen en "Reserveer" werken nu via de ViewModel
// (viewModel::onDecreaseQuantity, ::onIncreaseQuantity, ::onReserveClick), de parameters zijn weg.
@Composable
fun BagDetailScreen(
    onBackClick: () -> Unit,
    viewModel: BagDetailViewModel = viewModel(factory = BagDetailViewModel.Factory)
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val bag = uiState.bag
    val error = uiState.error

    // K8 (Mohamed): bevestiging na een gelukte reservatie. Staat in de UiState, dus blijft bij een rotatie.
    uiState.reservation?.let { reservation ->
        ReservationDialog(reservation = reservation, onDismiss = viewModel::onReservationDialogDismiss)
    }

    // De achtergrond loopt door onder de statusbalk, zoals de foto in het ontwerp.
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        // Precies één van de vijf: laden, verwijderd, geen internet, fout of het pakket.
        when {
            uiState.isLoading -> LoadingContent(onBackClick = onBackClick)
            uiState.isDeleted -> DeletedContent(onBackClick = onBackClick)
            uiState.showNoInternet -> NoInternetContent(
                onRetryClick = viewModel::onRetry,
                onBackClick = onBackClick
            )
            error != null || bag == null -> ErrorContent(
                messageRes = error ?: R.string.error_bag_load_failed,
                onRetryClick = viewModel::onRetry,
                onBackClick = onBackClick
            )
            else -> BagDetailContent(
                state = uiState,
                bag = bag,
                onBackClick = onBackClick,
                onFavoriteClick = viewModel::onFavoriteClick, // K12 (Mohamed)
                onDecreaseQuantity = viewModel::onDecreaseQuantity, // K8 (Mohamed)
                onIncreaseQuantity = viewModel::onIncreaseQuantity, // K8 (Mohamed)
                onReserveClick = viewModel::onReserveClick // K8 (Mohamed)
            )
        }
    }
}

@Composable
private fun BagDetailContent(
    state: BagDetailUiState,
    bag: Bag,
    onBackClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    onDecreaseQuantity: () -> Unit,
    onIncreaseQuantity: () -> Unit,
    onReserveClick: () -> Unit
) {
    // De balk onderaan is in beide standen dezelfde, enkel de plaats verschilt.
    val reserveSection = @Composable {
        ReserveSection(
            state = state,
            bag = bag,
            onDecreaseQuantity = onDecreaseQuantity,
            onIncreaseQuantity = onIncreaseQuantity,
            onReserveClick = onReserveClick
        )
    }

    if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
        // Liggend: foto links over de volle hoogte, info en balk rechts. Onder elkaar zou er
        // maar een smalle strook van de foto zichtbaar zijn.
        Row(modifier = Modifier.fillMaxSize()) {
            PhotoWithButtons(
                state = state,
                onBackClick = onBackClick,
                onFavoriteClick = onFavoriteClick,
                modifier = Modifier
                    .weight(LANDSCAPE_PHOTO_WEIGHT)
                    .fillMaxHeight()
            )
            Column(
                modifier = Modifier
                    .weight(LANDSCAPE_INFO_WEIGHT)
                    // De camera-uitsparing kan ook rechts zitten, afhankelijk van hoe je draait.
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))
                    // Hier en niet in de scrollende inhoud: zo schuift de tekst niet onder de statusbalk.
                    .statusBarsPadding()
            ) {
                FillingScrollColumn(modifier = Modifier.weight(1f)) {
                    BagInfo(state = state, bag = bag, modifier = Modifier.weight(1f))
                }
                reserveSection()
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            FillingScrollColumn(modifier = Modifier.weight(1f)) {
                PhotoWithButtons(
                    state = state,
                    onBackClick = onBackClick,
                    onFavoriteClick = onFavoriteClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(PHOTO_ASPECT_RATIO)
                )
                BagInfo(state = state, bag = bag, modifier = Modifier.weight(1f))
            }
            reserveSection()
        }
    }
}

// Scrollbare kolom die minstens zo hoog is als de zichtbare ruimte.
// - Past alles op het scherm, dan verdeelt weight(1f) de ruimte die over is (hier: naar de kaart).
// - Past het niet (bv. een lange beschrijving), dan is de kolom zo hoog als haar inhoud en scrollt ze.
// BoxWithConstraints geeft de zichtbare hoogte. IntrinsicSize.Min rekent vooraf uit hoe hoog de
// inhoud minstens is: zonder dat kent weight in een scrollende kolom geen minimum.
@Composable
private fun FillingScrollColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    BoxWithConstraints(modifier = modifier) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .height(IntrinsicSize.Min),
            content = content
        )
    }
}

// De foto met de terugknop en het hartje erover. De grootte komt van buiten (staand of liggend).
@Composable
private fun PhotoWithButtons(
    state: BagDetailUiState,
    onBackClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        BagDetailPhoto(photo = state.photo)
        RoundIconButton(
            icon = R.drawable.ic_back,
            contentDescription = R.string.action_back,
            onClick = onBackClick,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(16.dp)
        )
        // K12 (Mohamed): gevuld oranjerood hartje als de winkel een favoriet is, anders een leeg.
        RoundIconButton(
            icon = if (state.isFavorite) R.drawable.ic_favorite_filled else R.drawable.ic_tab_favorites,
            contentDescription = if (state.isFavorite) R.string.action_unfavorite else R.string.action_favorite,
            onClick = onFavoriteClick,
            tint = if (state.isFavorite) FavoriteHeart else LocalContentColor.current,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(16.dp)
        )
    }
}

// Onderaan: een lijn, de eventuele fout bij het reserveren en de balk met de knop.
@Composable
private fun ReserveSection(
    state: BagDetailUiState,
    bag: Bag,
    onDecreaseQuantity: () -> Unit,
    onIncreaseQuantity: () -> Unit,
    onReserveClick: () -> Unit
) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        // K8 (Mohamed): melding na een mislukte reservatie, net boven de balk.
        state.reserveError?.let { messageRes ->
            Text(
                text = stringResource(messageRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp)
            )
        }
        // Niet beschikbaar of al bezig: alles staat uit, de melding staat bovenaan de info.
        val enabled = state.unavailableReason == null && !state.isReserving
        ReserveBar(
            price = bag.price,
            // K8 (Mohamed): het gekozen aantal uit de ViewModel.
            quantity = state.quantity,
            enabled = enabled,
            // K8 (Mohamed): "–" uit bij 1, "+" uit bij het maximum.
            canDecrease = enabled && state.quantity > 1,
            canIncrease = enabled && state.quantity < bag.quantityLeft,
            isReserving = state.isReserving,
            onDecreaseQuantity = onDecreaseQuantity,
            onIncreaseQuantity = onIncreaseQuantity,
            onReserveClick = onReserveClick
        )
    }
}

// De foto bovenaan, of een lichtgroen vak met een icoon als er geen foto is.
// De foto is al gedecodeerd in de ViewModel, hier wordt ze enkel getoond.
@Composable
private fun BagDetailPhoto(photo: ImageBitmap?) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        if (photo != null) {
            Image(
                bitmap = photo,
                contentDescription = stringResource(R.string.content_description_bag_photo),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_gallery),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp)
            )
        }
    }
}

@Composable
private fun BagInfo(state: BagDetailUiState, bag: Bag, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (state.isOffline) {
            OfflineBanner(text = stringResource(R.string.bag_detail_offline))
        }
        state.unavailableReason?.let { reason ->
            UnavailableBanner(messageRes = reason.message)
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // "Bakkerij Het Korenaar · Bakker", of enkel de naam zolang de categorie niet gekend is.
            val categoryLabel = state.categoryLabel
            Text(
                text = if (categoryLabel != null) {
                    stringResource(R.string.bag_detail_store_category, bag.storeName, stringResource(categoryLabel))
                } else {
                    bag.storeName
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = bag.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            PriceRow(price = bag.price, originalValue = bag.originalValue)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PickupCard(bag = bag, modifier = Modifier.weight(1f))
            QuantityLeftCard(quantityLeft = bag.quantityLeft, modifier = Modifier.weight(1f))
        }

        Text(text = bag.description, style = MaterialTheme.typography.bodyLarge)

        AddressRow(state = state)

        // weight(1f): de kaart krijgt alle ruimte die over is.
        SmallStoreMap(
            store = MapPoint(bag.location.latitude, bag.location.longitude),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = SmallMapMinHeight)
        )
    }
}

@Composable
private fun PriceRow(price: Double, originalValue: Double) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            text = stringResource(R.string.bag_price, formatPrice(price)),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.bag_price, formatPrice(originalValue)),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textDecoration = TextDecoration.LineThrough,
            modifier = Modifier.padding(bottom = 2.dp)
        )
    }
}

// "Ophalen vandaag / 17:00 – 18:30", of "Ophalen op 07/12" als het niet vandaag is.
@Composable
private fun PickupCard(bag: Bag, modifier: Modifier = Modifier) {
    val start = bag.pickupStart.toDate()
    val end = bag.pickupEnd.toDate()
    InfoCard(
        label = if (isToday(start)) {
            stringResource(R.string.bag_detail_pickup_today)
        } else {
            stringResource(R.string.bag_detail_pickup_on, formatDate(start))
        },
        value = stringResource(R.string.bag_detail_pickup_time, formatTime(start), formatTime(end)),
        background = MaterialTheme.colorScheme.surfaceVariant,
        textColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
    )
}

// "Beschikbaar / Nog 3 over", of "Beschikbaarheid / Uitverkocht" bij 0. Werkt realtime bij via de ViewModel.
@Composable
private fun QuantityLeftCard(quantityLeft: Int, modifier: Modifier = Modifier) {
    val isSoldOut = quantityLeft < 1
    InfoCard(
        label = stringResource(if (isSoldOut) R.string.bag_detail_availability else R.string.bag_detail_available),
        value = if (isSoldOut) {
            stringResource(R.string.bag_detail_sold_out_short)
        } else {
            stringResource(R.string.bag_quantity_left, quantityLeft)
        },
        background = WarningBackground,
        textColor = WarningText,
        modifier = modifier
    )
}

@Composable
private fun InfoCard(
    label: String,
    value: String,
    background: Color,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(modifier = modifier, shape = CardShape, color = background) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, color = textColor)
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
        }
    }
}

// Pin-icoon met "Bruul 42, 2800 Mechelen · 0,4 km". Zonder locatie enkel het adres.
@Composable
private fun AddressRow(state: BagDetailUiState) {
    val address = state.address
    val distanceKm = state.distanceKm
    val addressText = when {
        address != null -> address
        state.addressFailed -> stringResource(R.string.bag_detail_address_unavailable)
        else -> stringResource(R.string.bag_detail_address_loading)
    }
    val text = if (distanceKm != null) {
        stringResource(R.string.bag_detail_address_distance, addressText, formatDistance(distanceKm))
    } else {
        addressText
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painter = painterResource(R.drawable.ic_location_pin),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// Kleine kaart met de winkel. Niet interactief: een laag erboven vangt de tikken op,
// zodat de kaart niet verschuift en vegen over de kaart gewoon het scherm scrollt.
@Composable
private fun SmallStoreMap(store: MapPoint, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.content_description_store_map)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(CardShape)
            .semantics { contentDescription = description }
    ) {
        OsmMap(
            latitude = store.latitude,
            longitude = store.longitude,
            zoom = SMALL_MAP_ZOOM,
            modifier = Modifier.fillMaxSize(),
            update = { mapView -> showStoreMarker(mapView, store) }
        )
        // Leest elke aanraking, maar verbruikt ze niet: de MapView krijgt ze niet,
        // de scroll van het scherm wel.
        Box(
            modifier = Modifier
                .matchParentSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent()
                        }
                    }
                }
        )
    }
}

@Composable
private fun UnavailableBanner(@StringRes messageRes: Int) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        color = MaterialTheme.colorScheme.errorContainer
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_error),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = stringResource(messageRes),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

// Balk onderaan: aantal kiezen en "Reserveer · € 3,99".
// K8 (Mohamed): gekoppeld aan de ViewModel. De knop toont de totaalprijs (prijs × aantal).
@Composable
private fun ReserveBar(
    price: Double,
    quantity: Int,
    enabled: Boolean,
    // K8 (Mohamed): apart voor "–" en "+", want die gaan ook uit bij 1 en bij het maximum.
    canDecrease: Boolean,
    canIncrease: Boolean,
    // K8 (Mohamed): true terwijl de transactie loopt: spinner in de knop.
    isReserving: Boolean,
    onDecreaseQuantity: () -> Unit,
    onIncreaseQuantity: () -> Unit,
    onReserveClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CardShape,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDecreaseQuantity, enabled = canDecrease) {
                    Icon(
                        painter = painterResource(R.drawable.ic_remove),
                        contentDescription = stringResource(R.string.action_decrease_quantity)
                    )
                }
                Text(text = quantity.toString(), style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = onIncreaseQuantity, enabled = canIncrease) {
                    Icon(
                        painter = painterResource(R.drawable.ic_add),
                        contentDescription = stringResource(R.string.action_increase_quantity),
                        // K8 (Mohamed): groen als hij werkt, grijs (zoals "–") als hij uit staat.
                        tint = if (canIncrease) MaterialTheme.colorScheme.primary else LocalContentColor.current
                    )
                }
            }
        }
        Button(
            onClick = onReserveClick,
            enabled = enabled,
            modifier = Modifier
                .weight(1f)
                .height(52.dp),
            shape = CardShape
        ) {
            if (isReserving) {
                // K8 (Mohamed): kleine witte spinner in plaats van de tekst (G3).
                val description = stringResource(R.string.content_description_reserving)
                CircularProgressIndicator(
                    modifier = Modifier
                        .size(20.dp)
                        .semantics { contentDescription = description },
                    color = Color.White,
                    strokeWidth = 2.dp
                )
            } else {
                Text(
                    // K8 (Mohamed): totaalprijs, bv. "Reserveer · € 7,98" bij 2 stuks.
                    text = stringResource(R.string.bag_detail_reserve, formatPrice(price * quantity)),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

// K8 (Mohamed): bevestiging na het reserveren. "Je hebt 2× Verrassingspakket brood gereserveerd bij
// Bakkerij Het Korenaar. Haal het op vandaag tussen 17:00 en 18:30."
// De gegevens komen uit de Reservation (een kopie van het moment van reserveren), niet uit het pakket.
// K9 (Mohamed): onder de zin staat nu de ophaalcode (PickupCodeBox uit ui/common) en een hint naar Bestellingen.
@Composable
private fun ReservationDialog(reservation: Reservation, onDismiss: () -> Unit) {
    val start = reservation.pickupStart.toDate()
    val end = reservation.pickupEnd.toDate()
    val text = if (isToday(start)) {
        stringResource(
            R.string.reserve_success_text_today,
            reservation.quantity,
            reservation.bagTitle,
            reservation.storeName,
            formatTime(start),
            formatTime(end)
        )
    } else {
        stringResource(
            R.string.reserve_success_text_date,
            reservation.quantity,
            reservation.bagTitle,
            reservation.storeName,
            formatDate(start),
            formatTime(start),
            formatTime(end)
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.reserve_success_title)) },
        text = {
            // K9 (Mohamed): zin + codevakje + hint. verticalScroll: op een liggend scherm past het niet altijd.
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(text = text)
                // K9 (Mohamed): een lege code zou niet mogen, maar oude testdata kan het hebben.
                // Dan geen leeg vakje en geen hint tonen.
                if (reservation.pickupCode.isNotBlank()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    PickupCodeBox(code = reservation.pickupCode)
                    Spacer(modifier = Modifier.height(8.dp))
                    // K9 (Mohamed): Bestellingen komt pas in K10, maar dan klopt deze tekst meteen.
                    Text(
                        text = stringResource(R.string.reserve_success_code_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.button_ok))
            }
        }
    )
}

// Ronde witte knop over de foto (terug en hartje).
@Composable
private fun RoundIconButton(
    @DrawableRes icon: Int,
    @StringRes contentDescription: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    // K12 (Mohamed): kleur van het icoon, voor het oranjerode hartje. Standaard zoals voordien.
    tint: Color = LocalContentColor.current
) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(48.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(icon),
                contentDescription = stringResource(contentDescription),
                tint = tint
            )
        }
    }
}

// Tijdens het laden: een spinner, en al een terugknop.
@Composable
private fun LoadingContent(onBackClick: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        BackButton(onBackClick = onBackClick)
    }
}

// Het pakket is verwijderd: duidelijke uitleg en een knop terug.
@Composable
private fun DeletedContent(onBackClick: () -> Unit) {
    MessageContent(
        icon = R.drawable.ic_bag,
        title = stringResource(R.string.bag_detail_deleted_title),
        text = stringResource(R.string.bag_detail_deleted_text),
        buttonText = stringResource(R.string.button_back_to_list),
        onButtonClick = onBackClick,
        onBackClick = onBackClick
    )
}

// Geen internet en het pakket zit niet in de cache: zelfde melding als in Ontdekken, met een terugknop.
@Composable
private fun NoInternetContent(onRetryClick: () -> Unit, onBackClick: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
        NoInternetState(
            title = stringResource(R.string.no_internet_title),
            text = stringResource(R.string.bag_detail_no_internet_text),
            retryText = stringResource(R.string.button_retry),
            onRetryClick = onRetryClick,
            modifier = Modifier.fillMaxSize()
        )
        BackButton(onBackClick = onBackClick)
    }
}

@Composable
private fun ErrorContent(@StringRes messageRes: Int, onRetryClick: () -> Unit, onBackClick: () -> Unit) {
    MessageContent(
        icon = R.drawable.ic_error,
        title = null,
        text = stringResource(messageRes),
        buttonText = stringResource(R.string.button_retry),
        onButtonClick = onRetryClick,
        onBackClick = onBackClick
    )
}

@Composable
private fun MessageContent(
    @DrawableRes icon: Int,
    title: String?,
    text: String,
    buttonText: String,
    onButtonClick: () -> Unit,
    onBackClick: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
        Column(
            // verticalScroll: op een liggend scherm past dit niet altijd.
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 72.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp)
                )
            }
            if (title != null) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(onClick = onButtonClick, modifier = Modifier.height(50.dp), shape = CardShape) {
                Text(text = buttonText, fontWeight = FontWeight.SemiBold)
            }
        }
        BackButton(onBackClick = onBackClick)
    }
}

@Composable
private fun BackButton(onBackClick: () -> Unit) {
    RoundIconButton(
        icon = R.drawable.ic_back,
        contentDescription = R.string.action_back,
        onClick = onBackClick,
        modifier = Modifier.padding(16.dp)
    )
}

@Preview(showBackground = true)
@Composable
private fun BagDetailContentPreview() {
    MobileDevelopmentProjectTheme {
        val bag = Bag(
            storeName = "Bakkerij Het Korenaar",
            title = "Verrassingspakket brood",
            description = "Brood, koffiekoeken en taart die vandaag niet verkocht zijn.",
            price = 3.99,
            originalValue = 12.0,
            quantityLeft = 3
        )
        BagDetailContent(
            // K8 (Mohamed): 2 gekozen, zo toont de preview de totaalprijs en beide knoppen aan.
            state = BagDetailUiState(
                isLoading = false,
                bag = bag,
                address = "Bruul 42, 2800 Mechelen",
                distanceKm = 0.4,
                quantity = 2
            ),
            bag = bag,
            onBackClick = {},
            onFavoriteClick = {},
            onDecreaseQuantity = {},
            onIncreaseQuantity = {},
            onReserveClick = {}
        )
    }
}
