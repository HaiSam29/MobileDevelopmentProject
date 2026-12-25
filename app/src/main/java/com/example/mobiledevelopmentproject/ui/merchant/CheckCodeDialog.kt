package com.example.mobiledevelopmentproject.ui.merchant

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.data.model.Bag
import com.example.mobiledevelopmentproject.data.model.Reservation
import com.example.mobiledevelopmentproject.ui.common.PickupCodeBox
import com.example.mobiledevelopmentproject.ui.common.formatDate
import com.example.mobiledevelopmentproject.ui.common.formatTime
import com.example.mobiledevelopmentproject.ui.common.isToday
import com.example.mobiledevelopmentproject.ui.theme.MobileDevelopmentProjectTheme
import com.google.firebase.Timestamp
import java.util.Date

// H6 (Mohamed): dialoog "Ophaalcode controleren", zoals ReservationDialog in K9.
// Stateless: alles komt uit CheckCodeUiState (in de ViewModel), elke klik gaat terug naar de ViewModel.
// Stap 1: code typen en controleren. Stap 2 (found != null): de reservatie tonen en "Markeer als opgehaald".
@Composable
fun CheckCodeDialog(
    state: CheckCodeUiState,
    onCodeChange: (String) -> Unit,
    onCheckClick: () -> Unit,
    onMarkCollectedClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val found = state.found

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.check_code_title)) },
        text = {
            // verticalScroll: op een liggend scherm past stap 2 niet altijd.
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (found == null) {
                    CodeInput(state = state, onCodeChange = onCodeChange, onCheckClick = onCheckClick)
                } else {
                    FoundContent(found = found, error = state.error)
                }
            }
        },
        confirmButton = {
            if (found == null) {
                TextButton(onClick = onCheckClick, enabled = state.canCheck) {
                    Text(text = stringResource(R.string.check_code_check))
                }
            } else {
                TextButton(onClick = onMarkCollectedClick, enabled = !state.isSaving) {
                    if (state.isSaving) {
                        // G3: kleine spinner in de knop tijdens de transactie.
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(text = stringResource(R.string.check_code_mark_collected))
                }
            }
        },
        dismissButton = {
            if (found == null) {
                TextButton(onClick = onDismiss) {
                    Text(text = stringResource(R.string.check_code_cancel))
                }
            } else {
                // "Andere code": een lege code wist ook found en error (zie onCodeChange), dus terug naar stap 1.
                TextButton(onClick = { onCodeChange("") }, enabled = !state.isSaving) {
                    Text(text = stringResource(R.string.check_code_other))
                }
            }
        }
    )
}

// Stap 1: het tekstveld met de code van de klant.
@Composable
private fun CodeInput(
    state: CheckCodeUiState,
    onCodeChange: (String) -> Unit,
    onCheckClick: () -> Unit
) {
    val error = state.error
    OutlinedTextField(
        value = state.code,
        onValueChange = onCodeChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(text = stringResource(R.string.check_code_label)) },
        singleLine = true,
        // Monospace met letterafstand, zoals de code in MyBagCard: makkelijk te vergelijken.
        textStyle = TextStyle(
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            letterSpacing = 4.sp
        ),
        // Toetsenbord meteen in hoofdletters, zonder suggesties (Ascii), met "Klaar" rechtsonder.
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Characters,
            keyboardType = KeyboardType.Ascii,
            imeAction = ImeAction.Done
        ),
        // "Klaar" op het toetsenbord doet hetzelfde als de knop "Controleren".
        keyboardActions = KeyboardActions(onDone = { if (state.canCheck) onCheckClick() }),
        isError = error != null,
        supportingText = error?.let { { Text(text = stringResource(it)) } }
    )
}

// Stap 2: de gevonden reservatie.
@Composable
private fun FoundContent(found: FoundReservation, @StringRes error: Int?) {
    val reservation = found.reservation
    // Oude reservaties hebben nog geen naam: dan "Klant".
    val name = reservation.customerName.ifBlank { stringResource(R.string.my_bag_customer_unknown) }
    val start = reservation.pickupStart.toDate()
    val end = reservation.pickupEnd.toDate()
    val window = if (isToday(start)) {
        stringResource(R.string.bag_pickup_today, formatTime(start), formatTime(end))
    } else {
        stringResource(R.string.bag_pickup_date, formatDate(start), formatTime(start), formatTime(end))
    }
    // De titel staat in de reservatie (kopie van het moment van reserveren); leeg bij oude data: dan uit het pakket.
    val title = reservation.bagTitle.ifBlank { found.bag.title }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PickupCodeBox(code = reservation.pickupCode)
        // Groen vinkje + "Code klopt".
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.check_code_found),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Text(
            text = stringResource(R.string.my_bag_reservation_line, name, reservation.quantity),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(text = title, style = MaterialTheme.typography.bodyLarge)
        Text(
            text = window,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        // Foutmelding (bv. geen internet) boven de knoppen.
        if (error != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(error),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CheckCodeDialogInputPreview() {
    MobileDevelopmentProjectTheme {
        CheckCodeDialog(
            state = CheckCodeUiState(isOpen = true, code = "AAAAAA", error = R.string.check_code_not_found),
            onCodeChange = {},
            onCheckClick = {},
            onMarkCollectedClick = {},
            onDismiss = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun CheckCodeDialogFoundPreview() {
    val now = Date()
    val later = Date(now.time + 90 * 60 * 1000L)
    val reservation = Reservation(
        customerName = "Sarah P.",
        quantity = 1,
        pickupCode = "K7P2QX",
        bagTitle = "Verrassingspakket brood",
        pickupStart = Timestamp(now),
        pickupEnd = Timestamp(later)
    )
    MobileDevelopmentProjectTheme {
        CheckCodeDialog(
            state = CheckCodeUiState(
                isOpen = true,
                code = "K7P2QX",
                found = FoundReservation(reservation, Bag(title = "Verrassingspakket brood"))
            ),
            onCodeChange = {},
            onCheckClick = {},
            onMarkCollectedClick = {},
            onDismiss = {}
        )
    }
}
