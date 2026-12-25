package com.example.mobiledevelopmentproject.ui.merchant

import androidx.annotation.StringRes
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.data.model.OrderStatus
import com.example.mobiledevelopmentproject.ui.common.EmptyState
import com.example.mobiledevelopmentproject.ui.common.NoInternetState
import com.example.mobiledevelopmentproject.ui.common.OfflineBanner

// "Mijn pakketten" (H5): de eigen pakketten van de handelaar met hun reservaties, realtime.
// De signatuur en de kop met de knop zijn dezelfde als in de placeholder,
// dus in MerchantMainScreen hoeft niets te veranderen.
@Composable
fun MyBagsScreen(
    onCreateBagClick: () -> Unit,
    viewModel: MyBagsViewModel = viewModel(factory = MyBagsViewModel.Factory)
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Bewaart de scrollpositie, ook bij een rotatie.
    val listState = rememberLazyListState()
    // H6 (Mohamed): de staat van de dialoog en de eenmalige melding voor de Snackbar.
    val checkState by viewModel.checkCodeState.collectAsStateWithLifecycle()
    val collectedMessage by viewModel.collectedMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    // H6 (Mohamed): na "Markeer als opgehaald" een Snackbar "Opgehaald: Sarah P. · 1×".
    // showSnackbar wacht tot de Snackbar weg is; daarna zetten we de melding terug op null,
    // zodat ze niet nog eens komt. (Eerst null zetten zou de LaunchedEffect herstarten en de Snackbar stoppen.)
    LaunchedEffect(collectedMessage) {
        val message = collectedMessage ?: return@LaunchedEffect
        val name = message.name.ifBlank { context.getString(R.string.my_bag_customer_unknown) }
        snackbarHostState.showSnackbar(
            context.getString(R.string.check_code_collected_snackbar, name, message.quantity)
        )
        viewModel.onCollectedMessageShown()
    }

    // H6 (Mohamed): de dialoog staat open zolang isOpen true is in de ViewModel, ook na een rotatie (G2).
    if (checkState.isOpen) {
        CheckCodeDialog(
            state = checkState,
            onCodeChange = viewModel::onCodeChange,
            onCheckClick = viewModel::onCheckClick,
            onMarkCollectedClick = viewModel::onMarkCollectedClick,
            onDismiss = viewModel::onCheckCodeDismiss
        )
    }

    Scaffold(
        // Grijze achtergrond, zodat de witte kaarten opvallen (ontwerp 09).
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        // De kop zelf blijft wit: Surface geeft hem de kleur van de kaarten.
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                MyBagsTopBar(onCreateBagClick = onCreateBagClick)
            }
        },
        // H6 (Mohamed): plaats voor de Snackbar onderaan.
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
        val error = uiState.error

        // Precies één van de vijf: laden, geen internet, fout, leeg of de lijst.
        when {
            uiState.isLoading -> Box(modifier = contentModifier, contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            uiState.showNoInternet -> NoInternetState(
                title = stringResource(R.string.no_internet_title),
                text = stringResource(R.string.my_bags_no_internet_text),
                retryText = stringResource(R.string.button_retry),
                onRetryClick = viewModel::onRetry,
                modifier = contentModifier
            )
            error != null -> ErrorContent(
                messageRes = error,
                onRetryClick = viewModel::onRetry,
                modifier = contentModifier
            )
            uiState.bags.isEmpty() -> EmptyState(
                icon = R.drawable.ic_bag,
                title = stringResource(R.string.my_bags_empty_title),
                text = stringResource(R.string.my_bags_empty_text),
                modifier = contentModifier,
                buttonText = stringResource(R.string.button_new_bag),
                onButtonClick = onCreateBagClick
            )
            else -> Column(modifier = contentModifier) {
                if (uiState.showOfflineBanner) {
                    OfflineBanner(
                        text = stringResource(R.string.bags_offline),
                        modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp)
                    )
                }
                // H6 (Mohamed): startpunt van "Ophaalcode controleren". Enkel als er iets op te halen
                // valt: minstens één reservatie die nog "gereserveerd" is.
                val hasReserved = uiState.bags.any { item ->
                    item.reservations.any { OrderStatus.fromValue(it.status) == OrderStatus.RESERVED }
                }
                if (hasReserved) {
                    OutlinedButton(
                        onClick = viewModel::onCheckCodeClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, top = 16.dp, end = 16.dp)
                    ) {
                        // contentDescription null: de tekst ernaast zegt al wat de knop doet.
                        Icon(
                            painter = painterResource(R.drawable.ic_check),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = stringResource(R.string.check_code_button))
                    }
                }
                LazyColumn(
                    modifier = Modifier.weight(1f),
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
