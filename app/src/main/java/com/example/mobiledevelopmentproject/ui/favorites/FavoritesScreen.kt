package com.example.mobiledevelopmentproject.ui.favorites

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.data.local.FavoriteStore
import com.example.mobiledevelopmentproject.data.model.StoreCategory
import com.example.mobiledevelopmentproject.ui.theme.FavoriteHeart
import com.example.mobiledevelopmentproject.ui.theme.GreenLight
import com.example.mobiledevelopmentproject.ui.theme.MobileDevelopmentProjectTheme

private val CardShape = RoundedCornerShape(16.dp)
private val StoreIconShape = RoundedCornerShape(12.dp)

// Tab Favorieten (K12, ontwerp 07): de favoriete winkels uit Room, enkel op dit toestel.
// De ViewModel krijgt een standaardwaarde, zodat CustomerMainScreen gewoon FavoritesScreen() kan oproepen.
@Composable
fun FavoritesScreen(viewModel: FavoritesViewModel = viewModel(factory = FavoritesViewModel.Factory)) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Bewaart de scrollpositie, ook bij een rotatie.
    val listState = rememberLazyListState()

    Scaffold(
        // Grijze achtergrond, zodat de witte kaarten opvallen.
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        // De kop zelf blijft wit.
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                FavoritesTopBar()
            }
        }
    ) { innerPadding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)

        // Precies één van de drie: laden, leeg of de lijst.
        when {
            uiState.isLoading -> Box(modifier = contentModifier, contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            // Een lege lijst is geen fout: we tonen uitleg in plaats van niets (G1).
            uiState.favorites.isEmpty() -> EmptyFavoritesContent(modifier = contentModifier)
            else -> LazyColumn(
                modifier = contentModifier,
                state = listState,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // key: zo weet Compose welke kaart welke is als er een winkel verdwijnt.
                items(uiState.favorites, key = { it.storeId }) { favorite ->
                    FavoriteStoreCard(
                        favorite = favorite,
                        onRemoveClick = { viewModel.onRemoveFavorite(favorite.storeId) }
                    )
                }
                // Als laatste: de uitleg in het grijs.
                item {
                    Text(
                        text = stringResource(R.string.favorites_hint),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

// Kop "Favorieten" met een lijn eronder, zoals bij Mijn pakketten.
@Composable
private fun FavoritesTopBar() {
    Column(modifier = Modifier.statusBarsPadding()) {
        Text(
            text = stringResource(R.string.favorites_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp)
        )
        HorizontalDivider()
    }
}

// Eén favoriete winkel: icoon, naam, "Bakker · Bruul 42, Mechelen" en een gevuld hartje.
// Stateless: de kaart toont enkel wat ze krijgt en meldt een tik op het hartje.
@Composable
fun FavoriteStoreCard(favorite: FavoriteStore, onRemoveClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(StoreIconShape)
                    .background(GreenLight),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_store),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = favorite.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                val details = categoryAndAddress(favorite)
                if (details.isNotEmpty()) {
                    Text(
                        text = details,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onRemoveClick) {
                Icon(
                    painter = painterResource(R.drawable.ic_favorite_filled),
                    contentDescription = stringResource(R.string.action_unfavorite),
                    tint = FavoriteHeart
                )
            }
        }
    }
}

// "Bakker · Bruul 42, Mechelen". Ontbreekt één van de twee, dan enkel de andere.
@Composable
private fun categoryAndAddress(favorite: FavoriteStore): String {
    val categoryRes = StoreCategory.fromValue(favorite.category)?.label
    val category = if (categoryRes != null) stringResource(categoryRes) else ""
    val address = favorite.address
    return when {
        category.isNotEmpty() && address.isNotEmpty() ->
            stringResource(R.string.bag_detail_store_category, category, address)
        category.isNotEmpty() -> category
        else -> address
    }
}

// Nog geen favorieten: een hartje in een lichtgroene cirkel en uitleg.
@Composable
private fun EmptyFavoritesContent(modifier: Modifier = Modifier) {
    Column(
        // verticalScroll: op een liggend scherm past dit niet altijd.
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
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
                painter = painterResource(R.drawable.ic_tab_favorites),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp)
            )
        }
        Text(
            text = stringResource(R.string.favorites_empty_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Text(
            text = stringResource(R.string.favorites_hint),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun FavoriteStoreCardPreview() {
    MobileDevelopmentProjectTheme {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FavoriteStoreCard(
                favorite = FavoriteStore(
                    storeId = "1",
                    userId = "preview",
                    name = "Bakkerij Het Korenaar",
                    category = "bakery",
                    address = "Bruul 42, 2800 Mechelen",
                    addedAt = 0L
                ),
                onRemoveClick = {}
            )
            FavoriteStoreCard(
                favorite = FavoriteStore(
                    storeId = "2",
                    userId = "preview",
                    name = "Pizzeria Da Luca",
                    category = "restaurant",
                    address = "",
                    addedAt = 0L
                ),
                onRemoveClick = {}
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun EmptyFavoritesPreview() {
    MobileDevelopmentProjectTheme {
        EmptyFavoritesContent(modifier = Modifier.fillMaxSize())
    }
}
