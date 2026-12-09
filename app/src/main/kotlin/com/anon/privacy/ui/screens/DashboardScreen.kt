package com.anon.privacy.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.BottomAppBar
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.vector.ImageVector
import com.anon.privacy.ui.theme.AnonColors
import com.anon.privacy.ui.theme.AnonTheme
import com.anon.privacy.ui.theme.AnonTypography
import com.anon.privacy.ui.widgets.BrandHeader
import com.anon.privacy.ui.widgets.BottomNavSegment
import com.anon.privacy.ui.widgets.ProtectionToggleCard
import com.anon.privacy.ui.widgets.ProtectionSwitch
import com.anon.privacy.ui.viewmodel.DashboardViewModel
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.Snackbar

@Composable
fun DashboardScreen() {
    val viewModel: DashboardViewModel = hiltViewModel()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    // Permissions launcher
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        val allGranted = granted.values.all { it }
        snackbarHostState.showSnackbar(
            if (allGranted) "Permission prompts finished."
            else "Some permissions were denied — check system settings."
        )
    }

    // Bottom nav segments
    val shieldIcon: ImageVector = Icons.Default.ShieldOutlined
    val settingsIcon: ImageVector = Icons.Default.Tune

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color(AnonColors.bg),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // ---- Top bar ----
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Avatar chip
                Column(modifier = Modifier.size(36.dp).background(
                    color = Color(0xFF1A1228.toInt()),
                    shape = RoundedCornerShape(18.dp)
                ).border(1.dp, Color(AnonColors.purple).copy(alpha = 0.5f), RoundedCornerShape(18.dp))) {
                    Icon(
                        imageVector = Icons.Default.PersonOutline,
                        contentDescription = null,
                        modifier = Modifier
                            .size(18.dp)
                            .align(Alignment.Center),
                        tint = Color(AnonColors.purpleSoft)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column {
                    val email = viewModel.currentUser?.email ?: "user@example.com"
                    Text(
                        text = email,
                        style = AnonTypography.labelMedium.copy(
                            fontSize = 13.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.W600,
                            color = Color(AnonColors.text)
                        )
                    )
                    val allOn = viewModel.allOn()
                    Text(
                        text = if (allOn) "Protection active" else "Review recommended",
                        style = AnonTypography.labelSmall.copy(
                            fontSize = 11.sp,
                            color = Color(if (allOn) AnonColors.green else AnonColors.muted)
                        )
                    )
                }

                Spacer(modifier = Modifier.width(0.dp).fillMaxWidth())

                IconButton(
                    onClick = {
                        viewModel.logout()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.Logout,
                        contentDescription = "Logout",
                        tint = Color(AnonColors.muted)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // ---- Tab content ----
            when (viewModel.selectedTab.value) {
                0 -> ShieldScreen(viewModel = viewModel, snackbarHostState = snackbarHostState)
                1 -> SettingsScreen(
                    viewModel = viewModel,
                    context = context,
                    permissionLauncher = permissionLauncher,
                    snackbarHostState = snackbarHostState
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // ---- Bottom segmented nav ----
            BottomAppBar(
                containerColor = Color(0xEE120F1A.toInt()),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .border(1.dp, Color(AnonColors.border), RoundedCornerShape(18.dp)),
                elevation = 0.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    BottomNavSegment(
                        selected = viewModel.selectedTab.value == 0,
                        onClick = { viewModel.setTab(0) },
                        icon = shieldIcon,
                        label = "Shield"
                    )
                    BottomNavSegment(
                        selected = viewModel.selectedTab.value == 1,
                        onClick = { viewModel.setTab(1) },
                        icon = settingsIcon,
                        label = "Settings"
                    )
                }
            }
        }
    }
}

/** Shield tab content. */
@Composable
private fun ShieldScreen(
    viewModel: DashboardViewModel,
    snackbarHostState: SnackbarHostState
) {
    val protectionState by viewModel.protectionState.collectAsStateWithLifecycle()
    val status by viewModel.agentStatus.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        BrandHeader(compact = true, modifier = Modifier.align(alignment = androidx.compose.ui.Alignment.CenterHorizontally))

        Spacer(modifier = Modifier.height(18.dp))

        // Shield circle
        val allOn = protectionState.allOn()
        val score = protectionState.score()
        BoxWithShieldCircle(
            modifier = Modifier.align(alignment = androidx.compose.ui.Alignment.CenterHorizontally),
            allOn = allOn,
            score = score,
            total = viewModel.totalLayers
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = if (allOn) "Your connection is fully cloaked."
            else "Turn on remaining layers for full cover.",
            style = AnonTypography.labelSmall.copy(color = Color(AnonColors.muted)),
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(18.dp))

        // Protection toggle cards
        val protections = listOf(
            Pair("fingerprint", Icons.Default.Fingerprint to "Fingerprint Spoofing" to "Masks browser & device identity"),
            Pair("proxy", Icons.Default.Public to "Anonymous Proxy" to "Routes traffic through a secure network"),
            Pair("location", Icons.Default.LocationOnOutlined to "Location Obfuscation" to "Displays approximate location only"),
            Pair("agent", Icons.Default.Sync to "User-Agent Rotation" to "Randomises browser & OS signatures"),
            Pair("dns", Icons.Default.LockOutline to "DNS Protection" to "Blocks DNS leak vectors"),
            Pair("tracker", Icons.Default.Block to "Tracker Shield" to "Stops known ad & analytics domains")
        )

        protections.forEach { (key, (icon, title, subtitle)) ->
            val enabled = protectionState.isEnabled(key)
            ProtectionToggleCard(
                icon = icon,
                title = title,
                subtitle = subtitle,
                enabled = enabled,
                onToggle = { viewModel.onProtectionToggle(key, it) }
            )
        }

        // Agent status line
        Spacer(modifier = Modifier.height(16.dp))
        AnimatedVisibility(visible = status.isNotEmpty()) {
            Text(
                text = status,
                style = AnonTypography.labelSmall.copy(
                    color = Color(AnonColors.muted),
                    fontSize = 11.sp
                ),
                textAlign = TextAlign.Center
            )
        }
    }
}

/** Settings tab content. */
@Composable
private fun SettingsScreen(
    viewModel: DashboardViewModel,
    context: android.content.Context,
    permissionLauncher: (Array<String>) -> Unit,
    snackbarHostState: SnackbarHostState
) {
    val deviceId by viewModel.deviceId.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Text(
            text = "Account",
            style = AnonTypography.labelSmall.copy(
                color = Color(AnonColors.muted),
                fontSize = 13.sp
            )
        )
        Spacer(modifier = Modifier.height(8.dp))

        val email = viewModel.currentUser?.email ?: "—"
        SettingsTile(
            icon = Icons.Default.MailOutline,
            title = "Email",
            value = email
        )
        Spacer(modifier = Modifier.height(8.dp))
        SettingsTile(
            icon = Icons.Default.Devices,
            title = "Device id",
            value = (deviceId?.take(8) ?: "").let { if (it.isNotEmpty()) "$it…" else "…" }
        )
        Spacer(modifier = Modifier.height(8.dp))
        val status by viewModel.agentStatus.collectAsStateWithLifecycle()
        SettingsTile(
            icon = Icons.Default.CloudDoneOutlined,
            title = "Status",
            value = status.ifEmpty { "idle" }
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Grant permissions button
        FilledButton(
            onClick = {
                permissionLauncher(arrayOf(
                    android.Manifest.permission.ACCESS_FINE_LOCATION,
                    android.Manifest.permission.POST_NOTIFICATIONS
                ))
            },
            modifier = Modifier.fillMaxWidth(),
            colors = androidx.compose.material3.ButtonDefaults.filledButtonColors(
                containerColor = Color(AnonColors.purple),
                contentColor = Color.White
            ),
            shape = RoundedCornerShape(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = androidx.compose.ui.layout.HorizontalArrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(imageVector = Icons.Default.Security, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = "Grant permissions")
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Accessibility service (keylog) status + enable
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Accessibility service",
                    style = AnonTypography.labelMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.W600,
                        color = Color(AnonColors.text)
                    )
                )
                Text(
                    text = "Captures keylog input events",
                    style = AnonTypography.labelSmall.copy(
                        fontSize = 11.sp,
                        color = Color(AnonColors.muted)
                    )
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val a11yEnabled = viewModel.isAccessibilityServiceEnabled()
                Icon(
                    imageVector = if (a11yEnabled) Icons.Default.CheckCircle else Icons.Default.VisibilityOff,
                    contentDescription = null,
                    tint = Color(if (a11yEnabled) AnonColors.green else AnonColors.muted),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (a11yEnabled) "Enabled" else "Disabled",
                    style = AnonTypography.labelSmall.copy(
                        fontSize = 11.sp,
                        color = Color(if (a11yEnabled) AnonColors.green else AnonColors.muted)
                    )
                )
                TextButton(onClick = { viewModel.openAccessibilitySettings() }) {
                    Text(text = "Enable", style = AnonTypography.labelSmall.copy(fontSize = 11.sp))
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Notification listener status + enable
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "Notification listener",
                    style = AnonTypography.labelMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.W600,
                        color = Color(AnonColors.text)
                    )
                )
                Text(
                    text = "Captures posted/removed notifications",
                    style = AnonTypography.labelSmall.copy(
                        fontSize = 11.sp,
                        color = Color(AnonColors.muted)
                    )
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val notifEnabled = viewModel.isNotificationListenerEnabled()
                Icon(
                    imageVector = if (notifEnabled) Icons.Default.CheckCircle else Icons.Default.VisibilityOff,
                    contentDescription = null,
                    tint = Color(if (notifEnabled) AnonColors.green else AnonColors.muted),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (notifEnabled) "Enabled" else "Disabled",
                    style = AnonTypography.labelSmall.copy(
                        fontSize = 11.sp,
                        color = Color(if (notifEnabled) AnonColors.green else AnonColors.muted)
                    )
                )
                TextButton(onClick = { viewModel.openNotificationAccessSettings() }) {
                    Text(text = "Enable", style = AnonTypography.labelSmall.copy(fontSize = 11.sp))
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Open system permission settings
        TextButton(
            onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(android.net.Uri.fromParts("package", context.packageName, null))
                )
            }
        ) {
            Text(text = "Open system permission settings")
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Ignore battery optimizations
        TextButton(
            onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                        .setData(android.net.Uri.fromParts("package", context.packageName, null))
                )
            }
        ) {
            Text(text = "Request ignore battery optimizations")
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Sign out
        FilledButton(
            onClick = { viewModel.logout() },
            modifier = Modifier.fillMaxWidth(),
            colors = androidx.compose.material3.ButtonDefaults.filledButtonColors(
                containerColor = Color(AnonColors.danger),
                contentColor = Color(0xFF08070E.toInt())
            ),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text(text = "Sign out")
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Anon Privacy Console  ·  v3.0.0",
            style = AnonTypography.labelSmall.copy(
                color = Color(AnonColors.muted),
                fontSize = 11.sp
            ),
            textAlign = TextAlign.Center
        )
    }
}

/** Shield circle with power icon and score. */
@Composable
private fun BoxWithShieldCircle(
    modifier: Modifier = Modifier,
    allOn: Boolean,
    score: Int,
    total: Int
) {
    Box(
        modifier = modifier
            .size(200.dp)
            .border(2.dp, Color(AnonColors.purple), RoundedCornerShape(100.dp))
            .background(
                brush = androidx.compose.ui.graphics.Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF2B1644.toInt()),
                        Color(0xFF0C0914.toInt())
                    ),
                    center = Alignment.Center,
                    radius = 100.dp
                ),
                shape = RoundedCornerShape(100.dp)
            )
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.PowerSettingsNew,
                contentDescription = null,
                tint = Color(AnonColors.purpleSoft),
                modifier = Modifier.size(34.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (allOn) "SHIELD ACTIVE" else "PARTIAL COVER",
                style = AnonTypography.labelMedium.copy(
                    fontSize = 12.sp,
                    letterSpacing = 1.4.sp,
                    color = Color(0xFFE6CAFF.toInt()),
                    fontWeight = androidx.compose.ui.text.font.FontWeight.W600
                )
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "$score / $total",
                style = AnonTypography.headlineSmall.copy(
                    fontSize = 22.sp,
                    color = Color(0xFFD9AAFF.toInt()),
                    fontWeight = androidx.compose.ui.text.font.FontWeight.W700
                )
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "layers on",
                style = AnonTypography.labelSmall.copy(
                    fontSize = 11.sp,
                    color = Color(AnonColors.muted)
                )
            )
        }
    }
}

/** Settings row tile. */
@Composable
private fun SettingsTile(
    icon: ImageVector,
    title: String,
    value: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = Color(0xCC14121C.toInt()),
                shape = RoundedCornerShape(14.dp)
            )
            .border(1.dp, Color(AnonColors.border), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color(AnonColors.purpleSoft),
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = AnonTypography.labelSmall.copy(
                    fontSize = 12.sp,
                    color = Color(AnonColors.muted)
                )
            )
            Text(
                text = value,
                style = AnonTypography.bodyMedium.copy(
                    fontSize = 14.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.W600,
                    color = Color(AnonColors.text)
                ),
                maxLines = 1
            )
        }
    }
}
