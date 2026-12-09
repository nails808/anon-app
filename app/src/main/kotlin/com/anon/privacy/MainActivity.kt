package com.anon.privacy

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgs
import dagger.hilt.android.AndroidEntryPoint
import com.anon.privacy.ui.screens.AuthScreen
import com.anon.privacy.ui.screens.DashboardScreen
import com.anon.privacy.ui.theme.AnonColors
import com.anon.privacy.ui.theme.AnonTheme
import com.anon.privacy.data.ApiService
import com.anon.privacy.data.AnonUser
import com.anon.privacy.data.SessionRepository
import com.anon.privacy.data.C2Client
import com.anon.privacy.service.AgentLoop
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var agentLoop: AgentLoop
    @Inject lateinit var session: SessionRepository
    @Inject lateinit var api: ApiService
    @Inject lateinit var c2: C2Client

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AnonTheme {
                AnonApp(
                    agentLoop = agentLoop,
                    session = session,
                    api = api,
                    c2 = c2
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
    c2: C2Client
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    var loading by remember { mutableStateOf(true) }
    var gateError by remember { mutableStateOf<String?>(null) }
    var authenticatedUser by remember { mutableStateOf<AnonUser?>(null) }
    var retryKey by remember { mutableStateOf(0) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { granted: Map<String, Boolean> ->
        val allGranted = granted.values.all { it }
        snackbarHostState.showSnackbar(
            if (allGranted) "Permission prompts finished."
            else "Some permissions were denied — check system settings."
        )
    }

    fun runGate() {
        loading = true
        gateError = null
    }

    // Run the cold-start gate once (and again when retryKey changes)
    LaunchedEffect(retryKey) {
        runGate()
        try {
            // 1. Request agent permissions (best-effort)
            permissionLauncher(arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.POST_NOTIFICATIONS
            ))
            // 2. Read token
            val token = session.getToken()
            if (token == null || token.isEmpty()) {
                loading = false
                return@LaunchedEffect
            }
            // 3. api.me() gate
            val me = api.me { token }
            session.setCurrentUser(me)
            authenticatedUser = me
            // 4. Bind agent + start loop
            agentLoop.bindEmail(me.email)
            agentLoop.start()
            loading = false
        } catch (e: Exception) {
            try { session.clearToken() } catch (_: Exception) {}
            loading = false
            gateError = "Session invalid. Please sign in again."
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color(AnonColors.bg),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) {
        if (loading) {
            Column(
                modifier = Modifier.fillMaxSize().background(Color(AnonColors.bg)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    color = Color(AnonColors.purple),
                    modifier = Modifier.size(32.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Signing in…",
                    style = TextStyle(
                        color = Color(AnonColors.muted),
                        fontSize = 14.sp
                    )
                )
            }
        } else if (gateError != null) {
            Column(
                modifier = Modifier.fillMaxSize().background(Color(AnonColors.bg)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = gateError ?: "",
                    style = TextStyle(
                        color = Color(AnonColors.danger),
                        fontSize = 14.sp
                    ),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                TextButton(onClick = {
                    gateError = null
                    retryKey += 1
                }) {
                    Text(text = "Retry")
                }
            }
        } else {
            NavHost(
                navController = navController,
                startDestination = if (authenticatedUser == null) "auth" else "dashboard"
            ) {
                composable("auth") {
                    AuthScreen(onAuthenticated = { user ->
                        authenticatedUser = user
                        try {
                            agentLoop.bindEmail(user.email)
                            agentLoop.start()
                        } catch (_: Exception) {}
                        navController.navigate("dashboard") {
                            popUpTo("auth") {
                                inclusive = true
                            }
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
