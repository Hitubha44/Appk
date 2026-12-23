package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.DeviceItem
import com.example.ui.components.BatteryBadge
import com.example.ui.components.DemoStatusPill
import com.example.ui.components.PulsingStatusDot
import com.example.ui.components.SubScreenTopBar
import com.example.ui.theme.LocalStatusColors

@Composable
fun DeviceDetailsScreen(
    device: DeviceItem?,
    onBack: () -> Unit,
    onOpenLive: () -> Unit,
    onOpenMonitoring: () -> Unit,
    onOpenSupport: () -> Unit,
    onOpenRecording: () -> Unit,
    onRevokeDevice: (String) -> Unit
) {
    val statusColors = LocalStatusColors.current
    var showRevokeDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SubScreenTopBar(
                title = device?.name ?: "Device Details",
                subtitle = device?.model ?: "Not selected",
                onBack = onBack
            )
        }
    ) { padding ->
        if (device == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text("No device selected", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Device Hero Summary
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Smartphone,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(device.name, style = MaterialTheme.typography.headlineSmall)
                            Text(
                                text = "${device.model} • ${device.androidVersion}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PulsingStatusDot(isOnline = device.isOnline, size = 8.dp)
                                Text(
                                    text = if (device.isOnline) "Online • ${device.networkType}" else "Offline",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (device.isOnline) statusColors.online else statusColors.offline
                                )
                                if (device.isDemoData) {
                                    DemoStatusPill(text = "DEMO")
                                } else {
                                    Surface(
                                        color = statusColors.onlineContainer,
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(1.dp, statusColors.online.copy(alpha = 0.45f))
                                    ) {
                                        Text(
                                            text = "AUTHORIZED",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = statusColors.online,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BatteryBadge(device.batteryPercent, device.isCharging)
                        Text(
                            text = "Role: ${device.role.label}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Action Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DetailActionCard(
                    title = "Live Screen",
                    subtitle = "Preview UI",
                    icon = Icons.Default.PlayArrow,
                    accent = MaterialTheme.colorScheme.primary,
                    onClick = onOpenLive,
                    modifier = Modifier.weight(1f).testTag("detail_open_live")
                )
                DetailActionCard(
                    title = "Monitoring",
                    subtitle = "Battery & health",
                    icon = Icons.Default.MonitorHeart,
                    accent = MaterialTheme.colorScheme.secondary,
                    onClick = onOpenMonitoring,
                    modifier = Modifier.weight(1f).testTag("detail_open_monitor")
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DetailActionCard(
                    title = "Remote Support",
                    subtitle = "Consent session",
                    icon = Icons.Default.SupportAgent,
                    accent = statusColors.online,
                    onClick = onOpenSupport,
                    modifier = Modifier.weight(1f).testTag("detail_open_support")
                )
                DetailActionCard(
                    title = "Recording",
                    subtitle = "Local only",
                    icon = Icons.Default.Videocam,
                    accent = statusColors.warning,
                    onClick = onOpenRecording,
                    modifier = Modifier.weight(1f).testTag("detail_open_recording")
                )
            }

            // Device Info Specs
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Device Telemetry (Minimal Data)", style = MaterialTheme.typography.titleSmall)
                    SpecRow("Model", device.model)
                    SpecRow("Android Version", device.androidVersion)
                    SpecRow("Last Seen", device.lastSeen)
                    SpecRow("Connection Quality", device.connectionQuality.label)
                    SpecRow("Battery Temp", "${device.temperatureCelsius} °C")
                }
            }

            // Permission Summary
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text("Authorization Status", style = MaterialTheme.typography.titleSmall)
                    }
                    SpecRow(
                        "Screen Share Consent",
                        if (device.screenSharePermitted) "Ready (Prompt each time)" else "Not approved"
                    )
                    SpecRow(
                        "Accessibility Support",
                        if (device.accessibilityEnabled) "User-enabled (Demo)" else "Disabled"
                    )
                }
            }

            // Revoke Access Button
            OutlinedButton(
                onClick = { showRevokeDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("revoke_device_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, statusColors.offline.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = statusColors.offline)
            ) {
                Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Revoke Device Access", style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (showRevokeDialog && device != null) {
        AlertDialog(
            onDismissRequest = { showRevokeDialog = false },
            title = { Text("Revoke Access?") },
            text = {
                Text("Remove \"${device.name}\" from your authorized devices list? You can re-pair it later with a new single-use code.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRevokeDialog = false
                        onRevokeDevice(device.id)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = statusColors.offline,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("confirm_revoke_button")
                ) {
                    Text("Revoke")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRevokeDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun DetailActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun SpecRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}
