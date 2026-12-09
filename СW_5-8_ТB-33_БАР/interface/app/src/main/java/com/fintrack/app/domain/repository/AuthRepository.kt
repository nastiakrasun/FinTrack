package com.fintrack.app.domain.repository

import kotlinx.coroutines.flow.StateFlow

enum class AuthResult {
    SUCCESS,
    EMAIL_ALREADY_REGISTERED,
    INVALID_CREDENTIALS,
    NETWORK_ERROR,
    RATE_LIMITED,
    SERVER_ERROR,
    SESSION_EXPIRED
}

sealed interface AuthSessionResult {
    data class Authenticated(val email: String) : AuthSessionResult
    data class SignedOut(val sessionExpired: Boolean = false) : AuthSessionResult
    data class Failed(val result: AuthResult) : AuthSessionResult
}

interface AuthRepository {
    val sessionEmail: StateFlow<String?>

    suspend fun register(email: String, password: CharArray): AuthResult

    suspend fun login(email: String, password: CharArray): AuthResult

    suspend fun restoreSession(): AuthSessionResult

    suspend fun logout()
}
