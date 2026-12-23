package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.MainUiState
import com.example.ui.components.BatteryRingGauge
import com.example.ui.components.DemoStatusPill
import com.example.ui.components.PhaseNoticeCard
import com.example.ui.components.PulsingStatusDot
import com.example.ui.components.TelemetrySparkline
import com.example.ui.theme.LocalStatusColors

@Composable
fun DeviceMonitoringScreen(
    uiState: MainUiState,
    onSelectDevice: (String) -> Unit
) {
    val statusColors = LocalStatusColors.current
    val device = uiState.selectedDevice

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Device Monitoring", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "Battery, status & minimal telemetry",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (device == null || device.isDemoData) {
                DemoStatusPill(text = "DEMO STATS")
            } else {
                DemoStatusPill(text = "LIVE SNAPSHOT")
            }
        }

        // Device Selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            uiState.devices.forEach { d ->
                FilterChip(
                    selected = d.id == device?.id,
                    onClick = { onSelectDevice(d.id) },
                    label = { Text(d.name) },
                    leadingIcon = { PulsingStatusDot(isOnline = d.isOnline, size = 7.dp) }
                )
            }
        }

        if (device == null) {
            PhaseNoticeCard(
                title = "No Device Available",
                message = "Pair an authorized device from the Home Dashboard to view monitoring telemetry."
            )
            return@Column
        }

        // Battery Gauge Hero Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(device.name, style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "${device.model} • ${device.androidVersion}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                BatteryRingGauge(
                    percent = device.batteryPercent,
                    isCharging = device.isCharging
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("STATUS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            if (device.isOnline) "Online" else "Offline",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (device.isOnline) statusColors.online else statusColors.offline
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("TEMP", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${device.temperatureCelsius} °C", style = MaterialTheme.typography.titleSmall)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("NETWORK", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(device.networkType, style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }

        // Battery Trend Chart Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Battery Trend (Last 2h Demo)", style = MaterialTheme.typography.titleSmall)
                    val startPct = device.batteryHistory.firstOrNull()?.toInt() ?: device.batteryPercent
                    val endPct = device.batteryHistory.lastOrNull()?.toInt() ?: device.batteryPercent
                    Text(
                        text = "$startPct% → $endPct%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                if (device.batteryHistory.isNotEmpty()) {
                    TelemetrySparkline(
                        values = device.batteryHistory,
                        lineColor = if (device.isCharging) statusColors.online else MaterialTheme.colorScheme.secondary
                    )
                }
            }
        }

        // System Snapshot Specs
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Essential Device Status", style = MaterialTheme.typography.titleSmall)
                SpecRow("Device Model", device.model)
                SpecRow("Android Version", device.androidVersion)
                SpecRow("Battery Percentage", "${device.batteryPercent}%")
                SpecRow("Power State", if (device.isCharging) "Charging" else "Discharging")
                SpecRow("Online Status", if (device.isOnline) "Online" else "Offline")
                SpecRow("Last Active", device.lastSeen)
                SpecRow("Connection Quality", device.connectionQuality.label)
            }
        }

        PhaseNoticeCard(
            title = "Privacy-First Minimal Telemetry",
            message = "Phase 4 will sync only battery level, charging state, model, Android version, and last-active status. No contacts, SMS, call logs, or private files are ever collected.",
            icon = Icons.Default.PrivacyTip
        )
        PhaseNoticeCard(
            title = "Phase 4: Real Battery Broadcasts",
            message = "Values shown above are sample snapshots. Real Android BatteryManager listeners connect in Phase 4.",
            icon = Icons.Default.BatteryChargingFull
        )
        Spacer(Modifier.height(10.dp))
    }
}
