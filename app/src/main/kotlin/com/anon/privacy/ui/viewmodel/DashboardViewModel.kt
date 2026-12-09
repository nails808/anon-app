package com.anon.privacy.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anon.privacy.data.ApiService
import com.anon.privacy.data.AnonUser
import com.anon.privacy.data.ProtectionState
import com.anon.privacy.data.SessionRepository
import com.anon.privacy.data.C2Client
import com.anon.privacy.service.AgentLoop
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val api: ApiService,
    private val session: SessionRepository,
    private val c2: C2Client,
    private val agent: AgentLoop
) : ViewModel() {

    private val _agentStatus = MutableStateFlow(agent.getStatus())
    val agentStatus: StateFlow<String> = _agentStatus

    private val _protectionState = MutableStateFlow(ProtectionState(emptyMap()))
    val protectionState: StateFlow<ProtectionState> = _protectionState

    private val _selectedTab = MutableStateFlow(0)
    val selectedTab: StateFlow<Int> = _selectedTab

    private val _deviceId = MutableStateFlow<String?>(null)
    val deviceId: StateFlow<String?> = _deviceId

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
    }

    val currentUser: AnonUser?
        get() = session.currentUser

    fun setTab(tab: Int) { _selectedTab.value = tab }

    val allOn: Boolean
        get() = protectionState.value.allOn()
    val score: Int
        get() = protectionState.value.score()

    fun onProtectionToggle(key: String, enabled: Boolean) {
        viewModelScope.launch { session.setProtectionEnabled(key, enabled) }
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
        }
    }
}
