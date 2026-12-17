package com.example.mobiledevelopmentproject.ui.store

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.data.model.StoreCategory
import com.example.mobiledevelopmentproject.ui.auth.ErrorMessage
import com.example.mobiledevelopmentproject.ui.auth.LabeledTextField
import com.example.mobiledevelopmentproject.ui.auth.LoadingButton
import com.example.mobiledevelopmentproject.ui.auth.neutralFocus
import com.example.mobiledevelopmentproject.ui.auth.scrollToError
import com.example.mobiledevelopmentproject.ui.common.NoInternetState
import com.example.mobiledevelopmentproject.ui.discover.LogoutIconButton
import com.example.mobiledevelopmentproject.ui.map.PinMap

private val MAP_HEIGHT = 220.dp

// De marge links en rechts, voor de titel én het formulier. union neemt de grootste van de twee:
// onze 24 dp of de camera-uitsparing van een liggend toestel. Opgeteld begon het formulier te ver
// naar rechts, en niet op dezelfde lijn als de titel.
@Composable
private fun Modifier.storeHorizontalPadding(end: Dp = 24.dp): Modifier = windowInsetsPadding(
    WindowInsets.safeDrawing
        .only(WindowInsetsSides.Horizontal)
        .union(WindowInsets(left = 24.dp, right = end))
)

// Koppelt de ViewModel aan het scherm.
@Composable
fun MyStoreScreen(
    onLogoutClick: () -> Unit,
    viewModel: MyStoreViewModel = viewModel(factory = MyStoreViewModel.Factory)
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val savedMessage = stringResource(R.string.store_saved)

    // Na een geslaagde opslag één keer een melding tonen.
    // onSavedMessageShown pas daarna, anders stopt de LaunchedEffect de melding meteen.
    LaunchedEffect(uiState.isSaved) {
        if (uiState.isSaved) {
            snackbarHostState.showSnackbar(savedMessage)
            viewModel.onSavedMessageShown()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = { MyStoreTopBar(logoutEnabled = !uiState.isSaving, onLogoutClick = onLogoutClick) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        // Enkel boven en onder: links en rechts regelt storeHorizontalPadding.
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets.only(WindowInsetsSides.Vertical)
    ) { innerPadding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .consumeWindowInsets(innerPadding)
        // Eigen val, want uiState is een gedelegeerde property ("by") en kan niet smart-cast worden.
        val loadError = uiState.loadError

        when {
            uiState.isLoadingStore -> LoadingContent(contentModifier)
            uiState.showNoInternet -> NoInternetState(
                title = stringResource(R.string.no_internet_title),
                text = stringResource(R.string.my_store_no_internet_text),
                retryText = stringResource(R.string.button_retry),
                onRetryClick = viewModel::loadStore,
                modifier = contentModifier
            )
            loadError != null -> LoadErrorContent(
                messageRes = loadError,
                onRetryClick = viewModel::loadStore,
                modifier = contentModifier
            )
            else -> MyStoreForm(
                uiState = uiState,
                viewModel = viewModel,
                modifier = contentModifier
            )
        }
    }
}

// Titel links, uitlogicoon rechts, zoals in ontwerp 08.
@Composable
private fun MyStoreTopBar(logoutEnabled: Boolean, onLogoutClick: () -> Unit) {
    Column(modifier = Modifier.statusBarsPadding()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .storeHorizontalPadding(end = 12.dp)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.my_store_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            // Hetzelfde icoon als bij de klant in Ontdekken.
            LogoutIconButton(onClick = onLogoutClick, enabled = logoutEnabled)
        }
        HorizontalDivider()
    }
}

@Composable
private fun LoadingContent(modifier: Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
private fun LoadErrorContent(@StringRes messageRes: Int, onRetryClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ErrorMessage(messageRes = messageRes)
        Button(onClick = onRetryClick) {
            Text(text = stringResource(R.string.button_retry))
        }
    }
}

@Composable
private fun MyStoreForm(
    uiState: MyStoreUiState,
    viewModel: MyStoreViewModel,
    modifier: Modifier
) {
    // Sluit het toetsenbord na Klaar of een knop, zie neutralFocus.
    val formFocus = remember { FocusRequester() }

    // Scrolt naar dit veld als het de eerste fout heeft, zoals bij Inloggen en Registreren.
    @Composable
    fun scrollToField(field: MyStoreField, @StringRes errorRes: Int?): Modifier = scrollToError(
        errorRes = errorRes.takeIf { uiState.firstErrorField == field },
        request = uiState.scrollToErrorRequest
    )

    Column(
        modifier = modifier
            .imePadding()
            .neutralFocus(formFocus)
            .verticalScroll(rememberScrollState())
            .storeHorizontalPadding()
            .padding(vertical = 16.dp)
    ) {
        LabeledTextField(
            label = stringResource(R.string.label_store_name),
            value = uiState.name,
            onValueChange = viewModel::onNameChange,
            placeholder = stringResource(R.string.hint_store_name),
            modifier = scrollToField(MyStoreField.NAME, uiState.nameError),
            errorRes = uiState.nameError,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Done
            )
        )
        Spacer(modifier = Modifier.height(16.dp))

        CategoryDropdown(
            selected = uiState.category,
            onSelect = viewModel::onCategoryChange,
            errorRes = uiState.categoryError,
            modifier = scrollToField(MyStoreField.CATEGORY, uiState.categoryError)
        )
        Spacer(modifier = Modifier.height(16.dp))

        FieldLabel(text = stringResource(R.string.label_location))
        Spacer(modifier = Modifier.height(8.dp))
        LocationMap(uiState = uiState, viewModel = viewModel)
        if (uiState.locationError != null) {
            Spacer(modifier = Modifier.height(6.dp))
            ErrorMessage(
                messageRes = uiState.locationError,
                modifier = scrollToField(MyStoreField.LOCATION, uiState.locationError)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        AddressStatus(uiState = uiState)
        Spacer(modifier = Modifier.height(16.dp))

        LabeledTextField(
            label = stringResource(R.string.label_street),
            value = uiState.street,
            onValueChange = viewModel::onStreetChange,
            placeholder = stringResource(R.string.hint_street),
            modifier = scrollToField(MyStoreField.STREET, uiState.streetError),
            errorRes = uiState.streetError,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Next
            )
        )
        Spacer(modifier = Modifier.height(16.dp))

        // Postcode en gemeente naast elkaar, zoals in het ontwerp.
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(modifier = Modifier.weight(1f)) {
                LabeledTextField(
                    label = stringResource(R.string.label_postcode),
                    value = uiState.postcode,
                    onValueChange = viewModel::onPostcodeChange,
                    placeholder = stringResource(R.string.hint_postcode),
                    modifier = scrollToField(MyStoreField.POSTCODE, uiState.postcodeError),
                    errorRes = uiState.postcodeError,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next
                    )
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                LabeledTextField(
                    label = stringResource(R.string.label_city),
                    value = uiState.city,
                    onValueChange = viewModel::onCityChange,
                    placeholder = stringResource(R.string.hint_city),
                    modifier = scrollToField(MyStoreField.CITY, uiState.cityError),
                    errorRes = uiState.cityError,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Done
                    ),
                    // Klaar in het laatste adresveld doet hetzelfde als de knop "Toon op kaart".
                    keyboardActions = KeyboardActions(
                        onDone = {
                            formFocus.requestFocus()
                            viewModel.onShowOnMapClick()
                        }
                    )
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        ShowOnMapButton(
            enabled = uiState.canSearchAddress,
            isLoading = uiState.isSearchingAddress,
            onClick = {
                formFocus.requestFocus()
                viewModel.onShowOnMapClick()
            }
        )
        AddressSearchStatus(uiState = uiState)
        Spacer(modifier = Modifier.height(24.dp))

        if (uiState.saveError != null) {
            ErrorMessage(
                messageRes = uiState.saveError,
                modifier = scrollToError(uiState.saveError, uiState.scrollToErrorRequest)
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        // Ook tijdens het opzoeken van het adres of de pin bezig: dan wacht de ViewModel met opslaan.
        LoadingButton(
            text = stringResource(R.string.button_save),
            isLoading = uiState.isSaving || uiState.isLookingUpAddress || uiState.isSearchingAddress,
            onClick = {
                formFocus.requestFocus()
                viewModel.save()
            }
        )
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryDropdown(
    selected: StoreCategory?,
    onSelect: (StoreCategory) -> Unit,
    @StringRes errorRes: Int?,
    modifier: Modifier = Modifier
) {
    // Of de lijst open staat is enkel iets van het scherm, daarom niet in de ViewModel.
    // rememberSaveable houdt het bij over een rotatie.
    var expanded by rememberSaveable { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        FieldLabel(text = stringResource(R.string.label_category))
        Spacer(modifier = Modifier.height(8.dp))
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it }
        ) {
            OutlinedTextField(
                value = selected?.let { stringResource(it.label) }.orEmpty(),
                onValueChange = {},
                readOnly = true,
                placeholder = { Text(text = stringResource(R.string.hint_category)) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                isError = errorRes != null,
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth()
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                StoreCategory.entries.forEach { category ->
                    DropdownMenuItem(
                        text = { Text(text = stringResource(category.label)) },
                        onClick = {
                            onSelect(category)
                            expanded = false
                        }
                    )
                }
            }
        }
        if (errorRes != null) {
            Spacer(modifier = Modifier.height(6.dp))
            ErrorMessage(messageRes = errorRes)
        }
    }
}

// De kaart met de pin en onderaan een korte uitleg.
@Composable
private fun LocationMap(uiState: MyStoreUiState, viewModel: MyStoreViewModel) {
    val shape = RoundedCornerShape(16.dp)
    val borderColor = if (uiState.locationError != null) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.outline
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(MAP_HEIGHT)
            .clip(shape)
            .border(width = 1.dp, color = borderColor, shape = shape)
    ) {
        PinMap(
            pin = uiState.pin,
            center = uiState.mapCenter,
            zoom = uiState.mapZoom,
            onPinPlaced = viewModel::onPinPlaced,
            onPositionChange = viewModel::onMapPositionChange,
            recenterRequest = uiState.recenterRequest,
            enabled = !uiState.isSaving,
            modifier = Modifier.fillMaxSize()
        )
        Text(
            text = stringResource(R.string.map_pin_hint),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

// Onder de kaart: bezig met opzoeken, een fout, of "adres automatisch ingevuld".
@Composable
private fun AddressStatus(uiState: MyStoreUiState) {
    when {
        uiState.isLookingUpAddress -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.address_looking_up),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        uiState.addressLookupError != null -> ErrorMessage(messageRes = uiState.addressLookupError)
        uiState.addressAutoFilled -> Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.address_auto_filled),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

// Zoekt het getypte adres op en zet de pin daar. Tijdens het zoeken een spinner in de knop.
// Uitgeschakeld zolang straat, postcode of gemeente leeg is.
@Composable
private fun ShowOnMapButton(enabled: Boolean, isLoading: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = stringResource(R.string.address_searching))
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_location_pin),
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = stringResource(R.string.button_show_on_map), fontWeight = FontWeight.SemiBold)
        }
    }
}

// Onder de knop "Toon op kaart": een fout, of de bevestiging dat de pin verplaatst is.
@Composable
private fun AddressSearchStatus(uiState: MyStoreUiState) {
    when {
        uiState.addressSearchError != null -> {
            Spacer(modifier = Modifier.height(8.dp))
            ErrorMessage(messageRes = uiState.addressSearchError)
        }
        uiState.pinFromAddress -> {
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.address_pin_placed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
