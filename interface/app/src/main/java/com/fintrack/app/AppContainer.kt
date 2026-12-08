package com.fintrack.app

import android.content.Context
import com.fintrack.app.data.remote.FinTrackApiClient
import com.fintrack.app.data.remote.SessionTokenStore
import com.fintrack.app.data.repository.ApiFinanceRepository
import com.fintrack.app.data.repository.ApiAuthRepository
import com.fintrack.app.domain.repository.AuthRepository
import com.fintrack.app.domain.repository.FinanceRepository

// Holds app-wide singletons so they survive Activity recreation (e.g. rotation).
class AppContainer(context: Context) {
    private val tokenStore = SessionTokenStore(context)
    private val apiClient = FinTrackApiClient(tokenStore)
    val authRepository: AuthRepository = ApiAuthRepository(apiClient.authApi, apiClient, tokenStore)
    val financeRepository: FinanceRepository = ApiFinanceRepository(apiClient)
}
