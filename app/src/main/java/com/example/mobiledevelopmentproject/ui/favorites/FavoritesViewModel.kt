package com.example.mobiledevelopmentproject.ui.favorites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.mobiledevelopmentproject.data.FavoriteRepository
import com.example.mobiledevelopmentproject.data.local.AppDatabase
import com.example.mobiledevelopmentproject.data.local.FavoriteStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class FavoritesUiState(
    // true tot Room de eerste lijst gestuurd heeft.
    val isLoading: Boolean = true,
    val favorites: List<FavoriteStore> = emptyList()
)

// ViewModel van de tab Favorieten (K12).
class FavoritesViewModel(
    private val favoriteRepository: FavoriteRepository
) : ViewModel() {

    // stateIn maakt van de Flow uit Room een StateFlow met een beginwaarde (laden),
    // die het scherm kan lezen met collectAsStateWithLifecycle.
    // WhileSubscribed(5_000): de query loopt zolang het scherm kijkt, en nog 5 seconden langer.
    // Bij een rotatie is het scherm maar heel even weg, dus de query start niet opnieuw.
    // Ga je echt weg, dan stopt de query na 5 seconden en verbruikt ze niets meer.
    val uiState: StateFlow<FavoritesUiState> = favoriteRepository.observeFavorites()
        .map { favorites -> FavoritesUiState(isLoading = false, favorites = favorites) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = FavoritesUiState()
        )

    // Hartje in de lijst: uit de favorieten halen. Room stuurt daarna zelf de nieuwe lijst.
    fun onRemoveFavorite(storeId: String) {
        viewModelScope.launch {
            favoriteRepository.remove(storeId)
        }
    }

    companion object {
        // FavoriteRepository heeft de DAO uit Room nodig, en die een Context.
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY])
                val dao = AppDatabase.getInstance(application).favoriteStoreDao()
                FavoritesViewModel(FavoriteRepository(dao))
            }
        }
    }
}
