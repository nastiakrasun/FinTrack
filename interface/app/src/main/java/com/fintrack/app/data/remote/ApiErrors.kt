package com.fintrack.app.data.remote

import com.google.gson.Gson
import com.google.gson.JsonParseException
import retrofit2.Response
import java.io.IOException
import java.time.DateTimeException

sealed class ApiFailure(message: String, cause: Throwable? = null) : Exception(message, cause) {
    data object Network : ApiFailure("Немає зв’язку з сервером. Операцію не виконано.")
    data object SessionExpired : ApiFailure("Сеанс завершився. Увійдіть знову.")
    data object RateLimited : ApiFailure("Забагато запитів. Спробуйте пізніше.")
    data class Client(val status: Int, override val message: String) : ApiFailure(message)
    data object Server : ApiFailure("Помилка сервера. Спробуйте пізніше.")
}

private data class ApiErrorBody(val error: String? = null, val title: String? = null, val detail: String? = null)

suspend fun <T : Any> Response<T>.requireBody(gson: Gson): T {
    if (isSuccessful) return body() ?: throw ApiFailure.Server
    val parsed = runCatching { errorBody()?.string()?.let { gson.fromJson(it, ApiErrorBody::class.java) } }
        .getOrNull()
    val message = parsed?.error ?: parsed?.detail ?: parsed?.title ?: "Запит не виконано."
    throw when (code()) {
        401 -> ApiFailure.SessionExpired
        429 -> ApiFailure.RateLimited
        in 400..499 -> ApiFailure.Client(code(), message)
        else -> ApiFailure.Server
    }
}

suspend fun Response<Unit>.requireSuccess(gson: Gson) {
    if (isSuccessful) return
    val parsed = runCatching { errorBody()?.string()?.let { gson.fromJson(it, ApiErrorBody::class.java) } }
        .getOrNull()
    val message = parsed?.error ?: parsed?.detail ?: parsed?.title ?: "Запит не виконано."
    throw when (code()) {
        401 -> ApiFailure.SessionExpired
        429 -> ApiFailure.RateLimited
        in 400..499 -> ApiFailure.Client(code(), message)
        else -> ApiFailure.Server
    }
}

suspend fun <T : Any> apiCall(block: suspend () -> T): T = try {
    block()
} catch (failure: ApiFailure) {
    throw failure
} catch (failure: IOException) {
    throw ApiFailure.Network
} catch (failure: JsonParseException) {
    throw ApiFailure.Server
} catch (failure: DateTimeException) {
    throw ApiFailure.Server
} catch (failure: IllegalStateException) {
    throw ApiFailure.Server
}
