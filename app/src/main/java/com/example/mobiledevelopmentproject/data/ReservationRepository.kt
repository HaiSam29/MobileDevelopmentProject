package com.example.mobiledevelopmentproject.data

import com.example.mobiledevelopmentproject.data.model.Bag
import com.example.mobiledevelopmentproject.data.model.OrderStatus
import com.example.mobiledevelopmentproject.data.model.Reservation
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private const val RESERVATIONS_COLLECTION = "reservations"
private const val BAGS_COLLECTION = "bags"
private const val PICKUP_CODE_LENGTH = 6

// Zonder 0/O en 1/I, die lijken te veel op elkaar als je de code in de winkel toont.
private const val PICKUP_CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

// Bij een fout gooit elke functie een FirebaseException, de ViewModel vangt die op.
class ReservationRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {

    private val reservations = firestore.collection(RESERVATIONS_COLLECTION)

    // Verlaagt het aantal van het pakket en maakt de reservatie aan, allebei of geen van beide.
    // In een transactie, zodat twee klanten niet tegelijk het laatste pakket krijgen.
    // Een transactie werkt niet offline: zonder internet faalt ze met code UNAVAILABLE.
    // customerName heeft een standaardwaarde, zodat bestaande aanroepen blijven werken.
    suspend fun reserve(
        bagId: String,
        customerId: String,
        quantity: Int,
        customerName: String = ""
    ): Reservation {
        // K8 (Mohamed): 0 of een negatief aantal zou quantityLeft laten stijgen. Meteen weigeren,
        // nog vóór de transactie: er moet dan niets gelezen of geschreven worden.
        if (quantity < 1) {
            throw FirebaseFirestoreException(
                "Quantity must be at least 1",
                FirebaseFirestoreException.Code.INVALID_ARGUMENT
            )
        }

        val bagRef = firestore.collection(BAGS_COLLECTION).document(bagId)
        val reservationRef = reservations.document()

        return firestore.runTransaction { transaction ->
            val bag = transaction.get(bagRef).toObject(Bag::class.java)
                ?: throw FirebaseFirestoreException(
                    "Bag not found",
                    FirebaseFirestoreException.Code.NOT_FOUND
                )

            // K8 (Mohamed): ook weigeren als het ophaalvenster voorbij is. Het scherm controleert dat
            // al, maar de klant kan het scherm open laten staan tot na het venster en dan pas tikken.
            // Een fout die je zelf in de transactie gooit, stopt de transactie: er wordt dan niets
            // geschreven (quantityLeft blijft gelijk en er komt geen reservatie), en await() gooit de fout.
            val pickupOver = bag.pickupEnd.toDate().time <= System.currentTimeMillis()
            if (!bag.active || bag.quantityLeft < quantity || pickupOver) {
                throw FirebaseFirestoreException(
                    "Not enough bags left",
                    FirebaseFirestoreException.Code.FAILED_PRECONDITION
                )
            }

            // storeName staat al in het pakket, de winkel apart lezen is niet nodig.
            val reservation = Reservation(
                bagId = bagId,
                storeId = bag.storeId,
                customerId = customerId,
                quantity = quantity,
                pickupCode = generatePickupCode(),
                status = OrderStatus.RESERVED.value,
                createdAt = System.currentTimeMillis(),
                bagTitle = bag.title,
                storeName = bag.storeName,
                pickupStart = bag.pickupStart,
                pickupEnd = bag.pickupEnd,
                customerName = customerName
            )

            // In een transactie komen eerst alle get's, pas daarna de schrijfacties.
            transaction.update(bagRef, "quantityLeft", bag.quantityLeft - quantity)
            transaction.set(reservationRef, reservation)

            reservation.copy(id = reservationRef.id)
        }.await()
    }

    // Nieuwste eerst, gesorteerd in Kotlin om een extra index in Firestore te vermijden.
    fun observeReservationsForCustomer(customerId: String): Flow<List<Reservation>> {
        return reservations
            .whereEqualTo("customerId", customerId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(Reservation::class.java).sortedByDescending { it.createdAt }
            }
    }

    // Alle reservaties van één winkel, voor "Mijn pakketten" van de handelaar (H5).
    // De security rules laten een handelaar enkel reservaties van zijn eigen winkel lezen,
    // daarom moet de query filteren op storeId.
    // Nieuwste eerst, gesorteerd in Kotlin: orderBy in Firestore vraagt een extra index.
    fun observeReservationsForStore(storeId: String): Flow<List<Reservation>> {
        return reservations
            .whereEqualTo("storeId", storeId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(Reservation::class.java).sortedByDescending { it.createdAt }
            }
    }

    // Niet gegarandeerd uniek, maar de winkel ziet de code altijd samen met het pakket.
    private fun generatePickupCode(): String {
        return (1..PICKUP_CODE_LENGTH)
            .map { PICKUP_CODE_CHARS.random() }
            .joinToString("")
    }
}
