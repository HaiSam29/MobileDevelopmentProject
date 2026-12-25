package com.example.mobiledevelopmentproject.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.GeoPoint

// Een document in de collectie "bags".
// storeName, location en category zijn een kopie van de winkel, zo hoef je die niet apart op te vragen.
data class Bag(
    @DocumentId var id: String = "",
    var storeId: String = "",
    var storeName: String = "",
    var title: String = "",
    var description: String = "",
    var price: Double = 0.0,
    var originalValue: Double = 0.0,
    var quantityTotal: Int = 0,
    // Daalt bij elke reservatie, de klant ziet dit als "Nog 3 over".
    var quantityLeft: Int = 0,
    var pickupStart: Timestamp = Timestamp(0, 0),
    var pickupEnd: Timestamp = Timestamp(0, 0),
    var location: GeoPoint = GeoPoint(0.0, 0.0),
    // K6 (Mohamed): kopie van Store.category (bv. "bakery"), zoals storeName en location.
    // Zo kan de klant filteren op categorie zonder de winkel apart op te vragen.
    // Standaard "": oude pakketten zonder dit veld worden nog altijd ingelezen.
    var category: String = "",
    // false als de handelaar het pakket offline haalt (H7).
    var active: Boolean = true,
    var photoBase64: String = "",
    // Extra veld, milliseconden sinds 1970.
    var createdAt: Long = 0
)

// Beschikbaar voor de klant: minstens 1 over, nog actief en het ophaalvenster is nog niet voorbij.
// now in milliseconden sinds 1970. Eén regel voor de lijst (Ontdekken) én de kaart,
// zo tonen ze altijd dezelfde pakketten.
fun Bag.isAvailable(now: Long): Boolean {
    return quantityLeft >= 1 && active && pickupEnd.toDate().time > now
}
