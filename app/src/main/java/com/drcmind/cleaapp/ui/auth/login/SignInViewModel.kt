package com.drcmind.cleaapp.ui.auth.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drcmind.cleaapp.domain.model.AuthResult
import com.drcmind.cleaapp.domain.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SignInViewModel(
    private val repository: AuthRepository
) : ViewModel() {

    companion object {
        private val EMAIL_REGEX = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    }

    private val _state = MutableStateFlow(SignInState())
    val state: StateFlow<SignInState> = _state.asStateFlow()

    fun onNameChange(name: String) {
        _state.update { it.copy(name = name, globalError = null, fieldErrors = it.fieldErrors - "name") }
    }

    fun onEmailChange(email: String) {
        _state.update { it.copy(email = email, globalError = null, fieldErrors = it.fieldErrors - "email") }
    }

    fun onPasswordChange(password: String) {
        _state.update { it.copy(password = password, globalError = null, fieldErrors = it.fieldErrors - "password") }
    }

    fun onPasswordConfirmationChange(passwordConfirmation: String) {
        _state.update {
            it.copy(
                passwordConfirmation = passwordConfirmation,
                globalError = null,
                fieldErrors = it.fieldErrors - "password_confirmation"
            )
        }
    }

    fun register() {
        val currentState = _state.value
        val name = currentState.name.trim()
        val email = currentState.email.trim()
        val password = currentState.password
        val passwordConfirmation = currentState.passwordConfirmation

        if (name.isBlank() || email.isBlank() || password.isBlank() || passwordConfirmation.isBlank()) {
            _state.update {
                it.copy(name = name, email = email, globalError = "Veuillez remplir tous les champs")
            }
            return
        }

        if (!EMAIL_REGEX.matches(email)) {
            _state.update {
                it.copy(
                    name = name,
                    email = email,
                    fieldErrors = it.fieldErrors + ("email" to listOf("Adresse email invalide"))
                )
            }
            return
        }

        if (password.length < 8) {
            _state.update {
                it.copy(
                    name = name,
                    email = email,
                    fieldErrors = it.fieldErrors + ("password" to listOf("Le mot de passe doit contenir au moins 8 caractères"))
                )
            }
            return
        }

        if (password != passwordConfirmation) {
            _state.update {
                it.copy(
                    name = name,
                    email = email,
                    globalError = "Les mots de passe ne correspondent pas"
                )
            }
            return
        }

        viewModelScope.launch {
            _state.update {
                it.copy(
                    name = name,
                    email = email,
                    isLoading = true,
                    globalError = null,
                    fieldErrors = emptyMap()
                )
            }

            val result = repository.register(name, email, password, passwordConfirmation)

            when (result) {
                is AuthResult.Success -> {
                    _state.update { it.copy(isLoading = false, isSuccess = true) }
                }
                is AuthResult.Error -> {
                    _state.update {
                        it.copy(
                            isLoading = false,
                            globalError = if (result.fieldErrors.isEmpty()) result.message else null,
                            fieldErrors = result.fieldErrors
                        )
                    }
                }
                else -> {}
            }
        }
    }
}
