package com.example.mobiledevelopmentproject.ui.map

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.ui.theme.MobileDevelopmentProjectTheme
import com.example.mobiledevelopmentproject.ui.theme.WarningBackground
import com.example.mobiledevelopmentproject.ui.theme.WarningText

// Locatie definitief geweigerd (scherm 13 in SCHERMEN.md): Android toont het venster niet meer.
// De klant kan het enkel nog in de app-instellingen aanzetten, of zelf een plek kiezen.
// Zelfde opbouw als LocationRationale, via LocationMessageLayout.
@Composable
fun LocationDeniedContent(
    onOpenSettingsClick: () -> Unit,
    onChooseOnMapClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    LocationMessageLayout(
        modifier = modifier,
        buttons = {
            Button(
                onClick = onOpenSettingsClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_settings),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(R.string.button_open_settings), fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = onChooseOnMapClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(
                    text = stringResource(R.string.button_choose_on_map),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    ) {
        if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            LandscapeExplanation()
        } else {
            PortraitExplanation()
        }
    }
}

// Staand: alles onder elkaar, zoals in ontwerp 13.
@Composable
private fun PortraitExplanation() {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        LocationOffIcon(size = 112.dp, iconSize = 40.dp)
        Spacer(modifier = Modifier.height(32.dp))
        Text(
            text = stringResource(R.string.location_denied_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.location_denied_text),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        HowToCard(padding = 16.dp)
    }
}

// Liggend is er weinig hoogte: het icoon staat klein naast de titel en de tekst is kleiner.
// Zo past ook "Zo zet je het aan" op het scherm zonder te scrollen.
@Composable
private fun LandscapeExplanation() {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LocationOffIcon(size = 40.dp, iconSize = 20.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.location_denied_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.location_denied_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(12.dp))
        HowToCard(padding = 12.dp)
    }
}

// Pin met een streep erdoor in een lichtoranje cirkel (zelfde kleuren als de melding bij benadering).
@Composable
private fun LocationOffIcon(size: Dp, iconSize: Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(WarningBackground),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_location_off),
            contentDescription = null,
            tint = WarningText,
            modifier = Modifier.size(iconSize)
        )
    }
}

// Grijs kader met de weg naar de juiste instelling.
@Composable
private fun HowToCard(padding: Dp) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(modifier = Modifier.padding(padding)) {
            Text(
                text = stringResource(R.string.location_denied_how_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.location_denied_how_steps),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun LocationDeniedContentPreview() {
    MobileDevelopmentProjectTheme {
        LocationDeniedContent(onOpenSettingsClick = {}, onChooseOnMapClick = {})
    }
}
