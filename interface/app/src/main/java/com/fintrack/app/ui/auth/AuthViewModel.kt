package com.fintrack.app.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fintrack.app.domain.repository.AuthRepository
import com.fintrack.app.domain.repository.AuthResult
import com.fintrack.app.domain.repository.AuthSessionResult
import com.fintrack.app.domain.repository.FinanceRepository
import com.fintrack.app.ui.form.validateConfirmPassword
import com.fintrack.app.ui.form.validateEmail
import com.fintrack.app.ui.form.validatePassword
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AuthUiState(
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val emailError: String? = null,
    val passwordError: String? = null,
    val confirmPasswordError: String? = null,
    val formError: String? = null,
    val isLoading: Boolean = false,
    val isInitializing: Boolean = false,
    val isSessionExpired: Boolean = false,
    val isRestoreFailed: Boolean = false,
    // Non-null means the user is authenticated; the UI reacts to it by navigating.
    val signedInEmail: String? = null
)

class AuthViewModel(
    private val authRepository: AuthRepository,
    // Password hashing is CPU-heavy, so repository calls run off the main thread.
    private val workDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val financeRepository: FinanceRepository? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AuthUiState(isInitializing = financeRepository != null)
    )
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    init {
        if (financeRepository != null) {
            viewModelScope.launch {
                financeRepository.clearUserData()
                restoreSession()
            }
            viewModelScope.launch {
                var hadSession = false
                authRepository.sessionEmail.collect { email ->
                    if (email != null) {
                        hadSession = true
                    } else if (hadSession && _uiState.value.signedInEmail != null) {
                        financeRepository.clearUserData()
                        _uiState.update {
                            it.copy(
                                signedInEmail = null,
                                isSessionExpired = true,
                                formError = "Сеанс завершився. Увійдіть знову."
                            )
                        }
                    }
                }
            }
        }
    }

    fun onEmailChange(value: String) {
        _uiState.update { it.copy(email = value, emailError = null, formError = null) }
    }

    fun onPasswordChange(value: String) {
        _uiState.update {
            it.copy(
                password = value,
                passwordError = null,
                confirmPasswordError = null,
                formError = null
            )
        }
    }

    fun onConfirmPasswordChange(value: String) {
        _uiState.update {
            it.copy(confirmPassword = value, confirmPasswordError = null, formError = null)
        }
    }

    // Called when switching between Login and Register: keeps the email, drops secrets and errors.
    fun onAuthScreenSwitched() {
        _uiState.update {
            AuthUiState(email = it.email, signedInEmail = it.signedInEmail)
        }
    }

    fun login() {
        val current = _uiState.value
        if (current.isLoading) return

        val email = current.email.trim()
        val emailError = validateEmail(email)
        val passwordError = validatePassword(current.password)
        if (emailError != null || passwordError != null) {
            _uiState.update {
                it.copy(emailError = emailError, passwordError = passwordError, formError = null)
            }
            return
        }

        val password = current.password.toCharArray()
        _uiState.update {
            it.copy(
                password = "",
                emailError = null,
                passwordError = null,
                formError = null,
                isLoading = true
            )
        }
        viewModelScope.launch {
            val result = try {
                withContext(workDispatcher) { authRepository.login(email, password) }
            } catch (failure: kotlinx.coroutines.CancellationException) {
                throw failure
            } catch (_: com.fintrack.app.data.remote.ApiFailure) {
                AuthResult.SERVER_ERROR
            }
            if (result == AuthResult.SUCCESS) financeRepository?.clearUserData()
            _uiState.update {
                if (result == AuthResult.SUCCESS) {
                    it.copy(
                        isLoading = false,
                        signedInEmail = authRepository.sessionEmail.value ?: email,
                        isSessionExpired = false,
                        isRestoreFailed = false
                    )
                } else {
                    it.copy(isLoading = false, formError = result.toUserMessage())
                }
            }
        }
    }

    fun register() {
        val current = _uiState.value
        if (current.isLoading) return

        val email = current.email.trim()
        val emailError = validateEmail(email)
        val passwordError = validatePassword(current.password)
        val confirmPasswordError = validateConfirmPassword(current.password, current.confirmPassword)
        if (emailError != null || passwordError != null || confirmPasswordError != null) {
            _uiState.update {
                it.copy(
                    emailError = emailError,
                    passwordError = passwordError,
                    confirmPasswordError = confirmPasswordError,
                    formError = null
                )
            }
            return
        }

        val password = current.password.toCharArray()
        _uiState.update {
            it.copy(
                password = "",
                confirmPassword = "",
                emailError = null,
                passwordError = null,
                confirmPasswordError = null,
                formError = null,
                isLoading = true
            )
        }
        viewModelScope.launch {
            val result = try {
                withContext(workDispatcher) { authRepository.register(email, password) }
            } catch (failure: kotlinx.coroutines.CancellationException) {
                throw failure
            } catch (_: com.fintrack.app.data.remote.ApiFailure) {
                AuthResult.SERVER_ERROR
            }
            if (result == AuthResult.SUCCESS) financeRepository?.clearUserData()
            _uiState.update {
                when (result) {
                    AuthResult.SUCCESS -> it.copy(
                        isLoading = false,
                        signedInEmail = authRepository.sessionEmail.value ?: email,
                        isSessionExpired = false,
                        isRestoreFailed = false
                    )
                    AuthResult.EMAIL_ALREADY_REGISTERED -> it.copy(
                        isLoading = false,
                        emailError = "Обліковий запис із цією адресою вже існує."
                    )

                    AuthResult.INVALID_CREDENTIALS -> it.copy(
                        isLoading = false,
                        formError = result.toUserMessage()
                    )
                    AuthResult.NETWORK_ERROR, AuthResult.RATE_LIMITED, AuthResult.SERVER_ERROR,
                    AuthResult.SESSION_EXPIRED ->
                        it.copy(isLoading = false, formError = result.toUserMessage())
                }
            }
        }
    }

    fun logout() {
        financeRepository?.let { repository ->
            viewModelScope.launch { repository.clearUserData() }
        }
        _uiState.value = AuthUiState()
        viewModelScope.launch { authRepository.logout() }
    }

    fun retrySessionRestore() {
        if (_uiState.value.isLoading || _uiState.value.isInitializing) return
        _uiState.update { it.copy(isInitializing = true, formError = null) }
        viewModelScope.launch { restoreSession() }
    }

    private suspend fun restoreSession() {
        val result = try {
            withContext(workDispatcher) { authRepository.restoreSession() }
        } catch (failure: kotlinx.coroutines.CancellationException) {
            throw failure
        } catch (_: com.fintrack.app.data.remote.ApiFailure) {
            AuthSessionResult.Failed(AuthResult.SERVER_ERROR)
        }
        when (result) {
            is AuthSessionResult.Authenticated -> _uiState.update {
                it.copy(signedInEmail = result.email, isInitializing = false, isSessionExpired = false)
            }
            is AuthSessionResult.SignedOut -> _uiState.update {
                it.copy(
                    isInitializing = false,
                    isRestoreFailed = false,
                    isSessionExpired = result.sessionExpired,
                    formError = if (result.sessionExpired) AuthResult.SESSION_EXPIRED.toUserMessage() else null
                )
            }
            is AuthSessionResult.Failed -> _uiState.update {
                it.copy(
                    isInitializing = false,
                    isRestoreFailed = true,
                    formError = result.result.toUserMessage()
                )
            }
        }
    }
}

private fun AuthResult.toUserMessage(): String = when (this) {
    AuthResult.SUCCESS -> ""
    AuthResult.EMAIL_ALREADY_REGISTERED -> "Обліковий запис із цією адресою вже існує."
    AuthResult.INVALID_CREDENTIALS -> "Неправильна електронна адреса або пароль."
    AuthResult.NETWORK_ERROR -> "Немає зв’язку з сервером. Операцію не виконано."
    AuthResult.RATE_LIMITED -> "Забагато спроб. Спробуйте пізніше."
    AuthResult.SERVER_ERROR -> "Помилка сервера. Спробуйте пізніше."
    AuthResult.SESSION_EXPIRED -> "Сеанс завершився. Увійдіть знову."
}
