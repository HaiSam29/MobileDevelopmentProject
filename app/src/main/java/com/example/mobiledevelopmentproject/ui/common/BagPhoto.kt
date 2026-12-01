package com.example.mobiledevelopmentproject.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.data.PhotoEncoder
import com.example.mobiledevelopmentproject.ui.theme.MobileDevelopmentProjectTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Toont de foto van een pakket. Zonder foto, of zolang ze nog omgezet wordt: een lichtgroen vak met een icoon.
// De grootte en de ronde hoeken (clip) geef je mee via modifier.
@Composable
fun BagPhoto(photoBase64: String, modifier: Modifier = Modifier) {
    // produceState start een coroutine en zet het resultaat in een State.
    // - photoBase64 is de sleutel: enkel als de foto verandert, wordt er opnieuw gedecodeerd.
    //   Dus niet bij elke recompositie.
    // - Dispatchers.Default: het decoderen is zwaar werk en gebeurt op een achtergrondthread.
    //   De main thread blijft vrij, zodat het scrollen niet hapert.
    val photo by produceState<ImageBitmap?>(initialValue = null, photoBase64) {
        value = withContext(Dispatchers.Default) {
            PhotoEncoder.decode(photoBase64)?.asImageBitmap()
        }
    }

    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        // Lokale kopie: photo is een delegate (by), daar werkt een smart cast niet op.
        val bitmap = photo
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = stringResource(R.string.content_description_bag_photo),
                // Crop vult het hele vak, wat buiten het vak valt wordt afgesneden.
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_gallery),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun BagPhotoPreview() {
    MobileDevelopmentProjectTheme {
        BagPhoto(photoBase64 = "", modifier = Modifier.size(76.dp))
    }
}
