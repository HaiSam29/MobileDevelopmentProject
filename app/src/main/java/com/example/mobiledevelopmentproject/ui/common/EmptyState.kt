package com.example.mobiledevelopmentproject.ui.common

import android.content.res.Configuration
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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

// Lege lijst (G1, ontwerp 15): icoon in een lichtgroene cirkel, titel, uitleg en eventueel een knop.
// Stateless: de teksten komen binnen als parameters, een tik op de knop wordt gemeld.
// Zonder buttonText is er geen knop (bv. bij Favorieten).
@Composable
fun EmptyState(
    @DrawableRes icon: Int,
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    buttonText: String? = null,
    onButtonClick: () -> Unit = {}
) {
    MessageLayout(
        icon = icon,
        iconColor = MaterialTheme.colorScheme.primary,
        circleColor = MaterialTheme.colorScheme.primaryContainer,
        title = title,
        text = text,
        buttonText = buttonText,
        onButtonClick = onButtonClick,
        modifier = modifier
    )
}

// De gedeelde opmaak van EmptyState en NoInternetState: enkel de kleuren en de knoppen verschillen.
// internal: schermen gebruiken EmptyState of NoInternetState, niet deze functie.
@Composable
internal fun MessageLayout(
    @DrawableRes icon: Int,
    iconColor: Color,
    circleColor: Color,
    title: String,
    text: String,
    buttonText: String?,
    onButtonClick: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryButtonText: String? = null,
    onSecondaryButtonClick: () -> Unit = {}
) {
    if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
        // Liggend: icoon, tekst en knoppen naast elkaar. Onder elkaar vielen de knoppen onder de rand.
        Row(
            modifier = modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MessageIcon(icon = icon, iconColor = iconColor, circleColor = circleColor, size = 72.dp)
            Column(
                // fill = false: een korte tekst neemt niet meer breedte dan nodig.
                modifier = Modifier
                    .weight(1f, fill = false)
                    .widthIn(max = 360.dp)
            ) {
                MessageText(title = title, text = text, textAlign = TextAlign.Start)
            }
            if (buttonText != null || secondaryButtonText != null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    MessageButtons(buttonText, onButtonClick, secondaryButtonText, onSecondaryButtonClick)
                }
            }
        }
    } else {
        Column(
            // verticalScroll: op een klein scherm of met een groot lettertype past dit niet altijd.
            modifier = modifier
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            MessageIcon(icon = icon, iconColor = iconColor, circleColor = circleColor, size = 96.dp)
            Spacer(modifier = Modifier.height(20.dp))
            MessageText(title = title, text = text, textAlign = TextAlign.Center)
            if (buttonText != null) {
                Spacer(modifier = Modifier.height(24.dp))
            }
            MessageButtons(buttonText, onButtonClick, secondaryButtonText, onSecondaryButtonClick)
        }
    }
}

@Composable
private fun MessageIcon(@DrawableRes icon: Int, iconColor: Color, circleColor: Color, size: Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(circleColor),
        contentAlignment = Alignment.Center
    ) {
        // contentDescription null: de titel zegt al wat er aan de hand is.
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(40.dp)
        )
    }
}

@Composable
private fun MessageText(title: String, text: String, textAlign: TextAlign) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        textAlign = textAlign
    )
    Spacer(modifier = Modifier.height(12.dp))
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = textAlign
    )
}

// De knoppen onder elkaar. Zonder tekst is er geen knop.
@Composable
private fun MessageButtons(
    buttonText: String?,
    onButtonClick: () -> Unit,
    secondaryButtonText: String?,
    onSecondaryButtonClick: () -> Unit
) {
    if (buttonText != null) {
        Button(
            onClick = onButtonClick,
            modifier = Modifier.height(50.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text(text = buttonText, fontWeight = FontWeight.SemiBold)
        }
    }
    if (secondaryButtonText != null) {
        Spacer(modifier = Modifier.height(8.dp))
        TextButton(onClick = onSecondaryButtonClick) {
            Text(text = secondaryButtonText, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun EmptyStatePreview() {
    MobileDevelopmentProjectTheme {
        EmptyState(
            icon = R.drawable.ic_bag,
            title = stringResource(R.string.bags_empty_title),
            text = stringResource(R.string.bags_empty_text),
            buttonText = stringResource(R.string.button_other_location)
        )
    }
}
