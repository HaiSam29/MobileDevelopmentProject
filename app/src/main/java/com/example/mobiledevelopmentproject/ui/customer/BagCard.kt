package com.example.mobiledevelopmentproject.ui.customer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.data.model.Bag
import com.example.mobiledevelopmentproject.ui.common.BagPhoto
import com.example.mobiledevelopmentproject.ui.theme.BorderGray
import com.example.mobiledevelopmentproject.ui.theme.MobileDevelopmentProjectTheme
import com.example.mobiledevelopmentproject.ui.theme.WarningBackground
import com.example.mobiledevelopmentproject.ui.theme.WarningText
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// Belgische notatie: een komma als decimaalteken, ook als het toestel in het Engels staat.
private val BelgianLocale = Locale.forLanguageTag("nl-BE")

// Dezelfde vorm voor de kaart en de skeleton, zodat het scherm niet verspringt na het laden.
private val CardShape = RoundedCornerShape(16.dp)
private val PhotoShape = RoundedCornerShape(12.dp)
private val PhotoSize = 76.dp

// Eén pakket in de lijst (scherm 03 in SCHERMEN.md).
// Stateless: de kaart toont enkel wat ze krijgt en meldt een klik.
@Composable
fun BagCard(item: NearbyBag, onClick: () -> Unit) {
    val bag = item.bag

    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(modifier = Modifier.padding(12.dp)) {
            BagPhoto(
                photoBase64 = bag.photoBase64,
                modifier = Modifier
                    .size(PhotoSize)
                    .clip(PhotoShape)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                StoreAndDistanceRow(storeName = bag.storeName, distanceKm = item.distanceKm)
                Text(
                    text = bag.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                PickupWindowRow(start = bag.pickupStart.toDate(), end = bag.pickupEnd.toDate())
                Spacer(modifier = Modifier.height(2.dp))
                QuantityAndPriceRow(bag = bag)
            }
        }
    }
}

// Links de winkel, rechts de afstand.
@Composable
private fun StoreAndDistanceRow(storeName: String, distanceKm: Double) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // weight(1f): een lange winkelnaam wordt afgekort en duwt de afstand niet weg.
        Text(
            text = storeName,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.bag_distance, formatDistance(distanceKm)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

// Klok-icoon met "Vandaag 17:00 – 18:30".
@Composable
private fun PickupWindowRow(start: Date, end: Date) {
    val text = if (isToday(start)) {
        stringResource(R.string.bag_pickup_today, formatTime(start), formatTime(end))
    } else {
        stringResource(R.string.bag_pickup_date, formatDate(start), formatTime(start), formatTime(end))
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painter = painterResource(R.drawable.ic_clock),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// Links de chip "Nog 3 over", rechts de doorgestreepte waarde en de prijs.
@Composable
private fun QuantityAndPriceRow(bag: Bag) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(shape = RoundedCornerShape(8.dp), color = WarningBackground) {
            Text(
                text = stringResource(R.string.bag_quantity_left, bag.quantityLeft),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = WarningText,
                maxLines = 1
            )
        }
        // Neemt de lege ruimte in, zo staan de prijzen rechts.
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = stringResource(R.string.bag_price, formatPrice(bag.originalValue)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textDecoration = TextDecoration.LineThrough,
            maxLines = 1
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(R.string.bag_price, formatPrice(bag.price)),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1
        )
    }
}

// Lege kaart tijdens het laden (scherm 17): grijze blokken in plaats van foto en tekst.
@Composable
fun BagCardSkeleton() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(modifier = Modifier.padding(12.dp)) {
            Box(
                modifier = Modifier
                    .size(PhotoSize)
                    .clip(PhotoShape)
                    .background(SkeletonColor)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SkeletonLine(widthFraction = 0.5f, height = 10.dp)
                SkeletonLine(widthFraction = 0.8f, height = 14.dp)
                SkeletonLine(widthFraction = 0.6f, height = 10.dp)
            }
        }
    }
}

private val SkeletonColor = BorderGray.copy(alpha = 0.4f)

@Composable
private fun SkeletonLine(widthFraction: Float, height: Dp) {
    Box(
        modifier = Modifier
            .fillMaxWidth(widthFraction)
            .height(height)
            .clip(RoundedCornerShape(8.dp))
            .background(SkeletonColor)
    )
}

// 0.42 wordt "0,4". De eenheid (km) staat in strings.xml.
private fun formatDistance(distanceKm: Double): String {
    return String.format(BelgianLocale, "%.1f", distanceKm)
}

// 3.99 wordt "3,99". Het euroteken staat in strings.xml.
private fun formatPrice(price: Double): String {
    return String.format(BelgianLocale, "%.2f", price)
}

// SimpleDateFormat en Calendar, want java.time werkt pas vanaf Android 8 (API 26) en minSdk is 24.
private fun formatTime(date: Date): String {
    return SimpleDateFormat("HH:mm", Locale.ROOT).format(date)
}

private fun formatDate(date: Date): String {
    return SimpleDateFormat("dd/MM", Locale.ROOT).format(date)
}

private fun isToday(date: Date): Boolean {
    val today = Calendar.getInstance()
    val day = Calendar.getInstance().apply { time = date }
    return today.get(Calendar.YEAR) == day.get(Calendar.YEAR) &&
        today.get(Calendar.DAY_OF_YEAR) == day.get(Calendar.DAY_OF_YEAR)
}

@Preview(showBackground = true)
@Composable
private fun BagCardPreview() {
    MobileDevelopmentProjectTheme {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BagCard(
                item = NearbyBag(
                    bag = Bag(
                        storeName = "Bakkerij Het Korenaar",
                        title = "Verrassingspakket brood",
                        price = 3.99,
                        originalValue = 12.0,
                        quantityLeft = 3
                    ),
                    distanceKm = 0.4
                ),
                onClick = {}
            )
            BagCardSkeleton()
        }
    }
}
