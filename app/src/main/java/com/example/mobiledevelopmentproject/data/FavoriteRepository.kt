package com.example.mobiledevelopmentproject.data

import com.example.mobiledevelopmentproject.data.local.FavoriteStore
import com.example.mobiledevelopmentproject.data.local.FavoriteStoreDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

// Favoriete winkels, enkel op dit toestel (Room), per ingelogde gebruiker (K12).
// Het detailscherm (hartje) en de tab Favorieten gebruiken allebei deze klasse,
// zodat ze precies hetzelfde doen.
//
// Room-Flows sturen vanzelf een nieuwe lijst als de tabel verandert.
// Daardoor verschijnt een favoriet meteen in de tab, zonder te verversen.
// De suspend-functies van Room (add, remove) draaien zelf op een achtergrondthread,
// dus we hoeven hier geen Dispatchers.IO te kiezen.
class FavoriteRepository(
    private val dao: FavoriteStoreDao,
    private val authRepository: AuthRepository = AuthRepository()
) {

    // Alle favorieten van de ingelogde gebruiker, gesorteerd op naam. Leeg als niemand ingelogd is.
    fun observeFavorites(): Flow<List<FavoriteStore>> {
        val userId = authRepository.currentUserId() ?: return flowOf(emptyList())
        return dao.getFavorites(userId)
    }

    // true als deze winkel een favoriet is. false als niemand ingelogd is.
    fun observeIsFavorite(storeId: String): Flow<Boolean> {
        val userId = authRepository.currentUserId() ?: return flowOf(false)
        return dao.isFavorite(storeId, userId)
    }

    // category is de waarde uit Firestore (bv. "bakery"), het scherm maakt er "Bakker" van.
    suspend fun add(storeId: String, name: String, category: String, address: String) {
        val userId = authRepository.currentUserId() ?: return
        dao.add(
            FavoriteStore(
                storeId = storeId,
                userId = userId,
                name = name,
                category = category,
                address = address,
                addedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun remove(storeId: String) {
        val userId = authRepository.currentUserId() ?: return
        dao.remove(storeId, userId)
    }
}
