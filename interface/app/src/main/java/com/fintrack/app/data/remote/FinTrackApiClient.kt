package com.fintrack.app.data.remote

import com.fintrack.app.BuildConfig
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

class FinTrackApiClient(
    val tokenStore: SessionTokenStore,
    gson: Gson = GsonBuilder().create()
) {
    private val okHttp = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .addInterceptor(Interceptor { chain ->
            val original = chain.request()
            val isAuthEntryPoint = original.url.encodedPath.endsWith("/auth/login") ||
                original.url.encodedPath.endsWith("/auth/register")
            val token = if (isAuthEntryPoint) null else tokenStore.token()
            val request = original.newBuilder().apply {
                if (token != null) header("Authorization", "Bearer $token")
            }.build()
            val response = chain.proceed(request)
            if (response.code == 401 && !isAuthEntryPoint) tokenStore.clear()
            response
        })
        .build()

    private val retrofit = Retrofit.Builder()
        .baseUrl(BuildConfig.API_BASE_URL)
        .client(okHttp)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()

    val authApi: AuthApi = retrofit.create(AuthApi::class.java)
    val financeApi: FinanceApi = retrofit.create(FinanceApi::class.java)
    val gson: Gson = gson
}
