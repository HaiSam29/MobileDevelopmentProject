package com.example.mobiledevelopmentproject.data

import com.example.mobiledevelopmentproject.data.local.CachedReservation
import com.example.mobiledevelopmentproject.data.local.CachedReservationDao
import com.example.mobiledevelopmentproject.data.model.OrderStatus
import com.example.mobiledevelopmentproject.data.model.Reservation
import kotlinx.coroutines.flow.Flow

// K10 (Mohamed): de bestellingen van de klant. Het scherm leest enkel uit Room; Firestore houdt Room bij.
//
// Room is de enige bron voor het scherm ("single source of truth"). Zonder internet stuurt
// Firestore niets nieuws, maar Room heeft alles nog: Bestellingen werkt dus ook offline.
//
// We bewaren altijd met upsert: bestaat het id al, dan wordt die rij bijgewerkt in plaats van
// een tweede rij te maken. Zet de handelaar de status in Firestore op "collected", dan komt
// dezelfde reservatie opnieuw binnen en wordt enkel de status in Room aangepast.
class OrderRepository(
    private val dao: CachedReservationDao,
    private val reservationRepository: ReservationRepository = ReservationRepository()
) {

    // Alle bewaarde bestellingen van deze klant. De Flow stuurt een nieuwe lijst telkens de tabel verandert.
    // Room filtert op userId: een andere klant op hetzelfde toestel ziet deze bestellingen niet.
    fun observeOrders(userId: String): Flow<List<CachedReservation>> {
        return dao.getReservations(userId)
    }

    // Volgt de reservaties in Firestore (snapshots(), realtime) en zet elke nieuwe lijst in Room.
    // Eindigt niet vanzelf: collect blijft wachten op de volgende lijst, tot de ViewModel de Job stopt.
    // Een fout van Firestore (bv. PERMISSION_DENIED) gaat naar buiten, de ViewModel vangt ze op.
    suspend fun syncFromFirestore(userId: String) {
        reservationRepository.observeReservationsForCustomer(userId).collect { reservations ->
            dao.upsertAll(reservations.map { it.toCached() })
        }
    }

    // Eén reservatie in Room zetten, meteen na het reserveren (BagDetailViewModel).
    // Zo staat ze in Bestellingen, ook als de klant daarna meteen offline gaat.
    suspend fun save(reservation: Reservation) {
        dao.upsert(reservation.toCached())
    }

    // Van een Firestore-document naar een rij in Room.
    // Tijden: Timestamp wordt milliseconden; status: tekst ("reserved") wordt de enum.
    private fun Reservation.toCached(): CachedReservation {
        return CachedReservation(
            id = id,
            userId = customerId,
            bagId = bagId,
            bagTitle = bagTitle,
            storeName = storeName,
            quantity = quantity,
            pickupCode = pickupCode,
            pickupStart = pickupStart.toDate().time,
            pickupEnd = pickupEnd.toDate().time,
            status = OrderStatus.fromValue(status),
            createdAt = createdAt
        )
    }
}
