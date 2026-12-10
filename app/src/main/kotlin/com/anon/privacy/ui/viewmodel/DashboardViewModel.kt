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
import com.anon.privacy.data.ProtectionState
import com.anon.privacy.data.SessionRepository
import com.anon.privacy.data.ThemeMode
import com.anon.privacy.data.C2Client
import com.anon.privacy.service.AgentLoop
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

    init {
        agent.statusCallback = { _agentStatus.value = it }

        viewModelScope.launch {
            session.protectionStateFlow().collect { _protectionState.value = it }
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

    fun setTab(tab: Int) { _selectedTab.value = tab }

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
        viewModelScope.launch { session.setProtectionEnabled(key, enabled) }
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
}
