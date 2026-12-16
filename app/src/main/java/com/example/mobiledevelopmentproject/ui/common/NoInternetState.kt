package com.example.mobiledevelopmentproject.ui.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.ui.theme.MobileDevelopmentProjectTheme
import com.example.mobiledevelopmentproject.ui.theme.OfflineCircle

// Geen internet en niets om te tonen (G1, ontwerp 16): wifi-icoon, uitleg en "Opnieuw proberen".
// Stateless, net als EmptyState. De tweede knop is optioneel: enkel de klant heeft
// "Naar mijn bestellingen", want die werken ook offline.
@Composable
fun NoInternetState(
    title: String,
    text: String,
    retryText: String,
    onRetryClick: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryButtonText: String? = null,
    onSecondaryButtonClick: () -> Unit = {}
) {
    MessageLayout(
        icon = R.drawable.ic_wifi_off,
        iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        circleColor = OfflineCircle,
        title = title,
        text = text,
        buttonText = retryText,
        onButtonClick = onRetryClick,
        modifier = modifier,
        secondaryButtonText = secondaryButtonText,
        onSecondaryButtonClick = onSecondaryButtonClick
    )
}

@Preview(showBackground = true)
@Composable
private fun NoInternetStatePreview() {
    MobileDevelopmentProjectTheme {
        NoInternetState(
            title = stringResource(R.string.no_internet_title),
            text = stringResource(R.string.bags_no_internet_text),
            retryText = stringResource(R.string.button_retry),
            onRetryClick = {},
            secondaryButtonText = stringResource(R.string.button_to_orders)
        )
    }
}
