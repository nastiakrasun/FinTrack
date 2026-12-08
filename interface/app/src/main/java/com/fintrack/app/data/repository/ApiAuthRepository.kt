package com.fintrack.app.data.repository

import com.fintrack.app.data.remote.ApiFailure
import com.fintrack.app.data.remote.AuthApi
import com.fintrack.app.data.remote.FinTrackApiClient
import com.fintrack.app.data.remote.LoginRequest
import com.fintrack.app.data.remote.RegisterRequest
import com.fintrack.app.data.remote.SessionTokenStore
import com.fintrack.app.data.remote.apiCall
import com.fintrack.app.data.remote.requireBody
import com.fintrack.app.domain.repository.AuthRepository
import com.fintrack.app.domain.repository.AuthResult
import com.fintrack.app.domain.repository.AuthSessionResult
import java.time.Instant
import java.util.Locale

class ApiAuthRepository(
    private val api: AuthApi,
    private val apiClient: FinTrackApiClient,
    private val tokenStore: SessionTokenStore
) : AuthRepository {
    override val sessionEmail = tokenStore.sessionEmail

    override suspend fun register(email: String, password: CharArray): AuthResult {
        val normalizedEmail = email.trim().lowercase(Locale.ROOT)
        val secret = String(password)
        password.fill('\u0000')
        return try {
            apiCall {
                val response = api.register(RegisterRequest(normalizedEmail, secret))
                if (response.code() == 409) return@apiCall AuthResult.EMAIL_ALREADY_REGISTERED
                response.requireBody(apiClient.gson)
                loginSecret(normalizedEmail, secret)
            }
        } catch (failure: ApiFailure) {
            failure.toAuthResult()
        } catch (_: java.security.GeneralSecurityException) {
            AuthResult.SERVER_ERROR
        } catch (_: IllegalStateException) {
            AuthResult.SERVER_ERROR
        } finally {
            secret.toCharArray().fill('\u0000')
        }
    }

    override suspend fun login(email: String, password: CharArray): AuthResult {
        val normalizedEmail = email.trim().lowercase(Locale.ROOT)
        val secret = String(password)
        password.fill('\u0000')
        return try {
            loginSecret(normalizedEmail, secret)
        } catch (failure: ApiFailure) {
            failure.toAuthResult()
        } catch (_: java.security.GeneralSecurityException) {
            AuthResult.SERVER_ERROR
        } catch (_: IllegalStateException) {
            AuthResult.SERVER_ERROR
        } finally {
            secret.toCharArray().fill('\u0000')
        }
    }

    override suspend fun restoreSession(): AuthSessionResult {
        if (tokenStore.token().isNullOrBlank()) {
            return AuthSessionResult.SignedOut(tokenStore.consumeExpiredSession())
        }
        return try {
            val user = apiCall { api.me().requireBody(apiClient.gson) }
            AuthSessionResult.Authenticated(user.email)
        } catch (failure: ApiFailure) {
            if (failure == ApiFailure.SessionExpired) tokenStore.clear()
            when (failure.toAuthResult()) {
                AuthResult.NETWORK_ERROR, AuthResult.RATE_LIMITED, AuthResult.SERVER_ERROR ->
                    AuthSessionResult.Failed(failure.toAuthResult())
                else -> AuthSessionResult.SignedOut(failure == ApiFailure.SessionExpired)
            }
        }
    }

    override suspend fun logout() {
        tokenStore.clear()
    }

    private suspend fun loginSecret(email: String, secret: String): AuthResult {
        val response = apiCall { api.login(LoginRequest(email, secret)) }
        if (!response.isSuccessful) {
            return when (response.code()) {
                401, 400 -> AuthResult.INVALID_CREDENTIALS
                429 -> AuthResult.RATE_LIMITED
                in 500..599 -> AuthResult.SERVER_ERROR
                else -> AuthResult.INVALID_CREDENTIALS
            }
        }
        val login = response.requireBody(apiClient.gson)
        val expiry = runCatching { Instant.parse(login.expiresAtUtc) }.getOrElse {
            throw ApiFailure.Server
        }
        tokenStore.save(login.accessToken, expiry, login.user.email)
        return AuthResult.SUCCESS
    }
}

private fun ApiFailure.toAuthResult(): AuthResult = when (this) {
    ApiFailure.Network -> AuthResult.NETWORK_ERROR
    ApiFailure.RateLimited -> AuthResult.RATE_LIMITED
    ApiFailure.Server -> AuthResult.SERVER_ERROR
    ApiFailure.SessionExpired -> AuthResult.INVALID_CREDENTIALS
    is ApiFailure.Client -> when (status) {
        409 -> AuthResult.EMAIL_ALREADY_REGISTERED
        else -> AuthResult.INVALID_CREDENTIALS
    }
}
