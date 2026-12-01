package com.example.mobiledevelopmentproject.ui.customer

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
        val error = uiState.error

        // Precies één van de vier: laden, fout, leeg of de lijst.
        when {
            uiState.isLoading -> LoadingBagsContent(modifier = contentModifier)
            error != null -> ErrorContent(
                messageRes = error,
                onRetryClick = viewModel::onRetry,
                modifier = contentModifier
            )
            uiState.bags.isEmpty() -> EmptyBagsContent(
                onChooseOtherLocation = onChooseOtherLocation,
                modifier = contentModifier
            )
            else -> BagList(
                bags = uiState.bags,
                listState = listState,
                onBagClick = onBagClick,
                modifier = contentModifier
            )
        }
    }
}

@Composable
private fun BagList(
    bags: List<NearbyBag>,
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
            Text(
                // Eerste bags.size kiest enkelvoud of meervoud, de tweede vult het getal in.
                text = pluralStringResource(R.plurals.bags_count_sorted, bags.size, bags.size),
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

@Preview(showBackground = true)
@Composable
private fun EmptyBagsContentPreview() {
    MobileDevelopmentProjectTheme {
        EmptyBagsContent(onChooseOtherLocation = {})
    }
}
