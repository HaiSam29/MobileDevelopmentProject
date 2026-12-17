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
import com.example.mobiledevelopmentproject.data.model.UserRole
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val MIN_PASSWORD_LENGTH = 6
private const val ERROR_INVALID_EMAIL = "ERROR_INVALID_EMAIL"

data class RegisterUiState(
    val name: String = "",
    val email: String = "",
    val password: String = "",
    val role: UserRole = UserRole.CUSTOMER,
    @StringRes val nameError: Int? = null,
    @StringRes val emailError: Int? = null,
    @StringRes val passwordError: Int? = null,
    @StringRes val generalError: Int? = null,
    // Verhoogt bij elke mislukte poging. Het scherm scrolt dan opnieuw naar de fout, ook als het
    // dezelfde fout is. Zelfde teller als in Mijn winkel.
    val scrollToErrorRequest: Int = 0,
    val isLoading: Boolean = false,
    val isSuccess: Boolean = false
)

class RegisterViewModel(
    private val networkChecker: NetworkChecker,
    private val repository: AuthRepository = AuthRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(RegisterUiState())
    val uiState: StateFlow<RegisterUiState> = _uiState.asStateFlow()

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

    fun onNameChange(name: String) {
        _uiState.update { it.copy(name = name, nameError = null, generalError = null) }
    }

    fun onEmailChange(email: String) {
        _uiState.update { it.copy(email = email, emailError = null, generalError = null) }
    }

    fun onPasswordChange(password: String) {
        _uiState.update { it.copy(password = password, passwordError = null, generalError = null) }
    }

    fun onRoleChange(role: UserRole) {
        _uiState.update { it.copy(role = role) }
    }

    fun register() {
        val state = _uiState.value
        if (state.isLoading) return

        val name = state.name.trim()
        val email = state.email.trim()
        val nameError = if (name.isEmpty()) R.string.error_name_required else null
        val emailError = validateEmail(email)
        val passwordError = validatePassword(state.password)

        if (nameError != null || emailError != null || passwordError != null) {
            _uiState.update {
                it.copy(
                    nameError = nameError,
                    emailError = emailError,
                    passwordError = passwordError,
                    scrollToErrorRequest = it.scrollToErrorRequest + 1
                )
            }
            return
        }

        // Zonder internet beginnen we er niet aan, zoals bij Mijn winkel: geen half gemaakt account.
        if (!networkChecker.isOnline()) {
            _uiState.update { it.copy(generalError = R.string.error_no_internet, scrollToErrorRequest = it.scrollToErrorRequest + 1) }
            return
        }

        _uiState.update { it.copy(isLoading = true, generalError = null) }

        viewModelScope.launch {
            try {
                repository.register(name, email, state.password, state.role)
                _uiState.update { it.copy(isLoading = false, isSuccess = true) }
            } catch (e: CancellationException) {
                // De coroutine wordt gestopt (scherm weg), dat is geen fout.
                throw e
            } catch (e: FirebaseException) {
                _uiState.update { it.withError(e).copy(isLoading = false, scrollToErrorRequest = it.scrollToErrorRequest + 1) }
            } catch (e: Exception) {
                // Vangnet: elke andere fout geeft een algemene melding in plaats van een crash.
                _uiState.update { it.copy(isLoading = false, generalError = R.string.error_general, scrollToErrorRequest = it.scrollToErrorRequest + 1) }
            }
        }
    }

    @StringRes
    private fun validatePassword(password: String): Int? = when {
        password.isEmpty() -> R.string.error_password_required
        password.length < MIN_PASSWORD_LENGTH -> R.string.error_password_too_short
        else -> null
    }

    // Fouten over een veld komen bij dat veld te staan, de rest boven de knop.
    // WeakPassword staat voor InvalidCredentials omdat het daar een subklasse van is.
    private fun RegisterUiState.withError(e: FirebaseException): RegisterUiState = when (e) {
        is FirebaseAuthUserCollisionException -> copy(emailError = R.string.error_email_in_use)
        is FirebaseAuthWeakPasswordException -> copy(passwordError = R.string.error_password_too_short)
        // Firebase gebruikt InvalidCredentials voor meerdere fouten, enkel deze code gaat over het e-mailadres.
        is FirebaseAuthInvalidCredentialsException ->
            if (e.errorCode == ERROR_INVALID_EMAIL) {
                copy(emailError = R.string.error_email_invalid)
            } else {
                copy(generalError = R.string.error_general)
            }
        else -> copy(generalError = e.toErrorMessage())
    }

    companion object {
        // NetworkChecker heeft een Context nodig: de Application, die leeft even lang als de app.
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val application = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY])
                RegisterViewModel(NetworkChecker(application))
            }
        }
    }
}
