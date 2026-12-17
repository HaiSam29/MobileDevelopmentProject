package com.example.mobiledevelopmentproject.ui.auth

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.mobiledevelopmentproject.R

// Een neutrale plek voor de focus, voor de kolom rond een formulier. Er is niets van te zien.
//
// Waarom nodig? Met een fysiek toetsenbord (ook dat van de pc in de emulator) wil Android altijd dat
// iets de focus heeft. clearFocus() en een rotatie geven de focus dan aan het eerste veld, en zo
// opent het schermtoetsenbord vanzelf. Nu krijgt de kolom de focus, en die opent geen toetsenbord.
// Gebruik daarom focusRequester.requestFocus() in plaats van clearFocus().
fun Modifier.neutralFocus(focusRequester: FocusRequester): Modifier =
    this.focusRequester(focusRequester).focusTarget()

// Geeft een Modifier die naar dit onderdeel scrolt zodra er een fout verschijnt (errorRes niet null).
// Op een liggend scherm valt een melding anders onder of boven de rand.
// request: verandert dit getal, dan scrollen we opnieuw, ook als het dezelfde fout is
// (bv. twee keer na elkaar op Opslaan met een lege naam).
@Composable
fun scrollToError(@StringRes errorRes: Int?, request: Int = 0): Modifier {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(errorRes, request) {
        if (errorRes != null) requester.bringIntoView()
    }
    return Modifier.bringIntoViewRequester(requester)
}

// Onderdelen die zowel het inlogscherm als het registratiescherm gebruiken.

@Composable
fun LabeledTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    @StringRes errorRes: Int? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(text = placeholder) },
            isError = errorRes != null,
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            visualTransformation = visualTransformation
        )
        if (errorRes != null) {
            Spacer(modifier = Modifier.height(6.dp))
            ErrorMessage(messageRes = errorRes)
        }
    }
}

@Composable
fun ErrorMessage(@StringRes messageRes: Int, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painter = painterResource(R.drawable.ic_error),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(messageRes),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
fun LoadingButton(text: String, isLoading: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = !isLoading,
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
        shape = RoundedCornerShape(16.dp)
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 2.dp
            )
        } else {
            Text(text = text, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun FooterLink(text: String, linkText: String, onClick: () -> Unit, enabled: Boolean = true) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = text, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = onClick, enabled = enabled, modifier = Modifier.heightIn(min = 44.dp)) {
            Text(text = linkText, fontWeight = FontWeight.SemiBold)
        }
    }
}
