package com.fintrack.app.data.remote

import com.google.gson.Gson
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertSame
import org.junit.Test
import retrofit2.Response
import java.io.IOException

class ApiErrorsTest {
    private val gson = Gson()

    @Test
    fun mapsUnauthorizedAndRateLimitedResponses() = runBlocking {
        assertSame(ApiFailure.SessionExpired, failureFor(401))
        assertSame(ApiFailure.RateLimited, failureFor(429))
    }

    @Test
    fun mapsServerAndNetworkErrors() = runBlocking {
        assertSame(ApiFailure.Server, failureFor(503))
        val networkFailure = runCatching {
            apiCall<String> { throw IOException("offline") }
        }.exceptionOrNull()
        assertSame(ApiFailure.Network, networkFailure)
    }

    private suspend fun failureFor(status: Int): Throwable? = runCatching {
        Response.error<String>(
            status,
            "{}".toResponseBody("application/json".toMediaType())
        ).requireBody(gson)
    }.exceptionOrNull()
}
