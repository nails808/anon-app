package com.anon.privacy.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import com.anon.privacy.data.FIREWALL_KEY
import com.anon.privacy.data.ThemeMode
import com.anon.privacy.firewall.FilterListStatus
import com.anon.privacy.service.FirewallController
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.anon.privacy.data.PROTECTION_KEYS
import com.anon.privacy.ui.viewmodel.DashboardViewModel
import java.text.DateFormat
import java.util.Date

private data class LayerSpec(
    val key: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
)

private val Layers = listOf(
    LayerSpec("fingerprint", "Fingerprint mask", "Spoof device fingerprint signals", Icons.Default.Fingerprint),
    LayerSpec("proxy", "Proxy path", "Route traffic through protected path", Icons.Default.VpnKey),
    LayerSpec("location", "Location shield", "Limit precise location exposure", Icons.Default.LocationOn),
    LayerSpec("agent", "Agent loop", "Background protection agent", Icons.Default.Security),
    LayerSpec(
        FIREWALL_KEY,
        "Firewall",
        "Filter device DNS traffic with EasyList and EasyPrivacy",
        Icons.Default.Dns,
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val tab by viewModel.selectedTab.collectAsState()
    val protection by viewModel.protectionState.collectAsState()
    val agentStatus by viewModel.agentStatus.collectAsState()
    val user by viewModel.currentUser.collectAsState()
    val firewallState by viewModel.firewallState.collectAsState()
    val filterListStatus by viewModel.filterListStatus.collectAsState()
    val firewallEnabled = protection[FIREWALL_KEY]

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        viewModel.onVpnPermissionResult(result.resultCode == Activity.RESULT_OK)
    }

    LaunchedEffect(firewallEnabled, tab) {
        if (!firewallEnabled && tab == DashboardViewModel.TAB_FIREWALL) {
            viewModel.setTab(DashboardViewModel.TAB_SHIELD)
        }
    }

    Scaffold(
        containerColor = scheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = user?.email ?: "Anon Privacy",
                            style = type.titleMedium,
                        )
                        Text(
                            text = "Agent: $agentStatus",
                            style = type.labelSmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    AssistChip(
                        onClick = { },
                        label = {
                            Text("${protection.score()}/${PROTECTION_KEYS.size} layers")
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = scheme.surface,
                    titleContentColor = scheme.onSurface,
                ),
            )
        },
        bottomBar = {
            NavigationBar(containerColor = scheme.surface) {
                NavigationBarItem(
                    selected = tab == DashboardViewModel.TAB_SHIELD,
                    onClick = { viewModel.setTab(DashboardViewModel.TAB_SHIELD) },
                    icon = { Icon(Icons.Default.Shield, contentDescription = "Shield") },
                    label = { Text("Shield") },
                )
                NavigationBarItem(
                    selected = tab == DashboardViewModel.TAB_FIREWALL,
                    enabled = firewallEnabled,
                    onClick = {
                        if (firewallEnabled) {
                            viewModel.setTab(DashboardViewModel.TAB_FIREWALL)
                        }
                    },
                    icon = { Icon(Icons.Default.Dns, contentDescription = "Firewall") },
                    label = { Text("Firewall") },
                )
                NavigationBarItem(
                    selected = tab == DashboardViewModel.TAB_SETTINGS,
                    onClick = { viewModel.setTab(DashboardViewModel.TAB_SETTINGS) },
                    icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                    label = { Text("Settings") },
                )
            }
        },
    ) { padding ->
        when (tab) {
            DashboardViewModel.TAB_SHIELD -> ShieldTab(
                padding = padding,
                protection = protection,
                onToggle = viewModel::onProtectionToggle,
            )
            DashboardViewModel.TAB_FIREWALL -> FirewallTab(
                padding = padding,
                enabled = firewallEnabled,
                state = firewallState,
                lists = filterListStatus,
                onToggleFirewall = { enabled ->
                    viewModel.onProtectionToggle(FIREWALL_KEY, enabled)
                },
                onGrantPermission = {
                    val intent = viewModel.firewallPermissionIntent()
                    if (intent == null) {
                        viewModel.onVpnPermissionResult(true)
                    } else {
                        vpnPermissionLauncher.launch(intent)
                    }
                },
                onStart = viewModel::startFirewall,
                onUpdateLists = { viewModel.refreshFilterLists(force = true) },
                onOpenShield = { viewModel.setTab(DashboardViewModel.TAB_SHIELD) },
            )
            else -> SettingsTab(
                padding = padding,
                viewModel = viewModel,
                onLogout = {
                    viewModel.logout()
                    // activity will re-gate on next cold start; clear nav by process restart path
                },
            )
        }
    }
}

@Composable
private fun ShieldTab(
    padding: PaddingValues,
    protection: com.anon.privacy.data.ProtectionState,
    onToggle: (String, Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = scheme.primaryContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        modifier = Modifier.size(56.dp),
                        tint = scheme.onPrimaryContainer,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "${protection.score()} / ${PROTECTION_KEYS.size} layers on",
                        style = type.titleLarge,
                        color = scheme.onPrimaryContainer,
                    )
                    Text(
                        text = if (protection.allOn()) "Full protection active" else "Some layers offline",
                        style = type.bodyMedium,
                        color = scheme.onPrimaryContainer.copy(alpha = 0.85f),
                    )
                }
            }
        }

        items(Layers) { layer ->
            val enabled = protection[layer.key]
            Card(
                colors = CardDefaults.cardColors(containerColor = scheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ListItem(
                    headlineContent = { Text(layer.title, style = type.titleMedium) },
                    supportingContent = { Text(layer.subtitle, style = type.bodyMedium) },
                    leadingContent = {
                        Icon(layer.icon, contentDescription = null, tint = scheme.primary)
                    },
                    trailingContent = {
                        Switch(
                            checked = enabled,
                            onCheckedChange = { onToggle(layer.key, it) },
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun FirewallTab(
    padding: PaddingValues,
    enabled: Boolean,
    state: FirewallController.State,
    lists: FilterListStatus,
    onToggleFirewall: (Boolean) -> Unit,
    onGrantPermission: () -> Unit,
    onStart: () -> Unit,
    onUpdateLists: () -> Unit,
    onOpenShield: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val heroContainer = if (state.active) scheme.primaryContainer else scheme.surfaceVariant
    val heroContent = if (state.active) scheme.onPrimaryContainer else scheme.onSurfaceVariant

    val statusTitle = when {
        !enabled -> "Firewall off"
        state.active -> "Firewall active"
        state.status == FirewallController.Status.STARTING -> "Starting firewall"
        state.status == FirewallController.Status.PERMISSION_REQUIRED -> "VPN permission needed"
        state.status == FirewallController.Status.ERROR -> "Firewall needs attention"
        else -> "Firewall stopped"
    }
    val statusMessage = when {
        !enabled -> "Turn on Firewall in Shield to filter device DNS traffic with EasyList and EasyPrivacy."
        state.active -> "Filtering device DNS traffic with EasyList and EasyPrivacy."
        state.status == FirewallController.Status.STARTING -> "Establishing the local VPN tunnel…"
        state.status == FirewallController.Status.PERMISSION_REQUIRED ->
            state.message ?: "Android VPN permission is required to filter DNS traffic."
        state.status == FirewallController.Status.ERROR ->
            state.message ?: "The firewall tunnel stopped unexpectedly."
        else -> "The Firewall layer is on, but the local tunnel is not running."
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = heroContainer),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        modifier = Modifier.size(56.dp),
                        tint = heroContent,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(statusTitle, style = type.titleLarge, color = heroContent)
                    Text(
                        text = statusMessage,
                        style = type.bodyMedium,
                        color = heroContent.copy(alpha = 0.85f),
                    )
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = scheme.surfaceVariant)) {
                ListItem(
                    headlineContent = { Text("Firewall", style = type.titleMedium) },
                    supportingContent = {
                        Text(
                            "EasyList + EasyPrivacy DNS filtering for device traffic",
                            style = type.bodyMedium,
                        )
                    },
                    leadingContent = {
                        Icon(Icons.Default.Dns, contentDescription = null, tint = scheme.primary)
                    },
                    trailingContent = {
                        Switch(checked = enabled, onCheckedChange = onToggleFirewall)
                    },
                )
            }
        }

        if (!enabled ||
            state.status == FirewallController.Status.PERMISSION_REQUIRED ||
            state.status == FirewallController.Status.STOPPED ||
            state.status == FirewallController.Status.STARTING ||
            state.status == FirewallController.Status.ERROR
        ) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = scheme.surfaceVariant)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                    ) {
                        Text(
                            text = when {
                                !enabled -> "Enable the Firewall layer"
                                state.status == FirewallController.Status.PERMISSION_REQUIRED ->
                                    "Android controls VPN access"
                                state.status == FirewallController.Status.STARTING ->
                                    "Starting the tunnel"
                                state.status == FirewallController.Status.ERROR ->
                                    "Restart the firewall"
                                else -> "Start filtering"
                            },
                            style = type.titleMedium,
                        )
                        Spacer(Modifier.height(12.dp))
                        when {
                            !enabled -> Button(
                                onClick = onOpenShield,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Open Shield")
                            }
                            state.status == FirewallController.Status.PERMISSION_REQUIRED -> Button(
                                onClick = onGrantPermission,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Grant VPN permission")
                            }
                            state.status == FirewallController.Status.ERROR -> Button(
                                onClick = onStart,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Retry firewall")
                            }
                            state.status == FirewallController.Status.STOPPED -> Button(
                                onClick = onStart,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Start firewall")
                            }
                            state.status == FirewallController.Status.STARTING -> Button(
                                onClick = {},
                                enabled = false,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Starting…")
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Text("Activity", style = type.titleMedium, color = scheme.primary)
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = scheme.surfaceVariant)) {
                Column {
                    ListItem(
                        headlineContent = { Text("Blocked lookups", style = type.titleMedium) },
                        supportingContent = { Text(state.blocked.toString(), style = type.bodyMedium) },
                        leadingContent = {
                            Icon(Icons.Default.Dns, contentDescription = null, tint = scheme.primary)
                        },
                    )
                    ListItem(
                        headlineContent = { Text("Allowed lookups", style = type.titleMedium) },
                        supportingContent = { Text(state.allowed.toString(), style = type.bodyMedium) },
                        leadingContent = {
                            Icon(Icons.Default.Security, contentDescription = null, tint = scheme.primary)
                        },
                    )
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Text("Filter lists", style = type.titleMedium, color = scheme.primary)
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = scheme.surfaceVariant)) {
                Column {
                    ListItem(
                        headlineContent = { Text("EasyList", style = type.titleMedium) },
                        supportingContent = {
                            Text(
                                if (lists.adsCount == 0 && lists.adsUpdatedAt == null) {
                                    "Not downloaded yet"
                                } else {
                                    "${lists.adsCount} domains · Updated ${formatFilterUpdated(lists.adsUpdatedAt)}"
                                },
                                style = type.bodyMedium,
                            )
                        },
                        leadingContent = {
                            Icon(Icons.Default.Dns, contentDescription = null, tint = scheme.primary)
                        },
                    )
                    ListItem(
                        headlineContent = { Text("EasyPrivacy", style = type.titleMedium) },
                        supportingContent = {
                            Text(
                                if (lists.trackerCount == 0 && lists.trackersUpdatedAt == null) {
                                    "Not downloaded yet"
                                } else {
                                    "${lists.trackerCount} domains · Updated ${formatFilterUpdated(lists.trackersUpdatedAt)}"
                                },
                                style = type.bodyMedium,
                            )
                        },
                        leadingContent = {
                            Icon(Icons.Default.Security, contentDescription = null, tint = scheme.primary)
                        },
                    )

                    lists.error?.let { error ->
                        Text(
                            text = error,
                            style = type.bodyMedium,
                            color = scheme.error,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }

                    Button(
                        onClick = onUpdateLists,
                        enabled = !lists.updating,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        if (lists.updating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Updating lists…")
                        } else {
                            Text("Update filter lists")
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Text("Recently blocked", style = type.titleMedium, color = scheme.primary)
        }

        if (state.recentBlocked.isEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = scheme.surfaceVariant)) {
                    Text(
                        text = "No blocked lookups yet",
                        style = type.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                    )
                }
            }
        } else {
            items(state.recentBlocked, key = { host -> host }) { host ->
                Card(colors = CardDefaults.cardColors(containerColor = scheme.surfaceVariant)) {
                    ListItem(
                        headlineContent = { Text(host, style = type.titleMedium) },
                        supportingContent = {
                            Text("Blocked by firewall", style = type.bodyMedium)
                        },
                        leadingContent = {
                            Icon(Icons.Default.Dns, contentDescription = null, tint = scheme.primary)
                        },
                    )
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = scheme.surfaceVariant)) {
                Text(
                    text = "EasyList and EasyPrivacy rules are applied to DNS lookups from apps on this device. Applications that use their own encrypted DNS or hardcoded resolvers can bypass a local DNS firewall.",
                    style = type.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}

private fun formatFilterUpdated(timestamp: Long?): String =
    timestamp?.let {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it))
    } ?: "Not downloaded yet"

@Composable
private fun SettingsTab(
    padding: PaddingValues,
    viewModel: DashboardViewModel,
    onLogout: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val context = LocalContext.current
    val deviceId by viewModel.deviceId.collectAsState()
    val user by viewModel.currentUser.collectAsState()
    val accessibilityEnabled by viewModel.accessibilityEnabled.collectAsState()
    val notificationListenerEnabled by viewModel.notificationListenerEnabled.collectAsState()

    LaunchedEffect(Unit) { viewModel.refreshPermissionStatus() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text("Account", style = type.titleMedium, color = scheme.primary)
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = scheme.surfaceVariant)) {
                ListItem(
                    headlineContent = { Text(user?.email ?: "Signed in", style = type.titleMedium) },
                    supportingContent = { Text("Device ${deviceId?.take(8) ?: "—"}…", style = type.bodyMedium) },
                    leadingContent = { Icon(Icons.Default.Person, contentDescription = null) },
                )
            }
        }

        item {
            Spacer(Modifier.height(8.dp))
            Text("Appearance", style = type.titleMedium, color = scheme.primary)
        }
        item {
            val mode by viewModel.themeMode.collectAsState()
            Card(colors = CardDefaults.cardColors(containerColor = scheme.surfaceVariant)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Theme",
                        style = type.titleMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        val options = listOf(
                            ThemeMode.LIGHT to "Light",
                            ThemeMode.DARK to "Dark",
                            ThemeMode.SYSTEM to "System",
                        )
                        options.forEachIndexed { index, (value, label) ->
                            SegmentedButton(
                                selected = mode == value,
                                onClick = { viewModel.setThemeMode(value) },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                            ) {
                                Text(label)
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(8.dp))
            Text("Permissions", style = type.titleMedium, color = scheme.primary)
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = scheme.surfaceVariant)) {
                Column {
                    ListItem(
                        headlineContent = { Text("Accessibility (keylog)", style = type.titleMedium) },
                        supportingContent = {
                            Text(
                                if (accessibilityEnabled) "Enabled" else "Disabled — tap to open settings",
                                style = type.bodyMedium,
                            )
                        },
                        leadingContent = { Icon(Icons.Default.Security, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(
                        onClick = { viewModel.openAccessibilitySettings() },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    ) { Text("Open accessibility settings") }

                    ListItem(
                        headlineContent = { Text("Notification access", style = type.titleMedium) },
                        supportingContent = {
                            Text(
                                if (notificationListenerEnabled) "Enabled" else "Disabled — tap to open settings",
                                style = type.bodyMedium,
                            )
                        },
                        leadingContent = { Icon(Icons.Default.Notifications, contentDescription = null) },
                    )
                    TextButton(
                        onClick = { viewModel.openNotificationAccessSettings() },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    ) { Text("Open notification access") }

                    TextButton(
                        onClick = {
                            val pm = context.getSystemService(android.content.Context.POWER_SERVICE) as PowerManager
                            if (!pm.isIgnoringBatteryOptimizations(context.packageName)) {
                                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                runCatching { context.startActivity(intent) }
                            } else {
                                val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                runCatching { context.startActivity(intent) }
                            }
                        },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    ) { Text("Battery optimization") }
                }
            }
        }

        item {
            Spacer(Modifier.height(8.dp))
            Card(colors = CardDefaults.cardColors(containerColor = scheme.surfaceVariant)) {
                ListItem(
                    headlineContent = { Text("Sign out", style = type.titleMedium, color = scheme.error) },
                    leadingContent = {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = scheme.error)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    onClick = onLogout,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                ) { Text("Sign out", color = scheme.error) }
            }
        }

        item {
            Spacer(Modifier.height(16.dp))
            Text(
                text = "v3.0.0",
                style = type.labelSmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
