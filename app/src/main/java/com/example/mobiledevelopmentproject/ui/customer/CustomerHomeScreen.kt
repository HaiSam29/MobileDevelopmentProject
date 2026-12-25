package com.example.mobiledevelopmentproject.ui.customer

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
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

// De hoogte van een melding (leeg, geen internet, fout), als deel van het zichtbare scherm:
// onder de kop en de slider staat ze dan ongeveer in het midden.
private const val MESSAGE_HEIGHT = 0.6f

// Dezelfde ruimte rond elke kaart, elke skeleton-kaart en de regel met het aantal.
// Per item en niet voor de hele lijst: de kop van Ontdekken neemt de volle breedte in.
private val CardPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 12.dp)

// De lijst met pakketten in de buurt (K3), onder de kop van Ontdekken. Ze werkt realtime bij (K5).
// Alles is een item van één LazyColumn: de kop, de meldingen, de slider en de pakketten scrollen samen.
// Zo blijft de lijst bereikbaar op een liggend scherm, waar kop en slider samen al bijna alles vullen.
// Uitloggen gebeurt via het icoon in die kop (DiscoverHeader).
@Composable
fun CustomerHomeScreen(
    // Voorlopig niet gebruikt: de begroeting staat niet in het ontwerp. DiscoverScreen geeft hem wel mee.
    @Suppress("UNUSED_PARAMETER") name: String,
    // "Andere locatie kiezen" bij een lege lijst: opent de pin-kaart van Ontdekken.
    onChooseOtherLocation: () -> Unit,
    // De kop en de meldingen van Ontdekken, als eerste items van de lijst.
    topItems: LazyListScope.() -> Unit,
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

        // key bij elk item: verschijnt er een melding, dan blijft de scrollpositie juist.
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            state = listState
        ) {
            topItems()

            // K6 (Mohamed): de slider enkel als er iets te filteren valt: niet tijdens het laden,
            // niet zonder internet en niet bij een fout.
            if (!uiState.isLoading && !uiState.showNoInternet && error == null) {
                item(key = "distance_filter") {
                    DistanceFilter(
                        step = uiState.distanceStep,
                        onStepChange = viewModel::onDistanceStepChange
                    )
                }
                // K6 categorie (Mohamed): de chips onder de slider, met dezelfde voorwaarde.
                item(key = "category_filter") {
                    CategoryFilter(
                        selected = uiState.selectedCategory,
                        onSelect = viewModel::onCategoryChange
                    )
                }
            }

            // G1: geen internet, maar wel pakketten uit de cache: een melding onder de filters.
            if (uiState.showOfflineBanner) {
                item(key = "offline") {
                    OfflineBanner(
                        text = stringResource(R.string.bags_offline),
                        modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp)
                    )
                }
            }

            // Precies één van de zeven: laden, geen internet, fout, leeg, leeg door de categorie,
            // leeg binnen de grens of de lijst.
            when {
                // Tijdens het laden: grijze kaarten op de plaats van de pakketten (scherm 17).
                uiState.isLoading -> {
                    item(key = "loading_space") { Spacer(modifier = Modifier.height(16.dp)) }
                    items(SKELETON_COUNT) {
                        Box(modifier = Modifier.padding(CardPadding)) { BagCardSkeleton() }
                    }
                }
                uiState.showNoInternet -> messageItem { modifier ->
                    NoInternetState(
                        title = stringResource(R.string.no_internet_title),
                        text = stringResource(R.string.bags_no_internet_text),
                        retryText = stringResource(R.string.button_retry),
                        onRetryClick = viewModel::onRetry,
                        modifier = modifier,
                        secondaryButtonText = stringResource(R.string.button_to_orders),
                        onSecondaryButtonClick = onOrdersClick
                    )
                }
                error != null -> messageItem { modifier ->
                    ErrorContent(
                        messageRes = error,
                        onRetryClick = viewModel::onRetry,
                        modifier = modifier
                    )
                }
                // Nergens pakketten (scherm 15).
                uiState.totalAvailable == 0 -> messageItem { modifier ->
                    EmptyState(
                        icon = R.drawable.ic_bag,
                        title = stringResource(R.string.bags_empty_title),
                        text = stringResource(R.string.bags_empty_text),
                        modifier = modifier,
                        buttonText = stringResource(R.string.button_other_location),
                        onButtonClick = onChooseOtherLocation
                    )
                }
                // K6 categorie (Mohamed): er zijn wel pakketten, maar geen van deze categorie binnen de
                // afstand. Dit staat vóór het geval hieronder, want dat gaat enkel over de afstand.
                uiState.bags.isEmpty() && uiState.selectedCategory != null -> messageItem { modifier ->
                    EmptyState(
                        icon = R.drawable.ic_bag,
                        title = stringResource(R.string.bags_empty_filtered_title),
                        text = stringResource(R.string.bags_empty_filtered_text),
                        modifier = modifier,
                        buttonText = stringResource(R.string.button_clear_filters),
                        onButtonClick = viewModel::onClearFilters
                    )
                }
                // K6 (Mohamed): er zijn wel pakketten, maar allemaal buiten de grens.
                // Hier is maxDistanceKm nooit null: bij "Alles" (en categorie "Alle") is bags even groot
                // als totalAvailable.
                uiState.bags.isEmpty() -> messageItem { modifier ->
                    EmptyState(
                        icon = R.drawable.ic_bag,
                        title = stringResource(R.string.bags_empty_in_range_title, uiState.maxDistanceKm ?: 0),
                        text = stringResource(R.string.bags_empty_in_range_text),
                        modifier = modifier,
                        buttonText = stringResource(R.string.button_show_all_bags),
                        onButtonClick = { viewModel.onDistanceStepChange(DISTANCE_STEPS_KM.lastIndex) }
                    )
                }
                else -> bagItems(
                    bags = uiState.bags,
                    maxDistanceKm = uiState.maxDistanceKm,
                    onBagClick = onBagClick
                )
            }
        }
    }
}

// Een melding als item. Ze scrolt zelf als ze niet past (zie MessageLayout), en dat kan in een
// LazyColumn enkel met een vaste hoogte: een item mag anders oneindig hoog worden.
private fun LazyListScope.messageItem(content: @Composable (modifier: Modifier) -> Unit) {
    item(key = "message") {
        content(
            Modifier
                .fillParentMaxHeight(MESSAGE_HEIGHT)
                .fillMaxWidth()
        )
    }
}

// De regel met het aantal en de pakketten zelf.
private fun LazyListScope.bagItems(
    bags: List<NearbyBag>,
    // K6 (Mohamed): de grens van de slider, null = "Alles".
    maxDistanceKm: Int?,
    onBagClick: (bagId: String) -> Unit
) {
    item(key = "count") {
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
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(top = 16.dp)
                .padding(CardPadding)
        )
    }
    // key: zo weet Compose welk pakket welk is als de lijst realtime verandert,
    // en blijft de scrollpositie juist.
    items(bags, key = { it.bag.id }) { item ->
        Box(modifier = Modifier.padding(CardPadding)) {
            BagCard(item = item, onClick = { onBagClick(item.bag.id) })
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