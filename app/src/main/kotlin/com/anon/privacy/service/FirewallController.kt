package com.anon.privacy.service

import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.core.content.ContextCompat
import com.anon.privacy.data.SessionRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Owns the firewall lifecycle and the counters shown by the UI. */
@Singleton
class FirewallController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val session: SessionRepository,
) {

    enum class Status { STOPPED, STARTING, RUNNING, PERMISSION_REQUIRED, ERROR }

    data class State(
        val enabled: Boolean = true,
        val status: Status = Status.STOPPED,
        val message: String? = null,
        val blocked: Long = 0,
        val allowed: Long = 0,
        val activeSince: Long? = null,
        val recentBlocked: List<String> = emptyList(),
    ) {
        val active: Boolean get() = status == Status.RUNNING
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        scope.launch {
            session.protectionStateFlow()
                .distinctUntilChanged()
                .collect { protection ->
                    val enabled = protection["firewall"]
                    _state.update { it.copy(enabled = enabled) }
                    if (enabled) start() else stop()
                }
        }
    }

    /** Starts only after Android's VPN consent has already been granted. */
    fun start() {
        val state = _state.value
        if (!state.enabled || state.status == Status.RUNNING || state.status == Status.STARTING) return

        if (VpnService.prepare(context) != null) {
            _state.update {
                it.copy(
                    status = Status.PERMISSION_REQUIRED,
                    message = "Android VPN permission is required to filter DNS traffic.",
                )
            }
            return
        }

        _state.update { it.copy(status = Status.STARTING, message = null) }
        val intent = Intent(context, DnsFirewallService::class.java)
            .setAction(DnsFirewallService.ACTION_START)
        try {
            ContextCompat.startForegroundService(context, intent)
        } catch (e: Exception) {
            onServiceError(e.message ?: "Could not start the firewall service")
        }
    }

    fun stop() {
        try {
            context.stopService(Intent(context, DnsFirewallService::class.java))
        } catch (_: Exception) {
            // The service may already have stopped.
        }
        _state.update {
            it.copy(status = Status.STOPPED, message = null, activeSince = null)
        }
    }

    /** Returns the system consent intent, or null when consent is already granted. */
    fun permissionIntent(): Intent? = VpnService.prepare(context)

    fun onPermissionResult(granted: Boolean) {
        if (granted) {
            start()
        } else {
            _state.update {
                it.copy(
                    status = Status.PERMISSION_REQUIRED,
                    message = "VPN access was not granted. The firewall is not filtering traffic.",
                )
            }
        }
    }

    fun onServiceStarted() {
        _state.update {
            it.copy(
                status = Status.RUNNING,
                message = null,
                blocked = 0,
                allowed = 0,
                activeSince = System.currentTimeMillis(),
                recentBlocked = emptyList(),
            )
        }
    }

    fun onServiceStopped() {
        _state.update {
            if (it.status == Status.ERROR) it
            else it.copy(status = Status.STOPPED, activeSince = null)
        }
    }

    fun onServiceError(message: String) {
        _state.update { it.copy(status = Status.ERROR, message = message, activeSince = null) }
    }

    fun recordBlocked(host: String) {
        _state.update {
            it.copy(
                blocked = it.blocked + 1,
                recentBlocked = (listOf(host) + it.recentBlocked)
                    .distinct()
                    .take(MAX_RECENT_HOSTS),
            )
        }
    }

    fun recordAllowed() {
        _state.update { it.copy(allowed = it.allowed + 1) }
    }

    private companion object {
        const val MAX_RECENT_HOSTS = 25
    }
}
