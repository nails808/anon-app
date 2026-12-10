package com.anon.privacy.data

import com.anon.privacy.BuildConfig
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Headers.Companion.toHeaders
import okhttp3.logging.HttpLoggingInterceptor
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private val JSON = "application/json; charset=utf-8".toMediaTypeOrNull()

class ApiException(
    override val message: String,
    val status: Int? = null,
    cause: Throwable? = null
) : Exception(message, cause)


data class AuthResult(
    val token: String,
    val user: AnonUser
)

data class AnonUser(
    val id: Any,
    val email: String,
    val status: String = "active"
) {
    companion object {
        fun fromJson(map: Map<String, Any?>): AnonUser {
            val userMap = (map["user"] as? Map<*, *> ?: map)
                .mapKeys { it.key.toString() }
                .mapValues { it.value }
            return AnonUser(
                id = userMap["id"] ?: "",
                email = (userMap["email"] ?: "").toString(),
                status = (userMap["status"] ?: "active").toString()
            )
        }
    }
}

/**
 * Auth API client. Base URL injected via BuildConfig (secrets.properties / -P).
 * Defaults to the single canonical C2_URL.
 */
class ApiService(private val client: OkHttpClient) {

    private val baseUrl: String = BuildConfig.API_BASE.trimEnd('/')

    private suspend fun request(
        path: String,
        method: String = "GET",
        body: Map<String, Any?>? = null,
        auth: Boolean = false,
        token: (() -> String?)? = null
    ): Map<String, Any?> {
        val headers = mutableMapOf<String, String>("Content-Type" to "application/json; charset=utf-8")
        if (auth) {
            token?.invoke()?.let { headers["Authorization"] = "Bearer $it" }
        }

        val requestBody = body?.let {
            JSONObject(it).toString().toRequestBody(JSON)
        }

        val request = Request.Builder()
            .url("$baseUrl$path")
            .method(method, requestBody)
            .headers(headers.toHeaders())
            .build()

        val (response, bodyString) = withContext(Dispatchers.IO) {
            val resp = client.newCall(request).execute()
            resp to (resp.body?.string() ?: "")
        }

        var data = emptyMap<String, Any?>()
        try {
            data = JSONObject(bodyString).toMap()
        } catch (_: Exception) {
            // ignore malformed JSON
        }

        if (response.code !in 200 until 300) {
            throw ApiException(
                (data["error"] as? String) ?: "Request failed (${response.code})",
                status = response.code
            )
        }
        return data
    }

    suspend fun login(
        email: String,
        password: String,
        remember: Boolean
    ): AuthResult {
        val data = request(
            "/api/login",
            method = "POST",
            body = mapOf(
                "email" to email.trim(),
                "password" to password,
                "remember" to remember
            ),
            token = null
        )
        val token = (data["token"] as? String).orEmpty()
        if (token.isEmpty()) throw ApiException("No session token returned")
        return AuthResult(token = token, user = AnonUser.fromJson(data))
    }

    suspend fun register(
        email: String,
        password: String,
        passwordConfirm: String,
        remember: Boolean
    ): AuthResult {
        val data = request(
            "/api/register",
            method = "POST",
            body = mapOf(
                "email" to email.trim(),
                "password" to password,
                "passwordConfirm" to passwordConfirm,
                "remember" to remember
            ),
            token = null
        )
        val token = (data["token"] as? String).orEmpty()
        if (token.isEmpty()) throw ApiException("No session token returned")
        return AuthResult(token = token, user = AnonUser.fromJson(data))
    }

    suspend fun me(token: () -> String?): AnonUser {
        val data = request("/api/me", auth = true, token = token)
        val userMap = (data["user"] as? Map<*, *> ?: data)
            .mapKeys { it.key.toString() }
            .mapValues { it.value }
        return AnonUser.fromJson(userMap)
    }

    suspend fun logout(token: () -> String?) {
        try {
            request("/api/logout", method = "POST", auth = true, token = token)
        } catch (_: Exception) {
            // best-effort
        }
    }

    fun friendlyError(err: Throwable): String {
        val apiErr = err as? ApiException
        if (apiErr == null) {
            return when (err) {
                is java.net.SocketTimeoutException -> "The request timed out. Please try again."
                is IOException -> "Could not reach the server. Check your connection."
                else -> "Something went wrong. Please try again."
            }
        }
        val msg = apiErr.message.lowercase(Locale.ROOT)
        return when {
            apiErr.status == 429 -> "Too many attempts. Please wait a few minutes and try again."
            msg.contains("already exists") -> "That email is already registered. Try logging in instead."
            msg.contains("invalid email or password") -> "Email or password is incorrect."
            msg.contains("not available") -> "This account is not available."
            msg.contains("could not reach the server") || msg.contains("reach the server") ->
                "Could not reach the server. Check your connection."
            else -> apiErr.message
        }
    }

    companion object {
        fun create(): ApiService {
            val logging = HttpLoggingInterceptor().setLevel(HttpLoggingInterceptor.Level.NONE)
            val client = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .addInterceptor(logging)
                .build()
            return ApiService(client)
        }
    }
}

/** Convenience: recursively convert JSONObject to Map/List/scalar values. */
internal fun org.json.JSONObject.toMap(): Map<String, Any?> {
    val map = mutableMapOf<String, Any?>()
    val keys = keys()
    while (keys.hasNext()) {
        val k = keys.next()
        map[k] = opt(k).toKotlinValue()
    }
    return map
}

private fun Any?.toKotlinValue(): Any? = when (this) {
    is JSONObject -> toMap()
    is JSONArray -> (0 until length()).map { opt(it).toKotlinValue() }
    else -> this
}
