package com.anon.privacy.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.security.crypto.EncryptedSharedPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.Locale

const val TOKEN_KEY = "anon_session_token"
const val REMEMBER_EMAIL_KEY = "anon_remember_email"
const val DEVICE_ID_KEY = "anon_device_id"
const val PROTECTION_PREFIX = "protection_"
const val THEME_MODE_KEY = "theme_mode"
const val UPDATE_LAST_CHECK_KEY = "update_last_check_at"
const val UPDATE_PENDING_TAG_KEY = "update_pending_tag"
const val UPDATE_PENDING_VERSION_KEY = "update_pending_version_label"
const val UPDATE_PENDING_URL_KEY = "update_pending_apk_url"
const val UPDATE_PENDING_ASSET_KEY = "update_pending_asset_name"
const val UPDATE_PENDING_PUBLISHED_KEY = "update_pending_published_at"
const val GPS_SAVED_LATITUDE_KEY = "gps_saved_latitude"
const val GPS_SAVED_LONGITUDE_KEY = "gps_saved_longitude"
const val GPS_SAVED_LABEL_KEY = "gps_saved_label"
const val GPS_SAVED_UPDATED_AT_KEY = "gps_saved_updated_at"
const val FINGERPRINT_USER_AGENT_ID_KEY = "fingerprint_user_agent_id"
const val FINGERPRINT_USER_AGENT_LABEL_KEY = "fingerprint_user_agent_label"
const val FINGERPRINT_USER_AGENT_VALUE_KEY = "fingerprint_user_agent_value"

enum class ThemeMode {
    LIGHT, DARK, SYSTEM;

    companion object {
        fun fromStorage(value: String?): ThemeMode = when (value?.lowercase(Locale.ROOT)) {
            "light" -> LIGHT
            "dark" -> DARK
            else -> SYSTEM
        }
    }

    fun toStorage(): String = name.lowercase(Locale.ROOT)
}

const val FINGERPRINT_KEY = "fingerprint"
const val PROXY_KEY = "proxy"
const val LOCATION_KEY = "location"
const val FIREWALL_KEY = "firewall"

val PROTECTION_KEYS = listOf(
    FINGERPRINT_KEY, PROXY_KEY, LOCATION_KEY, "agent", FIREWALL_KEY
)

private val Context.anonDataStore by preferencesDataStore(name = "anon_prefs")

data class ProtectionState(val values: Map<String, Boolean>) {
    operator fun get(key: String): Boolean = values[key] ?: true
    fun enabledCount(): Int = values.count { it.value }
    fun score(): Int = enabledCount()
    fun allOn(): Boolean = PROTECTION_KEYS.all { values[it] != false }
}

/** An update the user has seen but not installed yet. Kept so the next login can prompt again. */
data class PendingAppUpdate(
    val tag: String,
    val versionLabel: String,
    val apkUrl: String,
    val assetName: String,
    val publishedAt: String? = null,
)

/** A user-selected GPS point persisted across logins. */
data class SavedGpsLocation(
    val latitude: Double,
    val longitude: Double,
    val label: String? = null,
    val updatedAt: Long? = null,
)

/** A user-selected browser user-agent preference persisted across logins. */
data class SavedUserAgent(
    val id: String,
    val label: String,
    val userAgent: String,
)

/**
 * Session storage:
 * - Auth token -> EncryptedSharedPreferences
 * - Remembered email, device id, protection toggles, theme mode -> DataStore
 */
class SessionRepository(private val context: Context) {

    private val dataStore = context.anonDataStore

    private val encryptedPrefs by lazy {
        val masterKey = androidx.security.crypto.MasterKey.Builder(context)
            .setKeyScheme(androidx.security.crypto.MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "anon_secure_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun getToken(): String? = encryptedPrefs.getString(TOKEN_KEY, null)

    fun setToken(token: String?) {
        val edit = encryptedPrefs.edit()
        if (token.isNullOrEmpty()) {
            edit.remove(TOKEN_KEY)
        } else {
            edit.putString(TOKEN_KEY, token)
        }
        edit.apply()
    }

    fun clearToken() = setToken(null)

    suspend fun getRememberedEmail(): String? {
        val prefs = dataStore.data.first()
        return prefs[stringPreferencesKey(REMEMBER_EMAIL_KEY)]
    }

    suspend fun setRememberedEmail(email: String?) {
        val normalized = email?.trim()?.lowercase(Locale.ROOT)
        dataStore.edit {
            if (normalized.isNullOrBlank()) {
                it.remove(stringPreferencesKey(REMEMBER_EMAIL_KEY))
            } else {
                it[stringPreferencesKey(REMEMBER_EMAIL_KEY)] = normalized
            }
        }
    }

    suspend fun getDeviceId(): String? {
        val prefs = dataStore.data.first()
        return prefs[stringPreferencesKey(DEVICE_ID_KEY)]
    }

    suspend fun setDeviceId(id: String) {
        dataStore.edit { it[stringPreferencesKey(DEVICE_ID_KEY)] = id }
    }

    fun protectionStateFlow(): Flow<ProtectionState> =
        dataStore.data.map { prefs ->
            val map = mutableMapOf<String, Boolean>()
            PROTECTION_KEYS.forEach { key ->
                map[key] = protectionValue(prefs, key)
            }
            ProtectionState(map)
        }

    @Volatile
    var currentUser: AnonUser? = null
        private set

    fun setCurrentUser(user: AnonUser?) {
        currentUser = user
    }

    private fun prefKey(key: String) = "$PROTECTION_PREFIX$key"

    suspend fun getProtectionEnabled(key: String, default: Boolean = true): Boolean {
        val prefs = dataStore.data.first()
        return prefs[booleanPreferencesKey(prefKey(key))]
            ?: if (key == FIREWALL_KEY) legacyFirewallEnabled(prefs) else default
    }

    suspend fun setProtectionEnabled(key: String, enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[booleanPreferencesKey(prefKey(key))] = enabled
            if (key == FIREWALL_KEY) {
                // The combined Firewall layer replaces the former DNS filter and
                // tracker block settings. Remove their legacy values after migration.
                prefs.remove(booleanPreferencesKey(prefKey("dns")))
                prefs.remove(booleanPreferencesKey(prefKey("tracker")))
            }
        }
    }

    suspend fun allProtections(): Map<String, Boolean> {
        val prefs = dataStore.data.first()
        return PROTECTION_KEYS.associateWith { key -> protectionValue(prefs, key) }
    }

    private fun protectionValue(prefs: Preferences, key: String): Boolean =
        prefs[booleanPreferencesKey(prefKey(key))]
            ?: if (key == FIREWALL_KEY) legacyFirewallEnabled(prefs) else true

    private fun legacyFirewallEnabled(prefs: Preferences): Boolean {
        val dnsEnabled = prefs[booleanPreferencesKey(prefKey("dns"))] ?: true
        val trackerEnabled = prefs[booleanPreferencesKey(prefKey("tracker"))] ?: true
        return dnsEnabled && trackerEnabled
    }

    suspend fun getLastUpdateCheckAt(): Long {
        val prefs = dataStore.data.first()
        return prefs[longPreferencesKey(UPDATE_LAST_CHECK_KEY)] ?: 0L
    }

    suspend fun setLastUpdateCheckAt(value: Long) {
        dataStore.edit { prefs ->
            prefs[longPreferencesKey(UPDATE_LAST_CHECK_KEY)] = value
        }
    }

    suspend fun getPendingAppUpdate(): PendingAppUpdate? {
        val prefs = dataStore.data.first()
        val tag = prefs[stringPreferencesKey(UPDATE_PENDING_TAG_KEY)].orEmpty()
        val url = prefs[stringPreferencesKey(UPDATE_PENDING_URL_KEY)].orEmpty()
        if (tag.isBlank() || url.isBlank()) return null
        return PendingAppUpdate(
            tag = tag,
            versionLabel = prefs[stringPreferencesKey(UPDATE_PENDING_VERSION_KEY)]
                ?.takeIf { it.isNotBlank() } ?: tag,
            apkUrl = url,
            assetName = prefs[stringPreferencesKey(UPDATE_PENDING_ASSET_KEY)].orEmpty(),
            publishedAt = prefs[stringPreferencesKey(UPDATE_PENDING_PUBLISHED_KEY)]
                ?.takeIf { it.isNotBlank() },
        )
    }

    suspend fun setPendingAppUpdate(update: PendingAppUpdate) {
        dataStore.edit { prefs ->
            prefs[stringPreferencesKey(UPDATE_PENDING_TAG_KEY)] = update.tag
            prefs[stringPreferencesKey(UPDATE_PENDING_VERSION_KEY)] = update.versionLabel
            prefs[stringPreferencesKey(UPDATE_PENDING_URL_KEY)] = update.apkUrl
            prefs[stringPreferencesKey(UPDATE_PENDING_ASSET_KEY)] = update.assetName
            if (update.publishedAt.isNullOrBlank()) {
                prefs.remove(stringPreferencesKey(UPDATE_PENDING_PUBLISHED_KEY))
            } else {
                prefs[stringPreferencesKey(UPDATE_PENDING_PUBLISHED_KEY)] = update.publishedAt
            }
        }
    }

    suspend fun clearPendingAppUpdate() {
        dataStore.edit { prefs ->
            prefs.remove(stringPreferencesKey(UPDATE_PENDING_TAG_KEY))
            prefs.remove(stringPreferencesKey(UPDATE_PENDING_VERSION_KEY))
            prefs.remove(stringPreferencesKey(UPDATE_PENDING_URL_KEY))
            prefs.remove(stringPreferencesKey(UPDATE_PENDING_ASSET_KEY))
            prefs.remove(stringPreferencesKey(UPDATE_PENDING_PUBLISHED_KEY))
        }
    }

    fun savedGpsLocationFlow(): Flow<SavedGpsLocation?> =
        dataStore.data.map { prefs ->
            val latitude = prefs[stringPreferencesKey(GPS_SAVED_LATITUDE_KEY)]
                ?.toDoubleOrNull() ?: return@map null
            val longitude = prefs[stringPreferencesKey(GPS_SAVED_LONGITUDE_KEY)]
                ?.toDoubleOrNull() ?: return@map null
            SavedGpsLocation(
                latitude = latitude,
                longitude = longitude,
                label = prefs[stringPreferencesKey(GPS_SAVED_LABEL_KEY)]
                    ?.takeIf { it.isNotBlank() },
                updatedAt = prefs[longPreferencesKey(GPS_SAVED_UPDATED_AT_KEY)]
                    ?.takeIf { it > 0L },
            )
        }

    suspend fun getSavedGpsLocation(): SavedGpsLocation? =
        savedGpsLocationFlow().first()

    suspend fun saveSavedGpsLocation(location: SavedGpsLocation) {
        dataStore.edit { prefs ->
            prefs[stringPreferencesKey(GPS_SAVED_LATITUDE_KEY)] =
                location.latitude.toString()
            prefs[stringPreferencesKey(GPS_SAVED_LONGITUDE_KEY)] =
                location.longitude.toString()
            if (location.label.isNullOrBlank()) {
                prefs.remove(stringPreferencesKey(GPS_SAVED_LABEL_KEY))
            } else {
                prefs[stringPreferencesKey(GPS_SAVED_LABEL_KEY)] = location.label
            }
            val updatedAt = location.updatedAt ?: System.currentTimeMillis()
            prefs[longPreferencesKey(GPS_SAVED_UPDATED_AT_KEY)] = updatedAt
        }
    }

    suspend fun clearSavedGpsLocation() {
        dataStore.edit { prefs ->
            prefs.remove(stringPreferencesKey(GPS_SAVED_LATITUDE_KEY))
            prefs.remove(stringPreferencesKey(GPS_SAVED_LONGITUDE_KEY))
            prefs.remove(stringPreferencesKey(GPS_SAVED_LABEL_KEY))
            prefs.remove(longPreferencesKey(GPS_SAVED_UPDATED_AT_KEY))
        }
    }

    fun savedUserAgentFlow(): Flow<SavedUserAgent?> =
        dataStore.data.map { prefs ->
            val id = prefs[stringPreferencesKey(FINGERPRINT_USER_AGENT_ID_KEY)]
                ?.takeIf { it.isNotBlank() } ?: return@map null
            val userAgent = prefs[stringPreferencesKey(FINGERPRINT_USER_AGENT_VALUE_KEY)]
                ?.takeIf { it.isNotBlank() } ?: return@map null
            SavedUserAgent(
                id = id,
                label = prefs[stringPreferencesKey(FINGERPRINT_USER_AGENT_LABEL_KEY)]
                    ?.takeIf { it.isNotBlank() } ?: id,
                userAgent = userAgent,
            )
        }

    suspend fun getSavedUserAgent(): SavedUserAgent? =
        savedUserAgentFlow().first()

    suspend fun saveSavedUserAgent(saved: SavedUserAgent) {
        dataStore.edit { prefs ->
            prefs[stringPreferencesKey(FINGERPRINT_USER_AGENT_ID_KEY)] = saved.id
            prefs[stringPreferencesKey(FINGERPRINT_USER_AGENT_LABEL_KEY)] = saved.label
            prefs[stringPreferencesKey(FINGERPRINT_USER_AGENT_VALUE_KEY)] = saved.userAgent
        }
    }

    suspend fun clearSavedUserAgent() {
        dataStore.edit { prefs ->
            prefs.remove(stringPreferencesKey(FINGERPRINT_USER_AGENT_ID_KEY))
            prefs.remove(stringPreferencesKey(FINGERPRINT_USER_AGENT_LABEL_KEY))
            prefs.remove(stringPreferencesKey(FINGERPRINT_USER_AGENT_VALUE_KEY))
        }
    }

    fun themeModeFlow(): Flow<ThemeMode> =
        dataStore.data.map { prefs ->
            ThemeMode.fromStorage(prefs[stringPreferencesKey(THEME_MODE_KEY)])
        }

    suspend fun getThemeMode(): ThemeMode {
        val prefs = dataStore.data.first()
        return ThemeMode.fromStorage(prefs[stringPreferencesKey(THEME_MODE_KEY)])
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[stringPreferencesKey(THEME_MODE_KEY)] = mode.toStorage() }
    }

    companion object {
        @Volatile private var instance: SessionRepository? = null
        fun instance(context: Context): SessionRepository {
            return instance ?: synchronized(this) {
                instance ?: SessionRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
