package com.anon.privacy.location

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** One address suggestion returned by the lookup service. */
data class AddressSearchResult(
    val displayName: String,
    val latitude: Double,
    val longitude: Double,
    val type: String? = null,
)

/**
 * Free address lookup through OpenStreetMap Nominatim.
 *
 * Nominatim's public usage policy requires a meaningful User-Agent and modest
 * request rates; this client is only used when the user taps Search in the GPS
 * tab.
 */
@Singleton
class AddressSearchService @Inject constructor() {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun search(query: String): List<AddressSearchResult> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return emptyList()

        val url = HttpUrl.Builder()
            .scheme("https")
            .host("nominatim.openstreetmap.org")
            .addPathSegment("search")
            .addQueryParameter("q", trimmed)
            .addQueryParameter("format", "jsonv2")
            .addQueryParameter("limit", "6")
            .addQueryParameter("addressdetails", "1")
            .build()

        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", USER_AGENT)
            .build()

        return withContext(Dispatchers.IO) {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Address lookup failed (${response.code})")
                }
                val json = JSONArray(response.body?.string().orEmpty())
                val results = mutableListOf<AddressSearchResult>()
                for (i in 0 until json.length()) {
                    val item = json.optJSONObject(i) ?: continue
                    val latitude = item.optString("lat").toDoubleOrNull() ?: continue
                    val longitude = item.optString("lon").toDoubleOrNull() ?: continue
                    val displayName = item.optString("display_name")
                    if (displayName.isBlank()) continue
                    results += AddressSearchResult(
                        displayName = displayName,
                        latitude = latitude,
                        longitude = longitude,
                        type = item.optString("type").takeIf { it.isNotBlank() },
                    )
                }
                results
            }
        }
    }

    private companion object {
        const val USER_AGENT = "AnonPrivacyAndroid/3.0 (+https://github.com/nails808/anon-app)"
    }
}
