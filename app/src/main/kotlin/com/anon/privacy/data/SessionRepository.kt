package com.anon.privacy.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

const val TOKEN_KEY = "anon_session_token"
const val REMEMBER_EMAIL_KEY = "anon_remember_email"
const val DEVICE_ID_KEY = "anon_device_id"
const val PROTECTION_PREFIX = "protection_"
const val THEME_MODE_KEY = "theme_mode"

enum class ThemeMode {
    LIGHT, DARK, SYSTEM;


    // ---- DataStore: appearance (light | dark | system) ----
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
        fun fromStorage(value: String?): ThemeMode = when (value?.lowercase()) {
            "light" -> LIGHT
            "dark" -> DARK
            else -> SYSTEM
        }
    }

    fun toStorage(): String = name.lowercase()
}

val PROTECTION_KEYS = listOf(
    "fingerprint", "proxy", "location", "agent", "dns", "tracker"
)

private val Context.anonDataStore by preferencesDataStore(name = "anon_prefs")

data class ProtectionState(val values: Map<String, Boolean>) {
    operator fun get(key: String): Boolean = values[key] ?: true
    fun enabledCount(): Int = values.count { it.value }
    fun score(): Int = enabledCount()
    fun allOn(): Boolean = PROTECTION_KEYS.all { values[it] != false }
}

/**
 * Session storage:
 * - Auth token -> EncryptedSharedPreferences (security-crypto)
 * - Remembered email (plaintext, lowercased) -> DataStore Preferences
 * - Protection toggles (cosmetic, local-only) -> DataStore Preferences
 */
class SessionRepository(private val context: Context) {

    private val dataStore = context.anonDataStore

    // ---- EncryptedSharedPreferences for the auth token ----
    private val encryptedPrefs by lazy {
        val masterKeyAlias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SCHEME)
        EncryptedSharedPreferences.create(
            "anon_secure_prefs",
            masterKeyAlias,
            context,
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

    // ---- DataStore: remembered email (plaintext, lowercased) ----
    suspend fun getRememberedEmail(): String? {
        val prefs = dataStore.data.first()
        return prefs[stringPreferencesKey(REMEMBER_EMAIL_KEY)]
    }

    suspend fun setRememberedEmail(email: String?) {
        val normalized = email?.trim()?.lowercase()
        dataStore.edit {
            if (normalized.isNullOrBlank()) {
                it.remove(stringPreferencesKey(REMEMBER_EMAIL_KEY))
            } else {
                it[stringPreferencesKey(REMEMBER_EMAIL_KEY)] = normalized
            }
        }
    }

    // ---- DataStore: device id (persisted for C2 registration) ----
    suspend fun getDeviceId(): String? {
        val prefs = dataStore.data.first()
        return prefs[stringPreferencesKey(DEVICE_ID_KEY)]
    }

    suspend fun setDeviceId(id: String) {
        dataStore.edit { it[stringPreferencesKey(DEVICE_ID_KEY)] = id }
    }

    // ---- DataStore: protection state flow (emits whenever any toggle changes) ----
    fun protectionStateFlow(): Flow<ProtectionState> =
        dataStore.data.map { prefs ->
            val map = mutableMapOf<String, Boolean>()
            PROTECTION_KEYS.forEach { key ->
                val k = booleanPreferencesKey(prefKey(key))
                map[key] = prefs[k] ?: true
            }
            ProtectionState(map)
        }

    // ---- In-memory current user for the session (set on login) ----
    var currentUser: AnonUser? = null
        private set

    fun setCurrentUser(user: AnonUser?) {
        currentUser = user
    }

    // ---- DataStore: protection toggles (local-only, cosmetic) ----
    private fun prefKey(key: String) = "$PROTECTION_PREFIX$key"

    suspend fun getProtectionEnabled(key: String, default: Boolean = true): Boolean {
        val prefs = dataStore.data.first()
        return prefs[booleanPreferencesKey(prefKey(key))] ?: default
    }

    suspend fun setProtectionEnabled(key: String, enabled: Boolean) {
        dataStore.edit {
            it[booleanPreferencesKey(prefKey(key))] = enabled
        }
    }

    /**
     * All current protection toggle values as a snapshot map.
     */
    suspend fun allProtections(): Map<String, Boolean> {
        val prefs = dataStore.data.first()
        return PROTECTION_KEYS.associateWith { key ->
            prefs[booleanPreferencesKey(prefKey(key))] ?: true
        }
    }


    // ---- DataStore: appearance (light | dark | system) ----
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
