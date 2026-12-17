package com.example.mobiledevelopmentproject.ui.customer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.ui.theme.MobileDevelopmentProjectTheme
import kotlin.math.roundToInt

// K6 (Mohamed): de slider "Maximale afstand" boven de lijst op Ontdekken.
// step is een index in DISTANCE_STEPS_KM (0 = 1 km ... laatste = "Alles").
// OptIn: de Slider met een eigen thumb (de bol) is nog "experimenteel" in Material 3.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DistanceFilter(step: Int, onStepChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    // K6 (Mohamed): "10 km" of "Alles". Dezelfde tekst voor de rij en voor TalkBack.
    val valueText = distanceStepText(step)

    // 16.dp opzij, net als de lijst eronder.
    Column(modifier = modifier.padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.distance_filter_label),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            // De slider werkt met Float, onze stap is een Int.
            value = step.toFloat(),
            onValueChange = { onStepChange(it.roundToInt()) },
            valueRange = 0f..DISTANCE_STEPS_KM.lastIndex.toFloat(),
            // steps = het aantal punten TUSSEN begin en einde. 5 stappen: begin en einde
            // tellen niet mee, dus 5 - 2 = 3 tussenpunten (5, 10 en 20 km).
            steps = DISTANCE_STEPS_KM.size - 2,
            // Zonder dit leest TalkBack "75 procent" voor in plaats van "10 km".
            modifier = Modifier.semantics { stateDescription = valueText },
            // K6 (Mohamed): een ronde bol als handvat, in plaats van het standaard streepje.
            thumb = { SliderThumbCircle() },
            // K6 (Mohamed): een dunnere balk zonder opening rond het handvat. Standaard laat
            // Material 3 een gat naast het streepje; bij een bol lijkt die dan los te staan.
            track = { sliderState ->
                SliderDefaults.Track(
                    sliderState = sliderState,
                    modifier = Modifier.height(6.dp),
                    thumbTrackGapSize = 0.dp,
                    // Geen extra stip op het einde: de stappen tonen al waar de balk stopt.
                    drawStopIndicator = null
                )
            }
        )
    }
}

// K6 (Mohamed): het handvat van de slider: een bol in de themakleur.
@Composable
private fun SliderThumbCircle() {
    Box(
        modifier = Modifier
            .size(20.dp)
            .background(MaterialTheme.colorScheme.primary, CircleShape)
    )
}

// K6 (Mohamed): de tekst bij een stap: "10 km", of "Alles" als er geen grens is.
@Composable
private fun distanceStepText(step: Int): String {
    val km = DISTANCE_STEPS_KM[step]
    return if (km == null) {
        stringResource(R.string.distance_filter_all)
    } else {
        stringResource(R.string.distance_filter_value_km, km)
    }
}

// K6 (Mohamed): stap 2 = 10 km.
@Preview(showBackground = true)
@Composable
private fun DistanceFilterPreview() {
    MobileDevelopmentProjectTheme {
        DistanceFilter(step = 2, onStepChange = {})
    }
}
