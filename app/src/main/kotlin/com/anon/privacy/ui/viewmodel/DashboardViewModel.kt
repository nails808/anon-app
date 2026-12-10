package com.anon.privacy.ui.viewmodel

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anon.privacy.data.ApiService
import com.anon.privacy.data.AnonUser
import com.anon.privacy.data.FIREWALL_KEY
import com.anon.privacy.data.ProtectionState
import com.anon.privacy.data.SessionRepository
import com.anon.privacy.data.ThemeMode
import com.anon.privacy.data.C2Client
import com.anon.privacy.firewall.FilterListStore
import com.anon.privacy.firewall.FilterListStatus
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
import javax.inject.Inject

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val api: ApiService,
    private val session: SessionRepository,
    private val c2: C2Client,
    private val agent: AgentLoop,
    private val firewallController: FirewallController,
    private val filterLists: FilterListStore,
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

    private val _currentUser = MutableStateFlow(session.currentUser)
    val currentUser: StateFlow<AnonUser?> = _currentUser

    val firewallState: StateFlow<FirewallController.State> = firewallController.state
    val filterListStatus: StateFlow<FilterListStatus> = filterLists.status

    init {
        agent.statusCallback = { _agentStatus.value = it }

        viewModelScope.launch {
            session.protectionStateFlow().collect { state ->
                _protectionState.value = state
                if (!state[FIREWALL_KEY] && _selectedTab.value == TAB_FIREWALL) {
                    _selectedTab.value = TAB_SHIELD
                }
            }
        }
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
        if (tab == TAB_FIREWALL && !protectionState.value[FIREWALL_KEY]) return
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

    // ---- Accessibility service (keylog) status ----
    // These are synchronous binder calls, so they run off the main thread and are
    // cached in StateFlow — never read them directly from composition.
    fun refreshPermissionStatus() {
        viewModelScope.launch(Dispatchers.IO) {
            _accessibilityEnabled.value = checkAccessibilityServiceEnabled()
            _notificationListenerEnabled.value = checkNotificationListenerEnabled()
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
        const val TAB_SETTINGS = 2
    }
}
