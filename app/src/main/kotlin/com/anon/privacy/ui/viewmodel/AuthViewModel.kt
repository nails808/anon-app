package com.anon.privacy.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anon.privacy.data.ApiException
import com.anon.privacy.data.ApiService
import com.anon.privacy.data.AnonUser
import com.anon.privacy.data.SessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val api: ApiService,
    private val session: SessionRepository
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

    private val _navigateToDashboard = androidx.lifecycle.MutableLiveData<AnonUser>()
    val navigateToDashboard = _navigateToDashboard as androidx.lifecycle.LiveData<AnonUser>

    init {
        viewModelScope.launch {
            session.getRememberedEmail().let { remembered ->
                if (remembered != null && remembered.isNotEmpty()) {
                    email = remembered
                    remember = true
                }
            }
        }
    }

    fun setLoginMode(mode: Boolean) {
        loginMode = mode
        error = null
        fieldErrors = emptyMap()
    }

    fun setEmail(value: String) { email = value; clearErrorFor("email") }
    fun setPassword(value: String) { password = value; clearErrorFor("password") }
    fun setConfirmPassword(value: String) { confirmPassword = value; clearErrorFor("confirm") }
    fun toggleShowPassword() { showPassword = !showPassword }
    fun toggleShowConfirm() { showConfirm = !showConfirm }
    fun setRemember(value: Boolean) { remember = value }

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
                onAuthenticated(result.user)
            } catch (e: Exception) {
                error = api.friendlyError(e)
            } finally {
                busy = false
            }
        }
    }

    fun friendlyError(e: Throwable): String {
        if (e is ApiException) {
            val msg = e.message.lowercase()
            return when {
                e.status == 429 -> "Too many attempts. Please wait a few minutes and try again."
                msg.contains("already exists") -> "That email is already registered. Try logging in instead."
                msg.contains("invalid email or password") -> "Email or password is incorrect."
                msg.contains("not available") -> "This account is not available."
                else -> e.message ?: "Something went wrong."
            }
        }
        return "Something went wrong. Please try again."
    }
}
