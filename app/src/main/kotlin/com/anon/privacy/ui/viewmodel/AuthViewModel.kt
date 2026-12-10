package com.anon.privacy.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anon.privacy.data.ApiService
import com.anon.privacy.data.AnonUser
import com.anon.privacy.data.SessionRepository
import com.anon.privacy.firewall.FilterListStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val api: ApiService,
    private val session: SessionRepository,
    private val filterLists: FilterListStore
) : ViewModel() {

    var loginMode by mutableStateOf(true)
        private set

    var email by mutableStateOf("")
        private set
    var password by mutableStateOf("")
        private set
    var confirmPassword by mutableStateOf("")
        private set
    var showPassword by mutableStateOf(false)
        private set
    var showConfirm by mutableStateOf(false)
        private set
    var remember by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    var fieldErrors by mutableStateOf(emptyMap<String, String?>())
        private set

    init {
        viewModelScope.launch {
            session.getRememberedEmail()?.let { remembered ->
                if (remembered.isNotEmpty()) {
                    email = remembered
                    remember = true
                }
            }
        }
    }

    fun updateLoginMode(mode: Boolean) {
        loginMode = mode
        error = null
        fieldErrors = emptyMap()
    }

    fun updateEmail(value: String) {
        email = value
        clearErrorFor("email")
    }

    fun updatePassword(value: String) {
        password = value
        clearErrorFor("password")
    }

    fun updateConfirmPassword(value: String) {
        confirmPassword = value
        clearErrorFor("confirm")
    }

    fun toggleShowPassword() {
        showPassword = !showPassword
    }

    fun toggleShowConfirm() {
        showConfirm = !showConfirm
    }

    fun updateRemember(value: Boolean) {
        remember = value
    }

    private fun clearErrorFor(field: String) {
        fieldErrors = fieldErrors.toMutableMap().apply { remove(field) }
    }

    fun validate(): Boolean {
        val errors = mutableMapOf<String, String?>()
        val e = email.trim()
        if (e.isEmpty()) errors["email"] = "Email is required"
        else if (!Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$").matches(e)) {
            errors["email"] = "Enter a valid email address"
        }
        if (password.isEmpty()) errors["password"] = "Password is required"
        else if (!loginMode && password.length < 8) {
            errors["password"] = "Use at least 8 characters"
        }
        if (!loginMode) {
            if (confirmPassword.isEmpty()) errors["confirm"] = "Confirm your password"
            else if (confirmPassword != password) errors["confirm"] = "Passwords do not match"
        }
        fieldErrors = errors
        return errors.isEmpty()
    }

    fun submit(onAuthenticated: (AnonUser) -> Unit) {
        error = null
        if (!validate()) return
        busy = true
        viewModelScope.launch {
            try {
                val result = if (loginMode) {
                    api.login(email.trim(), password, remember)
                } else {
                    api.register(email.trim(), password, confirmPassword, remember)
                }
                session.setToken(result.token)
                if (remember) {
                    session.setRememberedEmail(email.trim())
                } else {
                    session.setRememberedEmail(null)
                }
                session.setCurrentUser(result.user)
                // Refresh the firewall's network filter lists after every
                // successful sign-in using conditional requests, and never
                // block entry to the dashboard if the update fails.
                filterLists.refreshInBackground(force = true)
                onAuthenticated(result.user)
            } catch (e: Exception) {
                error = api.friendlyError(e)
            } finally {
                busy = false
            }
        }
    }
}
