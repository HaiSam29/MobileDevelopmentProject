package com.example.mobiledevelopmentproject.ui.merchant

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.data.model.Bag
import com.example.mobiledevelopmentproject.data.model.OrderStatus
import com.example.mobiledevelopmentproject.data.model.Reservation
import com.example.mobiledevelopmentproject.ui.common.BagPhoto
import com.example.mobiledevelopmentproject.ui.common.formatDate
import com.example.mobiledevelopmentproject.ui.common.formatPrice
import com.example.mobiledevelopmentproject.ui.common.formatTime
import com.example.mobiledevelopmentproject.ui.common.isToday
import com.example.mobiledevelopmentproject.ui.theme.GreenLight
import com.example.mobiledevelopmentproject.ui.theme.MobileDevelopmentProjectTheme
import com.example.mobiledevelopmentproject.ui.theme.TextGray
import java.util.Date

private val CardShape = RoundedCornerShape(16.dp)
private val PhotoShape = RoundedCornerShape(12.dp)
private val PhotoSize = 56.dp
private val ChipShape = RoundedCornerShape(8.dp)

// Een afgelopen pakket krijgt een vagere foto.
private const val EXPIRED_PHOTO_ALPHA = 0.5f

// Eén eigen pakket in "Mijn pakketten" (ontwerp 09), met daaronder de reservaties.
// Stateless: de kaart toont enkel wat ze krijgt. Klikken doet nog niets (H6/H7 komen later).
@Composable
fun MyBagCard(item: MyBagItem) {
    val bag = item.bag

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row {
                BagPhoto(
                    photoBase64 = bag.photoBase64,
                    modifier = Modifier
                        .size(PhotoSize)
                        .clip(PhotoShape)
                        .alpha(if (item.status == MyBagStatus.EXPIRED) EXPIRED_PHOTO_ALPHA else 1f)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    TitleAndStatusRow(title = bag.title, status = item.status)
                    Text(
                        text = pickupAndPriceText(bag),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = quantityAndReservationsText(bag, item.reservations.size),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Enkel een blok "Reservaties" als er reservaties zijn.
            if (item.reservations.isNotEmpty()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
                Text(
                    text = stringResource(R.string.my_bag_reservations_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(
                    modifier = Modifier.padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item.reservations.forEach { reservation ->
                        ReservationRow(reservation = reservation)
                    }
                }
            }
        }
    }
}

// Titel links (vet), status-chip rechts.
@Composable
private fun TitleAndStatusRow(title: String, status: MyBagStatus) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // weight(1f): een lange titel wordt afgekort en duwt de chip niet weg.
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(8.dp))
        // Enkel "Actief" is groen, de andere statussen zijn grijs.
        if (status == MyBagStatus.ACTIVE) {
            StatusChip(
                text = stringResource(status.label),
                textColor = MaterialTheme.colorScheme.primary,
                background = GreenLight
            )
        } else {
            StatusChip(
                text = stringResource(status.label),
                textColor = TextGray,
                background = MaterialTheme.colorScheme.surfaceVariant
            )
        }
    }
}

// Klein afgerond label, gebruikt voor de status van een pakket en van een reservatie.
@Composable
private fun StatusChip(text: String, textColor: Color, background: Color) {
    Surface(shape = ChipShape, color = background) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            maxLines = 1
        )
    }
}

// "Vandaag 17:00 – 18:30 · € 3,99" of "02/12 17:00 – 18:30 · € 3,99".
@Composable
private fun pickupAndPriceText(bag: Bag): String {
    val start: Date = bag.pickupStart.toDate()
    val end: Date = bag.pickupEnd.toDate()
    val window = if (isToday(start)) {
        stringResource(R.string.bag_pickup_today, formatTime(start), formatTime(end))
    } else {
        stringResource(R.string.bag_pickup_date, formatDate(start), formatTime(start), formatTime(end))
    }
    val price = stringResource(R.string.bag_price, formatPrice(bag.price))
    return "$window · $price"
}

// "3 van 5 over · 2 reservaties". pluralStringResource kiest "reservatie" of "reservaties".
@Composable
private fun quantityAndReservationsText(bag: Bag, reservationCount: Int): String {
    val quantity = stringResource(R.string.my_bag_quantity_left, bag.quantityLeft, bag.quantityTotal)
    // Eerste reservationCount kiest enkelvoud of meervoud, de tweede vult het getal in.
    val count = pluralStringResource(
        R.plurals.my_bags_reservation_count,
        reservationCount,
        reservationCount
    )
    return "$quantity · $count"
}

// Eén reservatie: naam en aantal, daaronder de ophaalcode, rechts de status.
@Composable
private fun ReservationRow(reservation: Reservation) {
    // Oude reservaties hebben nog geen naam: dan tonen we "Klant".
    val name = reservation.customerName.ifBlank { stringResource(R.string.my_bag_customer_unknown) }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.my_bag_reservation_line, name, reservation.quantity),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            // Monospace met letterafstand: elke letter even breed, makkelijk te vergelijken aan de kassa.
            Text(
                text = reservation.pickupCode,
                style = MaterialTheme.typography.bodyLarge,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        // Geannuleerde reservaties zijn al weggefilterd in de ViewModel.
        if (OrderStatus.fromValue(reservation.status) == OrderStatus.COLLECTED) {
            CollectedLabel()
        } else {
            StatusChip(
                text = stringResource(R.string.my_bag_reservation_reserved),
                textColor = MaterialTheme.colorScheme.primary,
                background = GreenLight
            )
        }
    }
}

// Vinkje + "Opgehaald" in grijs.
@Composable
private fun CollectedLabel() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // contentDescription null: de tekst ernaast zegt het al.
        Icon(
            painter = painterResource(R.drawable.ic_check),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = stringResource(R.string.my_bag_reservation_collected),
            style = MaterialTheme.typography.labelLarge,
            color = TextGray
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun MyBagCardPreview() {
    MobileDevelopmentProjectTheme {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MyBagCard(
                item = MyBagItem(
                    bag = Bag(
                        title = "Verrassingspakket brood",
                        price = 3.99,
                        quantityTotal = 5,
                        quantityLeft = 3
                    ),
                    status = MyBagStatus.ACTIVE,
                    reservations = listOf(
                        Reservation(customerName = "Sarah P.", quantity = 1, pickupCode = "K7P2QX"),
                        Reservation(
                            customerName = "Tom V.",
                            quantity = 1,
                            pickupCode = "M4R8BZ",
                            status = OrderStatus.COLLECTED.value
                        )
                    )
                )
            )
            MyBagCard(
                item = MyBagItem(
                    bag = Bag(title = "Koffiekoeken", price = 2.99, quantityTotal = 3),
                    status = MyBagStatus.EXPIRED,
                    reservations = emptyList()
                )
            )
        }
    }
}
