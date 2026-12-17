package com.example.mobiledevelopmentproject.ui.map

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val LandscapeButtonsWidth = 280.dp

// De gedeelde opmaak van de uitleg over de locatie (scherm 11) en "Locatie staat uit" (scherm 13).
// - Staand: de uitleg bovenaan, de knoppen onderaan, zoals in de ontwerpen.
// - Liggend: de uitleg links en de knoppen rechts. Onder elkaar namen de knoppen bijna de hele
//   hoogte in en bleef er amper plaats voor de uitleg.
// In beide standen scrolt enkel de uitleg, de knoppen zijn altijd zichtbaar.
@Composable
fun LocationMessageLayout(
    buttons: @Composable ColumnScope.() -> Unit,
    modifier: Modifier = Modifier,
    explanation: @Composable ColumnScope.() -> Unit
) {
    if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
        Row(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(32.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
                content = explanation
            )
            Column(
                modifier = Modifier.width(LandscapeButtonsWidth),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = buttons
            )
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
                content = explanation
            )
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = buttons
            )
        }
    }
}

// De cirkel met het icoon: liggend kleiner, zodat er meer plaats is voor de tekst.
@Composable
fun locationIconSize(): Dp =
    if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) 64.dp else 112.dp

// De ruimte onder het icoon, om dezelfde reden liggend kleiner.
@Composable
fun locationIconSpacing(): Dp =
    if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) 12.dp else 32.dp
