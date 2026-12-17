package com.example.mobiledevelopmentproject.ui.customer

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.ui.common.EmptyState
import com.example.mobiledevelopmentproject.ui.common.NoInternetState
import com.example.mobiledevelopmentproject.ui.common.OfflineBanner

private const val SKELETON_COUNT = 4

// Dezelfde ruimte voor de lijst en de skeleton-kaarten.
private val ListPadding = PaddingValues(16.dp)
private val CardSpacing = Arrangement.spacedBy(12.dp)

// De lijst met pakketten in de buurt (K3), onder de kop van Ontdekken. Ze werkt realtime bij (K5).
// Uitloggen gebeurt via het icoon in die kop (DiscoverHeader).
@Composable
fun CustomerHomeScreen(
    // Voorlopig niet gebruikt: de begroeting staat niet in het ontwerp. DiscoverScreen geeft hem wel mee.
    @Suppress("UNUSED_PARAMETER") name: String,
    // "Andere locatie kiezen" bij een lege lijst: opent de pin-kaart van Ontdekken.
    onChooseOtherLocation: () -> Unit,
    // Tik op een pakket: later naar het detailscherm (K7, mijn teamgenoot koppelt dit).
    onBagClick: (bagId: String) -> Unit = {},
    // "Naar mijn bestellingen" bij geen internet: opent de tab Bestellingen.
    onOrdersClick: () -> Unit = {},
    viewModel: CustomerHomeViewModel = viewModel(factory = CustomerHomeViewModel.Factory)
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Bewaart de scrollpositie, ook bij een rotatie.
    val listState = rememberLazyListState()

    Scaffold(containerColor = MaterialTheme.colorScheme.surfaceVariant) { innerPadding ->
        val error = uiState.error

        // K6 (Mohamed): een Column, met bovenaan de slider en daaronder de rest.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // K6 (Mohamed): de slider enkel als er iets te filteren valt: niet tijdens het laden,
            // niet zonder internet en niet bij een fout. Hij staat buiten de lijst, dus hij scrolt niet mee.
            if (!uiState.isLoading && !uiState.showNoInternet && error == null) {
                DistanceFilter(
                    step = uiState.distanceStep,
                    onStepChange = viewModel::onDistanceStepChange
                )
            }

            // G1: geen internet, maar wel pakketten uit de cache: een melding onder de slider.
            if (uiState.showOfflineBanner) {
                OfflineBanner(
                    text = stringResource(R.string.bags_offline),
                    modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp)
                )
            }

            // K6 (Mohamed): weight(1f) = de rest van de hoogte, onder de slider.
            val contentModifier = Modifier
                .weight(1f)
                .fillMaxWidth()

            // Precies één van de zes: laden, geen internet, fout, leeg, leeg binnen de grens of de lijst.
            when {
                uiState.isLoading -> LoadingBagsContent(modifier = contentModifier)
                uiState.showNoInternet -> NoInternetState(
                    title = stringResource(R.string.no_internet_title),
                    text = stringResource(R.string.bags_no_internet_text),
                    retryText = stringResource(R.string.button_retry),
                    onRetryClick = viewModel::onRetry,
                    modifier = contentModifier,
                    secondaryButtonText = stringResource(R.string.button_to_orders),
                    onSecondaryButtonClick = onOrdersClick
                )
                error != null -> ErrorContent(
                    messageRes = error,
                    onRetryClick = viewModel::onRetry,
                    modifier = contentModifier
                )
                // Nergens pakketten (scherm 15).
                uiState.totalAvailable == 0 -> EmptyState(
                    icon = R.drawable.ic_bag,
                    title = stringResource(R.string.bags_empty_title),
                    text = stringResource(R.string.bags_empty_text),
                    modifier = contentModifier,
                    buttonText = stringResource(R.string.button_other_location),
                    onButtonClick = onChooseOtherLocation
                )
                // K6 (Mohamed): er zijn wel pakketten, maar allemaal buiten de grens.
                // Hier is maxDistanceKm nooit null: bij "Alles" is bags even groot als totalAvailable.
                uiState.bags.isEmpty() -> EmptyState(
                    icon = R.drawable.ic_bag,
                    title = stringResource(R.string.bags_empty_in_range_title, uiState.maxDistanceKm ?: 0),
                    text = stringResource(R.string.bags_empty_in_range_text),
                    modifier = contentModifier,
                    buttonText = stringResource(R.string.button_show_all_bags),
                    onButtonClick = { viewModel.onDistanceStepChange(DISTANCE_STEPS_KM.lastIndex) }
                )
                else -> BagList(
                    bags = uiState.bags,
                    maxDistanceKm = uiState.maxDistanceKm,
                    listState = listState,
                    onBagClick = onBagClick,
                    modifier = contentModifier
                )
            }
        }
    }
}

@Composable
private fun BagList(
    bags: List<NearbyBag>,
    // K6 (Mohamed): de grens van de slider, null = "Alles".
    maxDistanceKm: Int?,
    listState: LazyListState,
    onBagClick: (bagId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    // LazyColumn maakt enkel de kaarten die op het scherm passen.
    LazyColumn(
        modifier = modifier,
        state = listState,
        contentPadding = ListPadding,
        verticalArrangement = CardSpacing
    ) {
        item {
            // Eerste bags.size kiest enkelvoud of meervoud, de tweede vult het getal in.
            // K6 (Mohamed): met een grens staat die er ook in: "3 pakketten binnen 10 km · ...".
            val countText = if (maxDistanceKm == null) {
                pluralStringResource(R.plurals.bags_count_sorted, bags.size, bags.size)
            } else {
                pluralStringResource(R.plurals.bags_count_within, bags.size, bags.size, maxDistanceKm)
            }
            Text(
                text = countText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        // key: zo weet Compose welk pakket welk is als de lijst realtime verandert,
        // en blijft de scrollpositie juist.
        items(bags, key = { it.bag.id }) { item ->
            BagCard(item = item, onClick = { onBagClick(item.bag.id) })
        }
    }
}

// Tijdens het laden: grijze kaarten op de plaats van de pakketten (scherm 17).
@Composable
private fun LoadingBagsContent(modifier: Modifier = Modifier) {
    LazyColumn(
        modifier = modifier,
        contentPadding = ListPadding,
        verticalArrangement = CardSpacing,
        // Er valt nog niets te scrollen.
        userScrollEnabled = false
    ) {
        items(SKELETON_COUNT) {
            BagCardSkeleton()
        }
    }
}

@Composable
private fun ErrorContent(
    @StringRes messageRes: Int,
    onRetryClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(messageRes),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center
        )
        Button(onClick = onRetryClick, shape = RoundedCornerShape(16.dp)) {
            Text(text = stringResource(R.string.button_retry), fontWeight = FontWeight.SemiBold)
        }
    }
}