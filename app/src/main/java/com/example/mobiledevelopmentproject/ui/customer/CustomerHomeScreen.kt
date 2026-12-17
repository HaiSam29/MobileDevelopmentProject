package com.example.mobiledevelopmentproject.ui.customer

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.ui.theme.MobileDevelopmentProjectTheme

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
    viewModel: CustomerHomeViewModel = viewModel()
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
            // K6 (Mohamed): de slider enkel als er iets te filteren valt: niet tijdens het laden
            // en niet bij een fout. Hij staat buiten de lijst, dus hij scrolt niet mee.
            if (!uiState.isLoading && error == null) {
                DistanceFilter(
                    step = uiState.distanceStep,
                    onStepChange = viewModel::onDistanceStepChange
                )
            }

            // K6 (Mohamed): weight(1f) = de rest van de hoogte, onder de slider.
            val contentModifier = Modifier
                .weight(1f)
                .fillMaxWidth()

            // Precies één van de vijf: laden, fout, leeg, leeg binnen de grens of de lijst.
            when {
                uiState.isLoading -> LoadingBagsContent(modifier = contentModifier)
                error != null -> ErrorContent(
                    messageRes = error,
                    onRetryClick = viewModel::onRetry,
                    modifier = contentModifier
                )
                // Nergens pakketten (scherm 15).
                uiState.totalAvailable == 0 -> EmptyBagsContent(
                    onChooseOtherLocation = onChooseOtherLocation,
                    modifier = contentModifier
                )
                // K6 (Mohamed): er zijn wel pakketten, maar allemaal buiten de grens.
                uiState.bags.isEmpty() -> EmptyInRangeContent(
                    // Hier is maxDistanceKm nooit null: bij "Alles" is bags even groot als totalAvailable.
                    maxDistanceKm = uiState.maxDistanceKm ?: 0,
                    onShowAllClick = {
                        viewModel.onDistanceStepChange(DISTANCE_STEPS_KM.lastIndex)
                    },
                    modifier = contentModifier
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

// Geen pakketten (scherm 15): uitleg en een knop om een andere locatie te kiezen.
@Composable
private fun EmptyBagsContent(onChooseOtherLocation: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        // verticalScroll: op een liggend scherm past dit niet altijd.
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        EmptyIcon()
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.bags_empty_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.bags_empty_text),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onChooseOtherLocation,
            modifier = Modifier.height(50.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text(text = stringResource(R.string.button_other_location), fontWeight = FontWeight.SemiBold)
        }
    }
}

// K6 (Mohamed): wel pakketten, maar niet binnen de gekozen afstand. Zelfde stijl als EmptyBagsContent.
@Composable
private fun EmptyInRangeContent(
    maxDistanceKm: Int,
    onShowAllClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        // verticalScroll: op een liggend scherm past dit niet altijd.
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        EmptyIcon()
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.bags_empty_in_range_title, maxDistanceKm),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.bags_empty_in_range_text),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onShowAllClick,
            modifier = Modifier.height(50.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text(text = stringResource(R.string.button_show_all_bags), fontWeight = FontWeight.SemiBold)
        }
    }
}

// K6 (Mohamed): het tasje in een groene cirkel, gedeeld door de twee lege toestanden.
// Zo staat dezelfde code er niet twee keer, en zien beide schermen er gegarandeerd hetzelfde uit.
@Composable
private fun EmptyIcon() {
    Box(
        modifier = Modifier
            .size(96.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_bag),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(40.dp)
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun EmptyBagsContentPreview() {
    MobileDevelopmentProjectTheme {
        EmptyBagsContent(onChooseOtherLocation = {})
    }
}

// K6 (Mohamed): voorbeeld met een grens van 5 km.
@Preview(showBackground = true)
@Composable
private fun EmptyInRangeContentPreview() {
    MobileDevelopmentProjectTheme {
        EmptyInRangeContent(maxDistanceKm = 5, onShowAllClick = {})
    }
}
