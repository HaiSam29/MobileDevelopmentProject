package com.example.mobiledevelopmentproject.ui.auth

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.mobiledevelopmentproject.R
import com.example.mobiledevelopmentproject.data.AuthRepository
import com.example.mobiledevelopmentproject.data.NetworkChecker
import com.google.firebase.FirebaseException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginUiState(
    val email: String = "",
    val password: String = "",
    @StringRes val emailError: Int? = null,
    @StringRes val passwordError: Int? = null,
    @StringRes val generalError: Int? = null,
    // Verhoogt bij elke mislukte poging. Het scherm scrolt dan opnieuw naar de fout, ook als het
    // dezelfde fout is. Zelfde teller als in Mijn winkel.
    val scrollToErrorRequest: Int = 0,
    val isLoading: Boolean = false,
    val isSuccess: Boolean = false
)

class LoginViewModel(
    private val networkChecker: NetworkChecker,
    private val repository: AuthRepository = AuthRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    init {
        observeNetwork()
    }

    // "Geen internetverbinding" klopt niet meer zodra het internet terug is: dan wissen we die melding.
    // Andere fouten (bv. een fout wachtwoord) blijven staan.
    private fun observeNetwork() {
        viewModelScope.launch {
            networkChecker.observeOnline().collect { online ->
                if (online) {
                    _uiState.update {
                        if (it.generalError == R.string.error_no_internet) it.copy(generalError = null) else it
                    }
                }
            }
        }
    }

    fun onEmailChange(email: String) {
        _uiState.update { it.copy(email = email, emailError = null, generalError = null) }
    }

    fun onPasswordChange(password: String) {
        _uiState.update { it.copy(password = password, passwordError = null, generalError = null) }
    }

    fun login() {
        val state = _uiState.value
        if (state.isLoading) return

        val email = state.email.trim()
        val emailError = validateEmail(email)
        val passwordError = if (state.password.isEmpty()) R.string.error_password_required else null

        if (emailError != null || passwordError != null) {
            _uiState.update {
                it.copy(
                    emailError = emailError,
                    passwordError = passwordError,
                    scrollToErrorRequest = it.scrollToErrorRequest + 1
                )
            }
            return
        }

        _uiState.update { it.copy(isLoading = true, generalError = null) }

        viewModelScope.launch {
            try {
                repository.login(email, state.password)
                _uiState.update { it.copy(isLoading = false, isSuccess = true) }
            } catch (e: CancellationException) {
                // De coroutine wordt gestopt (scherm weg), dat is geen fout.
                throw e
            } catch (e: FirebaseException) {
                _uiState.update { it.copy(isLoading = false, generalError = e.toErrorMessage(), scrollToErrorRequest = it.scrollToErrorRequest + 1) }
            } catch (e: Exception) {
                // Vangnet: elke andere fout geeft een algemene melding in plaats van een crash.
                _uiState.update { it.copy(isLoading = false, generalError = R.string.error_general, scrollToErrorRequest = it.scrollToErrorRequest + 1) }
            }
        }
    }

    companion object {
        // NetworkChecker heeft een Context nodig: de Application, die leeft even lang als de app.
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY])
                LoginViewModel(NetworkChecker(application))
            }
        }
    }
}
