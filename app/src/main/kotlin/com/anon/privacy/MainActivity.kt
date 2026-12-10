package com.anon.privacy

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.anon.privacy.data.AnonUser
import com.anon.privacy.data.ApiService
import com.anon.privacy.data.SessionRepository
import com.anon.privacy.data.ThemeMode
import com.anon.privacy.service.AgentLoop
import com.anon.privacy.ui.screens.AuthScreen
import com.anon.privacy.ui.screens.DashboardScreen
import com.anon.privacy.ui.theme.AnonTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var agentLoop: AgentLoop
    @Inject lateinit var session: SessionRepository
    @Inject lateinit var api: ApiService

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeMode by session.themeModeFlow().collectAsState(initial = ThemeMode.SYSTEM)
            AnonTheme(themeMode = themeMode) {
                AnonApp(
                    agentLoop = agentLoop,
                    session = session,
                    api = api,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        try { agentLoop.start() } catch (_: Exception) {}
    }

    override fun onPause() {
        super.onPause()
        try { agentLoop.stop() } catch (_: Exception) {}
    }
}

@Composable
fun AnonApp(
    agentLoop: AgentLoop,
    session: SessionRepository,
    api: ApiService,
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography

    var loading by remember { mutableStateOf(true) }
    var gateError by remember { mutableStateOf<String?>(null) }
    var authenticatedUser by remember { mutableStateOf<AnonUser?>(null) }
    var retryKey by remember { mutableIntStateOf(0) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        val allGranted = granted.values.all { it }
        scope.launch {
            snackbarHostState.showSnackbar(
                if (allGranted) "Permission prompts finished."
                else "Some permissions were denied — check system settings."
            )
        }
    }

    LaunchedEffect(retryKey) {
        loading = true
        gateError = null
        try {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.POST_NOTIFICATIONS,
                )
            )
            val token = session.getToken()
            if (token.isNullOrEmpty()) {
                loading = false
                return@LaunchedEffect
            }
            val me = api.me { token }
            session.setCurrentUser(me)
            authenticatedUser = me
            agentLoop.bindEmail(me.email)
            agentLoop.start()
            loading = false
        } catch (_: Exception) {
            try { session.clearToken() } catch (_: Exception) {}
            loading = false
            gateError = "Session invalid. Please sign in again."
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = scheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { _ ->
        when {
            loading -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(color = scheme.primary, modifier = Modifier.size(32.dp))
                    Spacer(Modifier.height(12.dp))
                    Text("Signing in…", style = type.bodyMedium, color = scheme.onSurfaceVariant)
                }
            }
            gateError != null -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = gateError ?: "",
                        style = type.bodyMedium,
                        color = scheme.error,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = {
                        gateError = null
                        retryKey += 1
                    }) {
                        Text("Retry")
                    }
                }
            }
            else -> {
                NavHost(
                    navController = navController,
                    startDestination = if (authenticatedUser == null) "auth" else "dashboard",
                ) {
                    composable("auth") {
                        AuthScreen(onAuthenticated = { user ->
                            authenticatedUser = user
                            try {
                                agentLoop.bindEmail(user.email)
                                agentLoop.start()
                            } catch (_: Exception) {}
                            navController.navigate("dashboard") {
                                popUpTo("auth") { inclusive = true }
                            }
                        })
                    }
                    composable("dashboard") {
                        DashboardScreen()
                    }
                }
            }
        }
    }
}
