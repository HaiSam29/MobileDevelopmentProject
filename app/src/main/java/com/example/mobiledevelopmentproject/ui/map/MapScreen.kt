package com.example.mobiledevelopmentproject.ui.map

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.data.model.MapPoint
import com.example.mobiledevelopmentproject.ui.discover.DiscoverViewModel
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsDisplay
import org.osmdroid.views.MapView

// Afstanden op de Kaart-tab, zoals in ontwerp 04.
// internal: de pin-kaart (PickLocationContent) gebruikt ze ook, zo zien beide kaarten er hetzelfde uit.
// Marge rond de kaart zelf, zodat ze niet de hele ruimte inneemt.
internal val MAP_MARGIN = 16.dp
// Liggend is het scherm laag: boven en onder een kleinere marge, dan blijft er meer kaart over.
internal val MAP_MARGIN_LANDSCAPE_VERTICAL = 8.dp
// Afgeronde hoeken zoals de kaartjes en knoppen in de huisstijl.
internal val MapShape = RoundedCornerShape(16.dp)
// Marge tussen de kaartjes/knoppen en de rand van de kaart.
internal val MAP_EDGE = 12.dp
// Ruimte tussen de kaartjes onder elkaar, en tussen de twee knoppen onderaan.
internal val MAP_SPACING = 12.dp
// Onderaan meer ruimte: daar staat de verplichte bronvermelding van OpenStreetMap.
private val MAP_BOTTOM = 40.dp
// Liggend: de breedte van de kolom links met de kaartjes. De kaart krijgt de rest.
internal val MAP_LANDSCAPE_PANEL_WIDTH = 336.dp
// Ruimte rond de kaartjes in die kolom, voor hun schaduw.
internal val MAP_SHADOW_SPACE = 6.dp
// Zo ver blijft de plek van de gekozen winkel onder de kaartjes: de halve marker (20 dp), tot 25 dp als hij
// uit elkaar gezet is (zie spreadStores).
private val SELECTED_MARKER_SPACE = 48.dp
// Staand onderaan: de knoppen (56 dp) en de ruimte eronder. Daar tonen we bij het openen geen winkels.
private val MAP_BUTTONS_HEIGHT = MAP_BOTTOM + 56.dp

// De Kaart-tab: de locatie-flow (MapViewModel) en daarop de winkels met pakketten (StoreMapViewModel).
// discoverViewModel is dezelfde als die van Ontdekken (gemaakt in CustomerMainScreen):
// zo tonen we dezelfde gemeente zonder een extra aanvraag naar Nominatim.
@Composable
fun MapScreen(
    viewModel: MapViewModel,
    discoverViewModel: DiscoverViewModel,
    // "Bekijk" of een pakket in de bottom sheet: naar het detailscherm.
    onBagClick: (bagId: String) -> Unit,
    storeViewModel: StoreMapViewModel = viewModel(factory = StoreMapViewModel.Factory)
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Liggend is de kaart laag: dan staan de kaartjes links en de knoppen rechts,
    // anders overlappen ze. Staand alles onder elkaar zoals in ontwerp 04.
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val discoverState by discoverViewModel.uiState.collectAsStateWithLifecycle()
    val storeState by storeViewModel.uiState.collectAsStateWithLifecycle()

    // Toestemming vragen, de instellingen openen en ON_RESUME: zie LocationPermissionHandler.
    // Enkel na een tik van de gebruiker, nooit bij het openen van het scherm.
    val permission = rememberLocationPermissionActions(viewModel)

    val snackbarHostState = remember { SnackbarHostState() }
    val pinSavedMessage = stringResource(R.string.location_pin_saved)

    // Na "Gebruik deze locatie" één keer een melding tonen.
    // onPinSavedMessageShown pas daarna, anders stopt de LaunchedEffect de melding meteen.
    LaunchedEffect(uiState.isPinSaved) {
        if (uiState.isPinSaved) {
            snackbarHostState.showSnackbar(pinSavedMessage)
            viewModel.onPinSavedMessageShown()
        }
    }

    // De terugknop van het toestel annuleert de pin-kaart, net als de pijl terug.
    BackHandler(enabled = uiState.mode == LocationMode.PICK_PIN) {
        viewModel.onPickPinBack()
    }
    // "Locatie staat uit" geopend via Mijn locatie terwijl er al een locatie is: terug naar die locatie.
    BackHandler(enabled = uiState.mode == LocationMode.DENIED_FOREVER && discoverState.hasLocation) {
        viewModel.onDeniedForeverBack()
    }
    // Staat het kaartje van een winkel open, dan sluit de terugknop eerst dat kaartje.
    BackHandler(enabled = uiState.mode != LocationMode.PICK_PIN && storeState.selectedStoreId != null) {
        storeViewModel.onMapTap()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        // Wit zoals de navigatiebalk: de marge rond de kaart en de statusbalk vormen zo één vlak.
        containerColor = MaterialTheme.colorScheme.surface
    ) { innerPadding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)

        if (uiState.mode == LocationMode.ASK) {
            LocationRationale(
                onAllowClick = permission.onAllowLocation,
                onChooseOnMapClick = viewModel::onChooseOnMap,
                modifier = contentModifier
            )
        } else if (uiState.mode == LocationMode.DENIED_FOREVER) {
            LocationDeniedContent(
                onOpenSettingsClick = permission.onOpenSettings,
                onChooseOnMapClick = viewModel::onChooseOnMap,
                modifier = contentModifier
            )
        } else if (uiState.mode == LocationMode.PICK_PIN) {
            PickLocationContent(
                pin = uiState.pin,
                center = uiState.mapCenter,
                zoom = uiState.mapZoom,
                permissionDenied = uiState.permissionDenied,
                isOffline = uiState.isOffline,
                onPinPlaced = viewModel::onPinPlaced,
                onPositionChange = viewModel::onMapPositionChange,
                onBackClick = viewModel::onPickPinBack,
                onUsePinClick = viewModel::onUsePin,
                modifier = contentModifier
            )
        } else {
            // Eigen val, want uiState is een gedelegeerde property ("by") en kan niet smart-cast worden.
            val locationError = uiState.locationError
            val selectedStore = storeState.selectedStore
            val storeError = storeState.error

            // De hoogte van de kaartjes die staand over de kaart liggen, in pixels. Liggend blijft dit 0.
            var cardsHeight by remember { mutableIntStateOf(0) }
            val markerSpace = with(LocalDensity.current) { SELECTED_MARKER_SPACE.roundToPx() }
            // Een pin steekt hoger boven zijn punt uit dan een ronde marker.
            val extraPinSpace = with(LocalDensity.current) { (PIN_SPACE_TOP - SELECTED_MARKER_SPACE).roundToPx() }
            val buttonsHeight = with(LocalDensity.current) { MAP_BUTTONS_HEIGHT.roundToPx() }
            val visibility = remember { ChangeTracker() }
            val userMoves = remember { UserMoveDetector(onUserMove = storeViewModel::onMapMovedByUser) }

            // Eén keer per nieuwe kaart, dus ook na een rotatie: opnieuw passend zoomen.
            LaunchedEffect(Unit) {
                storeViewModel.onMapCreated()
            }

            // Alle kaartjes onder elkaar: kop, meldingen en het kaartje van de gekozen winkel.
            // Eén keer beschreven, want staand liggen ze óp de kaart en liggend ernaast.
            val cards = @Composable {
                if (discoverState.hasLocation) {
                    MapHeaderCard(
                        state = discoverState,
                        storeCount = storeState.knownStoreCount,
                        showCityError = !storeState.isOffline,
                        onRetryCityClick = discoverViewModel::onRetryCity
                    )
                }

                if (uiState.mode == LocationMode.LOADING) {
                    LoadingLocationCard()
                } else if (uiState.mode == LocationMode.UNAVAILABLE && locationError != null) {
                    LocationUnavailableCard(
                        messageRes = locationError,
                        onRetryClick = viewModel::onRetryLocation,
                        onChooseOnMapClick = viewModel::onChooseOnMap
                    )
                }

                // Zonder winkels uit de cache komt hieronder al een melding met "Opnieuw proberen".
                val showNoInternet = storeState.showNoInternet && discoverState.hasLocation
                if (storeState.isOffline && !showNoInternet) {
                    MapMessageCard(text = stringResource(R.string.map_offline), isError = true)
                }

                if (discoverState.hasLocation) {
                    when {
                        showNoInternet -> MapMessageCard(
                            text = stringResource(R.string.map_no_internet),
                            isError = true,
                            actionText = stringResource(R.string.button_retry),
                            onActionClick = storeViewModel::onRetry
                        )
                        storeError != null -> MapMessageCard(
                            text = stringResource(storeError),
                            isError = true,
                            actionText = stringResource(R.string.button_retry),
                            onActionClick = storeViewModel::onRetry
                        )
                        storeState.isLoading -> MapMessageCard(
                            text = stringResource(R.string.map_stores_loading),
                            showSpinner = true
                        )
                        storeState.stores.isEmpty() -> MapMessageCard(
                            text = stringResource(R.string.map_no_stores)
                        )
                    }
                }

                if (selectedStore != null) {
                    SelectedStoreCard(
                        store = selectedStore,
                        onViewClick = {
                            // Eén pakket: meteen naar het detail. Meer: eerst de lijst in de sheet.
                            val onlyBag = selectedStore.bags.singleOrNull()
                            if (onlyBag != null) {
                                onBagClick(onlyBag.bagId)
                            } else {
                                storeViewModel.onShowBags()
                            }
                        }
                    )
                }
            }

            // Zelf een plek kiezen, ook met toestemming. Opent de pin-kaart. Staat staand op de kaart, liggend ernaast.
            // Niet bij UNAVAILABLE: daar staat dezelfde knop al in het kaartje.
            val chooseOnMapButton = @Composable {
                if (uiState.mode != LocationMode.UNAVAILABLE) {
                    ExtendedFloatingActionButton(onClick = viewModel::onChooseOnMap) {
                        Text(text = stringResource(R.string.button_choose_on_map), fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Eén OsmMap voor laden, gekozen locatie en geen locatie: zo blijft het dezelfde
            // MapView als de mode wisselt, en springt de kaart niet terug naar het startpunt.
            // Rond de kaart blijft een marge vrij.
            Row(
                modifier = contentModifier.padding(
                    horizontal = MAP_MARGIN,
                    vertical = if (isLandscape) MAP_MARGIN_LANDSCAPE_VERTICAL else MAP_MARGIN
                ),
                horizontalArrangement = Arrangement.spacedBy(MAP_MARGIN)
            ) {
                // Liggend: de kaartjes en de knop naast de kaart, zodat ze geen marker kunnen bedekken.
                if (isLandscape) {
                    Column(
                        modifier = Modifier
                            .width(MAP_LANDSCAPE_PANEL_WIDTH)
                            .verticalScroll(rememberScrollState())
                            // Anders snijdt verticalScroll de schaduw van de kaartjes af.
                            .padding(MAP_SHADOW_SPACE),
                        verticalArrangement = Arrangement.spacedBy(MAP_SPACING),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        cards()
                        chooseOnMapButton()
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(MapShape)
                ) {
                    OsmMap(
                        latitude = uiState.mapCenter.latitude,
                        longitude = uiState.mapCenter.longitude,
                        zoom = uiState.mapZoom,
                        modifier = Modifier.fillMaxSize(),
                        onPositionChange = viewModel::onMapPositionChange,
                        update = { mapView ->
                            // De zoomknoppen van osmdroid rechts: onderaan in het midden vielen ze achter
                            // de knop "Zelf kiezen op de kaart". Liggend bovenaan, want de knoppen staan
                            // dan rechtsonder.
                            mapView.zoomController.display.setPositions(
                                false,
                                CustomZoomButtonsDisplay.HorizontalPosition.RIGHT,
                                if (isLandscape) {
                                    CustomZoomButtonsDisplay.VerticalPosition.TOP
                                } else {
                                    CustomZoomButtonsDisplay.VerticalPosition.CENTER
                                }
                            )
                            // Hooguit één van beide is niet null: de eigen locatie of de gekozen pin.
                            showMyLocation(mapView, uiState.myLocation)
                            showChosenPin(mapView, uiState.chosenPin)
                            // Winkels: enkel de markers veranderen, de MapView blijft dezelfde.
                            addMapTapListener(mapView, storeViewModel::onMapTap)
                            userMoves.attachTo(mapView)
                            showStoreMarkers(
                                mapView = mapView,
                                stores = storeState.stores,
                                selectedStoreId = storeState.selectedStoreId,
                                onStoreClick = storeViewModel::onStoreClick
                            )
                            uiState.centerOn?.let { point ->
                                userMoves.onAppMove()
                                centerMap(mapView, point, uiState.mapZoom)
                                viewModel.onCentered()
                            }
                            // Na centerOn, want dit bepaalt de uiteindelijke positie: de eerste keer (en na een
                            // nieuwe pin of een rotatie) de locatie met de dichtste winkels samen in beeld.
                            storeState.showPoints?.let { points ->
                                // post: pas na de layout, dan kennen we de juiste hoogte van de kaartjes.
                                mapView.post {
                                    userMoves.onAppMove()
                                    showAllPoints(
                                        mapView = mapView,
                                        points = points,
                                        top = cardsHeight + if (uiState.chosenPin != null) extraPinSpace else 0,
                                        bottom = if (isLandscape) 0 else buttonsHeight,
                                        margin = markerSpace,
                                        // Niet uiState.mapZoom: dat is na een rotatie de vorige, uitgezoomde stand.
                                        maxZoom = MY_LOCATION_ZOOM
                                    )
                                }
                                storeViewModel.onPointsShown()
                            }
                            // Staat de gekozen marker achter de kaartjes, dan schuift de kaart op.
                            // Enkel bij een nieuwe keuze of andere kaartjes: zelf verschuiven blijft mogelijk.
                            if (visibility.isNew(storeState.selectedStoreId to cardsHeight) && selectedStore != null) {
                                // post: na een rotatie pas na showAllPoints hierboven.
                                mapView.post {
                                    userMoves.onAppMove()
                                    keepPointVisible(mapView, selectedStore.point, top = cardsHeight + markerSpace, margin = markerSpace)
                                }
                            }
                        }
                    )

                    // Staand: de kaartjes over de bovenkant van de kaart, zoals in ontwerp 04.
                    if (!isLandscape) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .onSizeChanged { cardsHeight = it.height }
                                .padding(MAP_EDGE),
                            verticalArrangement = Arrangement.spacedBy(MAP_SPACING),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            cards()
                        }
                    }

                    // De knoppen onderaan in één rij. Staand links "Zelf kiezen op de kaart" en rechts
                    // "Mijn locatie". Liggend staat hier enkel "Mijn locatie".
                    // Extra ruimte onderaan (MAP_BOTTOM): de bronvermelding van OpenStreetMap staat
                    // rechtsonder en moet zichtbaar blijven.
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .then(if (isLandscape) Modifier else Modifier.fillMaxWidth())
                            .padding(start = MAP_EDGE, end = MAP_EDGE, bottom = MAP_BOTTOM),
                        horizontalArrangement = Arrangement.spacedBy(MAP_SPACING),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!isLandscape) {
                            chooseOnMapButton()
                            Spacer(modifier = Modifier.weight(1f))
                        }
                        MyLocationButton(
                            isLoading = uiState.mode == LocationMode.LOADING,
                            onClick = {
                                // De klant wil zijn eigen locatie zien: die stand blijft na een rotatie.
                                storeViewModel.onMapMovedByUser()
                                permission.onAllowLocation()
                            }
                        )
                    }
                }
            }
        }
    }

    // De pakketten van de gekozen winkel, als die er meer dan één heeft.
    // Open of dicht staat in de ViewModel, dus de sheet overleeft een rotatie.
    val sheetStore = storeState.selectedStore
    if (storeState.isSheetOpen && sheetStore != null && uiState.mode != LocationMode.PICK_PIN) {
        StoreBagsSheet(
            store = sheetStore,
            onDismiss = storeViewModel::onSheetClosed,
            onBagClick = { bagId ->
                storeViewModel.onSheetClosed()
                onBagClick(bagId)
            }
        )
    }
}

// Knop "Mijn locatie": terug naar de eigen locatie (ook na een gekozen pin) en de kaart erop centreren.
// Tijdens het zoeken een spinner in de knop. Een FloatingActionButton heeft geen enabled,
// daarom negeert de MapViewModel een tweede tik.
@Composable
private fun MyLocationButton(isLoading: Boolean, onClick: () -> Unit) {
    FloatingActionButton(onClick = onClick) {
        if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_location_pin),
                contentDescription = stringResource(R.string.action_my_location)
            )
        }
    }
}

// Verplaatst de kaart naar point. Vóór de eerste layout kent de MapView zijn grootte nog niet,
// dan zetten we het midden meteen in plaats van te animeren.
private fun centerMap(mapView: MapView, point: MapPoint, zoom: Double) {
    val geoPoint = GeoPoint(point.latitude, point.longitude)
    if (mapView.isLaidOut) {
        mapView.controller.animateTo(geoPoint, zoom, null)
    } else {
        mapView.controller.setZoom(zoom)
        mapView.controller.setCenter(geoPoint)
    }
}

// Kaartje bovenaan zolang de locatie opgehaald wordt. Ook gebruikt in Ontdekken.
@Composable
fun LoadingLocationCard(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            Text(text = stringResource(R.string.location_loading), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

// Kaartje bovenaan als er geen locatie is (locatie staat uit, of nog niet gevonden). Ook gebruikt in Ontdekken.
// De klant kan opnieuw proberen of zelf een plek kiezen: hij zit nooit vast.
@Composable
fun LocationUnavailableCard(
    @StringRes messageRes: Int,
    onRetryClick: () -> Unit,
    onChooseOnMapClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .widthIn(max = 480.dp)
            .fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 4.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_error),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
                Text(text = stringResource(messageRes), style = MaterialTheme.typography.bodyMedium)
            }
            Button(
                onClick = onRetryClick,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(text = stringResource(R.string.button_retry), fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = onChooseOnMapClick,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(
                    text = stringResource(R.string.button_choose_on_map),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
