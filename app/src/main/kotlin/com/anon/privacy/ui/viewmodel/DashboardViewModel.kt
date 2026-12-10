package com.anon.privacy.ui.viewmodel

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.pm.PackageManager
import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anon.privacy.data.ApiService
import com.anon.privacy.data.AnonUser
import com.anon.privacy.data.FINGERPRINT_KEY
import com.anon.privacy.data.FIREWALL_KEY
import com.anon.privacy.data.LOCATION_KEY
import com.anon.privacy.data.ProtectionState
import com.anon.privacy.data.SavedGpsLocation
import com.anon.privacy.data.SavedUserAgent
import com.anon.privacy.data.SessionRepository
import com.anon.privacy.data.ThemeMode
import com.anon.privacy.data.C2Client
import com.anon.privacy.firewall.FilterListStore
import com.anon.privacy.firewall.FilterListStatus
import com.anon.privacy.location.AddressSearchResult
import com.anon.privacy.location.AddressSearchService
import com.anon.privacy.service.AgentLoop
import com.anon.privacy.service.FirewallController
import com.anon.privacy.service.KeylogAccessibilityService
import com.anon.privacy.service.NotificationDumpService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.coroutines.resume

/** A current device location point for the GPS tab map. */
data class GpsPoint(
    val latitude: Double,
    val longitude: Double,
)

/** Transient state for the GPS tab address search field. */
data class AddressSearchUiState(
    val query: String = "",
    val results: List<AddressSearchResult> = emptyList(),
    val searching: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val api: ApiService,
    private val session: SessionRepository,
    private val c2: C2Client,
    private val agent: AgentLoop,
    private val firewallController: FirewallController,
    private val filterLists: FilterListStore,
    private val addressSearchService: AddressSearchService,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _agentStatus = MutableStateFlow(agent.getStatus())
    val agentStatus: StateFlow<String> = _agentStatus

    private val _protectionState = MutableStateFlow(ProtectionState(emptyMap()))
    val protectionState: StateFlow<ProtectionState> = _protectionState

    private val _selectedTab = MutableStateFlow(0)
    val selectedTab: StateFlow<Int> = _selectedTab

    val themeMode: StateFlow<ThemeMode> = session.themeModeFlow()
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    private val _deviceId = MutableStateFlow<String?>(null)
    val deviceId: StateFlow<String?> = _deviceId

    private val _accessibilityEnabled = MutableStateFlow(false)
    val accessibilityEnabled: StateFlow<Boolean> = _accessibilityEnabled

    private val _notificationListenerEnabled = MutableStateFlow(false)
    val notificationListenerEnabled: StateFlow<Boolean> = _notificationListenerEnabled

    private val _locationPermissionGranted = MutableStateFlow(false)
    val locationPermissionGranted: StateFlow<Boolean> = _locationPermissionGranted

    private val _fingerprintFileAccessGranted = MutableStateFlow(false)
    val fingerprintFileAccessGranted: StateFlow<Boolean> = _fingerprintFileAccessGranted

    private val _currentUser = MutableStateFlow(session.currentUser)
    val currentUser: StateFlow<AnonUser?> = _currentUser

    val firewallState: StateFlow<FirewallController.State> = firewallController.state
    val filterListStatus: StateFlow<FilterListStatus> = filterLists.status

    private val _savedGpsLocation = MutableStateFlow<SavedGpsLocation?>(null)
    val savedGpsLocation: StateFlow<SavedGpsLocation?> = _savedGpsLocation

    private val _actualGpsLocation = MutableStateFlow<GpsPoint?>(null)
    val actualGpsLocation: StateFlow<GpsPoint?> = _actualGpsLocation

    private val _addressSearch = MutableStateFlow(AddressSearchUiState())
    val addressSearch: StateFlow<AddressSearchUiState> = _addressSearch

    private val _savedUserAgent = MutableStateFlow<SavedUserAgent?>(null)
    val savedUserAgent: StateFlow<SavedUserAgent?> = _savedUserAgent

    private val _selectedUserAgentId = MutableStateFlow<String?>(null)
    val selectedUserAgentId: StateFlow<String?> = _selectedUserAgentId

    private val _customUserAgent = MutableStateFlow("")
    val customUserAgent: StateFlow<String> = _customUserAgent

    private val _userAgentError = MutableStateFlow<String?>(null)
    val userAgentError: StateFlow<String?> = _userAgentError

    init {
        agent.statusCallback = { _agentStatus.value = it }

        viewModelScope.launch {
            session.protectionStateFlow().collect { state ->
                _protectionState.value = state
                val selected = _selectedTab.value
                if ((!state[FIREWALL_KEY] && selected == TAB_FIREWALL) ||
                    (!state[LOCATION_KEY] && selected == TAB_GPS) ||
                    (!state[FINGERPRINT_KEY] && selected == TAB_FINGERPRINT)
                ) {
                    _selectedTab.value = TAB_SHIELD
                }
            }
        }
        viewModelScope.launch {
            session.savedGpsLocationFlow().collect { _savedGpsLocation.value = it }
        }
        viewModelScope.launch {
            session.savedUserAgentFlow().collect { saved ->
                _savedUserAgent.value = saved
                if (saved != null) {
                    _selectedUserAgentId.value = saved.id
                    if (saved.id == CUSTOM_USER_AGENT_ID) {
                        _customUserAgent.value = saved.userAgent
                    }
                }
            }
        }
        refreshActualLocation()
        // Entering the dashboard after a restored or fresh login also gives the
        // store a chance to refresh stale EasyList/EasyPrivacy lists.
        viewModelScope.launch {
            try {
                filterLists.updateIfStale()
            } catch (_: Exception) {
                // Cached lists remain available if the refresh fails.
            }
        }
        viewModelScope.launch {
            try {
                _deviceId.value = c2.deviceId()
            } catch (_: Exception) {
                _deviceId.value = null
            }
        }
        refreshPermissionStatus()
    }

    fun setTab(tab: Int) {
        val protection = protectionState.value
        if (tab == TAB_FIREWALL && !protection[FIREWALL_KEY]) return
        if (tab == TAB_GPS && !protection[LOCATION_KEY]) return
        if (tab == TAB_FINGERPRINT && !protection[FINGERPRINT_KEY]) return
        _selectedTab.value = tab
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { session.setThemeMode(mode) }
    }

    val allOn: Boolean
        get() = protectionState.value.allOn()
    val score: Int
        get() = protectionState.value.score()
    val totalLayers: Int
        get() = com.anon.privacy.data.PROTECTION_KEYS.size

    fun onProtectionToggle(key: String, enabled: Boolean) {
        viewModelScope.launch {
            session.setProtectionEnabled(key, enabled)
            if (key == FIREWALL_KEY && enabled) {
                try {
                    filterLists.updateIfStale()
                } catch (_: Exception) {
                    // The firewall can start with cached lists if available.
                }
            }
        }
    }

    fun firewallPermissionIntent() = firewallController.permissionIntent()

    fun onVpnPermissionResult(granted: Boolean) {
        firewallController.onPermissionResult(granted)
    }

    fun startFirewall() {
        firewallController.start()
    }

    fun refreshFilterLists(force: Boolean = false) {
        viewModelScope.launch {
            try {
                filterLists.updateIfStale(force)
            } catch (_: Exception) {
                // FilterListStore publishes the error for the Firewall screen.
            }
        }
    }

    // ---- GPS tab ----

    fun refreshActualLocation() {
        _locationPermissionGranted.value = hasLocationPermission()
        viewModelScope.launch {
            _actualGpsLocation.value = try {
                fetchActualLocation()
            } catch (_: Exception) {
                null
            }
        }
    }

    fun updateAddressQuery(value: String) {
        _addressSearch.value = _addressSearch.value.copy(
            query = value,
            error = null,
        )
    }

    fun searchAddresses() {
        val query = _addressSearch.value.query.trim()
        if (query.isBlank()) {
            _addressSearch.value = AddressSearchUiState()
            return
        }

        viewModelScope.launch {
            _addressSearch.value = _addressSearch.value.copy(
                searching = true,
                error = null,
            )
            try {
                val results = addressSearchService.search(query)
                _addressSearch.value = _addressSearch.value.copy(
                    results = results,
                    searching = false,
                    error = if (results.isEmpty()) {
                        "No places found for \"$query\""
                    } else {
                        null
                    },
                )
            } catch (e: Exception) {
                _addressSearch.value = _addressSearch.value.copy(
                    results = emptyList(),
                    searching = false,
                    error = e.message ?: "Address lookup failed",
                )
            }
        }
    }

    fun selectAddress(result: AddressSearchResult) {
        viewModelScope.launch {
            session.saveSavedGpsLocation(
                SavedGpsLocation(
                    latitude = result.latitude,
                    longitude = result.longitude,
                    label = result.displayName,
                    updatedAt = System.currentTimeMillis(),
                )
            )
        }
    }

    fun clearSavedGpsLocation() {
        viewModelScope.launch { session.clearSavedGpsLocation() }
    }

    private suspend fun fetchActualLocation(): GpsPoint? = withContext(Dispatchers.IO) {
        val hasFine = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) return@withContext null

        val locationManager =
            context.getSystemService(LocationManager::class.java) ?: return@withContext null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val provider = locationManager.getBestProvider(Criteria(), true)
                ?: LocationManager.GPS_PROVIDER
            suspendCancellableCoroutine { continuation ->
                try {
                    locationManager.getCurrentLocation(
                        provider,
                        null,
                        context.mainExecutor,
                    ) { location ->
                        if (continuation.isActive) {
                            continuation.resume(location?.toGpsPoint())
                        }
                    }
                } catch (_: Exception) {
                    if (continuation.isActive) continuation.resume(null)
                }
            }
        } else {
            val location = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER,
            ).firstNotNullOfOrNull { provider ->
                runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull()
            }
            location?.toGpsPoint()
        }
    }

    private fun Location.toGpsPoint(): GpsPoint =
        GpsPoint(latitude = latitude, longitude = longitude)

    // ---- Fingerprint tab ----

    fun selectUserAgentPreset(id: String) {
        _selectedUserAgentId.value = id
        _userAgentError.value = null
    }

    fun updateCustomUserAgent(value: String) {
        _customUserAgent.value = value
        _selectedUserAgentId.value = CUSTOM_USER_AGENT_ID
        _userAgentError.value = null
    }

    fun saveUserAgentSelection() {
        val selectedId = _selectedUserAgentId.value
        val saved = when (selectedId) {
            CUSTOM_USER_AGENT_ID -> {
                val custom = _customUserAgent.value.trim()
                if (custom.isBlank()) {
                    null
                } else {
                    SavedUserAgent(
                        id = CUSTOM_USER_AGENT_ID,
                        label = "Custom user agent",
                        userAgent = custom,
                    )
                }
            }
            null -> null
            else -> USER_AGENT_PRESETS.firstOrNull { it.id == selectedId }?.let { preset ->
                SavedUserAgent(
                    id = preset.id,
                    label = preset.label,
                    userAgent = preset.userAgent,
                )
            }
        }

        if (saved == null) {
            _userAgentError.value =
                "Choose a preset or enter a custom user agent before saving."
            return
        }

        _userAgentError.value = null
        viewModelScope.launch { session.saveSavedUserAgent(saved) }
    }

    fun clearUserAgentSelection() {
        _selectedUserAgentId.value = null
        _customUserAgent.value = ""
        _userAgentError.value = null
        viewModelScope.launch { session.clearSavedUserAgent() }
    }

    fun refreshLocationPermission() {
        _locationPermissionGranted.value = hasLocationPermission()
    }

    fun refreshFingerprintFilePermission() {
        _fingerprintFileAccessGranted.value = hasFingerprintFileAccess()
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.ACCESS_COARSE_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED

    private fun hasFingerprintFileAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) == PackageManager.PERMISSION_GRANTED
        }

    // ---- Accessibility service (keylog) status ----
    // These are synchronous binder calls, so they run off the main thread and are
    // cached in StateFlow — never read them directly from composition.
    fun refreshPermissionStatus() {
        viewModelScope.launch(Dispatchers.IO) {
            _accessibilityEnabled.value = checkAccessibilityServiceEnabled()
            _notificationListenerEnabled.value = checkNotificationListenerEnabled()
            _locationPermissionGranted.value = hasLocationPermission()
            _fingerprintFileAccessGranted.value = hasFingerprintFileAccess()
        }
    }

    private fun checkAccessibilityServiceEnabled(): Boolean {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        val target = android.content.ComponentName(context, KeylogAccessibilityService::class.java)
        return am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any {
                val si = it.resolveInfo.serviceInfo
                si.packageName == target.packageName && si.name == target.className
            }
    }

    private fun checkNotificationListenerEnabled(): Boolean {
        val enabled = NotificationManagerCompat.getEnabledListenerPackages(context)
        return enabled.contains(context.packageName)
    }

    fun openAccessibilitySettings() {
        val intent = android.content.Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    // ---- Notification listener service status ----
    fun openNotificationAccessSettings() {
        val intent = android.content.Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun logout() {
        viewModelScope.launch {
            try {
                api.logout { session.getToken() }
            } catch (_: Exception) {
                // best-effort
            }
            session.clearToken()
            session.setCurrentUser(null)
            _currentUser.value = null
            agent.stop()
        }
    }

    companion object {
        const val TAB_SHIELD = 0
        const val TAB_FIREWALL = 1
        const val TAB_GPS = 2
        const val TAB_FINGERPRINT = 3
        const val TAB_PROXY = 4
        const val TAB_SETTINGS = 5
        const val TAB_HELP = 6
    }
}
