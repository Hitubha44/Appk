package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotInterested
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.data.MainUiState
import com.example.ui.AppViewModel
import com.example.ui.components.PhaseNoticeCard
import com.example.ui.components.SubScreenTopBar
import com.example.ui.theme.LocalStatusColors

@Composable
fun RemoteSupportScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onToggleSupport: () -> Unit,
    onTriggerAction: (String, String) -> Unit
) {
    val statusColors = LocalStatusColors.current
    var showGuide by remember { mutableStateOf(true) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SubScreenTopBar(
                title = "Remote Support",
                subtitle = uiState.selectedDevice?.name ?: "CONSENT SESSION",
                onBack = onBack
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            PhaseNoticeCard(
                title = "Phase 7: User-Enabled Accessibility Service",
                message = "Android strictly requires the phone owner to manually enable Accessibility Service inside System Settings for remote interaction. This app will never enable it silently.",
                icon = Icons.Default.SupportAgent
            )

            // Session Status Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    if (uiState.isSupportSessionActive) statusColors.online else MaterialTheme.colorScheme.outline
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (uiState.isSupportSessionActive) statusColors.online else MaterialTheme.colorScheme.onSurfaceVariant)
                            )
                            Text(
                                text = if (uiState.isSupportSessionActive) "Support Session Active (Demo)" else "Session Idle",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Text(
                            text = AppViewModel.formatTimer(uiState.supportElapsedSeconds),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }

                    Button(
                        onClick = onToggleSupport,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("toggle_support_session"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (uiState.isSupportSessionActive) statusColors.offline else MaterialTheme.colorScheme.primary,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(
                            imageVector = if (uiState.isSupportSessionActive) Icons.Default.StopCircle else Icons.Default.SupportAgent,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (uiState.isSupportSessionActive) "Stop Support Session" else "Start Approved Session (Demo)",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }

            // Navigation Controls Grid
            Text("Assisted Navigation Actions (Demo)", style = MaterialTheme.typography.titleSmall)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SupportControlButton(
                    label = "Back",
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    enabled = uiState.isSupportSessionActive,
                    onClick = { onTriggerAction("Back Navigation", "Queued global Back action (Accessibility API).") },
                    modifier = Modifier.weight(1f)
                )
                SupportControlButton(
                    label = "Home",
                    icon = Icons.Default.Home,
                    enabled = uiState.isSupportSessionActive,
                    onClick = { onTriggerAction("Home Navigation", "Queued global Home action (Accessibility API).") },
                    modifier = Modifier.weight(1f)
                )
                SupportControlButton(
                    label = "Recents",
                    icon = Icons.Default.Apps,
                    enabled = uiState.isSupportSessionActive,
                    onClick = { onTriggerAction("Recents", "Queued global Recents action (Accessibility API).") },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SupportControlButton(
                    label = "Volume Hint",
                    icon = Icons.Default.VolumeUp,
                    enabled = uiState.isSupportSessionActive,
                    onClick = { onTriggerAction("Volume Prompt", "Sent on-screen audio guide hint.") },
                    modifier = Modifier.weight(1f)
                )
                SupportControlButton(
                    label = "Snapshot",
                    icon = Icons.Default.Screenshot,
                    enabled = uiState.isSupportSessionActive,
                    onClick = { onTriggerAction("Snapshot Request", "Requested owner consent for screenshot.") },
                    modifier = Modifier.weight(1f)
                )
                SupportControlButton(
                    label = "Lock Screen",
                    icon = Icons.Default.Lock,
                    enabled = uiState.isSupportSessionActive,
                    onClick = { onTriggerAction("Lock Action", "Supported only on API 28+ with Accessibility.") },
                    modifier = Modifier.weight(1f)
                )
            }

            // Android Supported vs Restricted Expandable Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { showGuide = !showGuide }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Android Support Limits & Policies", style = MaterialTheme.typography.titleSmall)
                        Icon(
                            imageVector = if (showGuide) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = "Toggle guide"
                        )
                    }
                    AnimatedVisibility(visible = showGuide) {
                        Column(
                            modifier = Modifier.padding(top = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CapabilityRow(true, "Supported: Viewing screen after MediaProjection dialog.")
                            CapabilityRow(true, "Supported: Home, Back, Recents via user-enabled Accessibility.")
                            CapabilityRow(true, "Supported: Highlight hints & owner-approved gestures.")
                            CapabilityRow(false, "Restricted: Silently enabling Accessibility Service.")
                            CapabilityRow(false, "Restricted: Bypassing Android permission popups or lock screen.")
                            CapabilityRow(false, "Restricted: Recording protected banking / DRM apps.")
                        }
                    }
                }
            }

            // Action Log
            if (uiState.supportLogs.isNotEmpty()) {
                Text("Session Action Log", style = MaterialTheme.typography.titleSmall)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        uiState.supportLogs.forEach { log ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(log.actionName, style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        log.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    log.timestamp,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SupportControlButton(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(74.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (enabled) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
        border = BorderStroke(
            1.dp,
            if (enabled) MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
        )
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (enabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
            )
        }
    }
}

@Composable
private fun CapabilityRow(supported: Boolean, text: String) {
    val statusColors = LocalStatusColors.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = if (supported) Icons.Default.CheckCircle else Icons.Default.NotInterested,
            contentDescription = null,
            tint = if (supported) statusColors.online else statusColors.offline,
            modifier = Modifier.padding(top = 1.dp).size(16.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
