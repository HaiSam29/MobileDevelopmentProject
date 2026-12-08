package com.example.mobiledevelopmentproject.ui.merchant

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.ui.theme.GreenLight

// "Mijn pakketten" (H5): de eigen pakketten van de handelaar met hun reservaties, realtime.
// De signatuur en de kop met de knop zijn dezelfde als in de placeholder,
// dus in MerchantMainScreen hoeft niets te veranderen.
@Composable
fun MyBagsScreen(
    onCreateBagClick: () -> Unit,
    viewModel: MyBagsViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Bewaart de scrollpositie, ook bij een rotatie.
    val listState = rememberLazyListState()

    Scaffold(
        // Grijze achtergrond, zodat de witte kaarten opvallen (ontwerp 09).
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        // De kop zelf blijft wit: Surface geeft hem de kleur van de kaarten.
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                MyBagsTopBar(onCreateBagClick = onCreateBagClick)
            }
        }
    ) { innerPadding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
        val error = uiState.error

        // Precies één van de vier: laden, fout, leeg of de lijst.
        when {
            uiState.isLoading -> Box(modifier = contentModifier, contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            error != null -> ErrorContent(
                messageRes = error,
                onRetryClick = viewModel::onRetry,
                modifier = contentModifier
            )
            uiState.bags.isEmpty() -> EmptyMyBagsContent(
                onCreateBagClick = onCreateBagClick,
                modifier = contentModifier
            )
            else -> LazyColumn(
                modifier = contentModifier,
                state = listState,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // key: zo weet Compose welk pakket welk is als de lijst realtime verandert,
                // en blijft de scrollpositie juist.
                items(uiState.bags, key = { it.bag.id }) { item ->
                    MyBagCard(item = item)
                }
            }
        }
    }
}

// Foutmelding met de knop "Opnieuw proberen".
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

// Nog geen pakketten: tas-icoon in een lichtgroene cirkel, uitleg en de knop "Nieuw pakket".
@Composable
private fun EmptyMyBagsContent(onCreateBagClick: () -> Unit, modifier: Modifier = Modifier) {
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
                .background(GreenLight),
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
            text = stringResource(R.string.my_bags_empty_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.my_bags_empty_text),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onCreateBagClick,
            modifier = Modifier.height(50.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text(text = stringResource(R.string.button_new_bag), fontWeight = FontWeight.SemiBold)
        }
    }
}

// Titel links, knop "+ Nieuw pakket" rechts, met een lijn eronder zoals in ontwerp 09.
@Composable
private fun MyBagsTopBar(onCreateBagClick: () -> Unit) {
    Column(modifier = Modifier.statusBarsPadding()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.my_bags_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Button(onClick = onCreateBagClick) {
                // contentDescription null: de tekst ernaast zegt al wat de knop doet.
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(R.string.button_new_bag))
            }
        }
        HorizontalDivider()
    }
}
