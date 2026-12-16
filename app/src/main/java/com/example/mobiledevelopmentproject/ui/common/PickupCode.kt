package com.example.mobiledevelopmentproject.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.ui.theme.MobileDevelopmentProjectTheme

// K9 (Mohamed): het vakje met de ophaalcode. Gebruikt in de bevestiging na reserveren (K9)
// en later in Bestellingen (K10). Stijl zoals in ontwerp 06: grijs vak, code groot en donkergroen.
@Composable
fun PickupCodeBox(code: String, modifier: Modifier = Modifier) {
    // TalkBack leest "K7P2QX" anders als één (onuitspreekbaar) woord.
    // Met spaties ertussen ("K 7 P 2 Q X") leest hij elk teken apart voor.
    val spokenCode = stringResource(R.string.content_description_pickup_code, code.toList().joinToString(" "))

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        // Lichtgrijs uit het thema, zoals het vak in het ontwerp.
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.pickup_code_label),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            // Monospace met veel letterafstand: elk teken even breed en los van elkaar,
            // makkelijk te vergelijken aan de kassa.
            Text(
                text = code,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 6.sp,
                // Donkergroen (GreenDark) uit het thema, zoals de code in het ontwerp.
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.semantics { contentDescription = spokenCode }
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun PickupCodeBoxPreview() {
    MobileDevelopmentProjectTheme {
        PickupCodeBox(code = "K7P2QX", modifier = Modifier.padding(16.dp))
    }
}
