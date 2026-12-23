package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.MainUiState
import com.example.ui.components.SubScreenTopBar
import com.example.ui.theme.LocalStatusColors

@Composable
fun SecuritySettingsScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onSetDarkTheme: (Boolean) -> Unit,
    onSetAppLock: (Boolean) -> Unit,
    onSetRequireConsent: (Boolean) -> Unit,
    onSetAutoTerminate: (Int) -> Unit,
    onRevokeAllSessions: () -> Unit
) {
    val statusColors = LocalStatusColors.current
    var showRevokeAllDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SubScreenTopBar(
                title = "Security Settings",
                subtitle = "PRIVACY & PERMISSION CONTROLS",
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
            // Controls Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("App & Session Controls", style = MaterialTheme.typography.titleSmall)
                    ToggleSettingRow(
                        title = "Dark Navy Theme",
                        subtitle = "Switch between dark navy and light mode.",
                        checked = uiState.isDarkTheme,
                        onCheckedChange = onSetDarkTheme,
                        testTag = "security_theme_switch"
                    )
                    ToggleSettingRow(
                        title = "Owner App Lock (Planned)",
                        subtitle = "Require device biometrics before opening viewer.",
                        checked = uiState.appLockEnabled,
                        onCheckedChange = onSetAppLock,
                        testTag = "security_applock_switch"
                    )
                    ToggleSettingRow(
                        title = "Explicit Consent Prompts",
                        subtitle = "Always confirm before screen capture or recording.",
                        checked = uiState.requireExplicitConsentPrompt,
                        onCheckedChange = onSetRequireConsent,
                        testTag = "security_consent_switch"
                    )
                }
            }

            // Auto Terminate Timeout
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                        Text("Auto-Terminate Idle Sessions", style = MaterialTheme.typography.titleSmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 15, 30, 60).forEach { minutes ->
                            FilterChip(
                                selected = uiState.autoTerminateMinutes == minutes,
                                onClick = { onSetAutoTerminate(minutes) },
                                label = { Text("${minutes}m") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Permission Checklist
            Text("Android Permissions Overview", style = MaterialTheme.typography.titleSmall)
            uiState.permissions.forEach { perm ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(perm.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            Surface(
                                color = if (perm.isGranted) statusColors.onlineContainer else MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = perm.statusLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (perm.isGranted) statusColors.online else MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(perm.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(perm.phaseNote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    }
                }
            }

            // Zero-Spyware Commitments
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Text("Zero-Spyware Policy", style = MaterialTheme.typography.titleSmall)
                    }
                    PolicyLine("No stealth mode or hidden background icon.")
                    PolicyLine("No covert audio, screen, or camera capture.")
                    PolicyLine("Expiring single-use pairing codes only.")
                    PolicyLine("Zero hardcoded secrets or admin keys in the app.")
                }
            }

            OutlinedButton(
                onClick = { showRevokeAllDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("revoke_all_sessions_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, statusColors.offline.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = statusColors.offline)
            ) {
                Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Terminate All Active Sessions")
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (showRevokeAllDialog) {
        AlertDialog(
            onDismissRequest = { showRevokeAllDialog = false },
            title = { Text("Terminate All Sessions?") },
            text = { Text("This immediately stops any active live preview, remote support session, or recording.") },
            confirmButton = {
                Button(
                    onClick = {
                        showRevokeAllDialog = false
                        onRevokeAllSessions()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = statusColors.offline, contentColor = Color.White)
                ) {
                    Text("Terminate All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRevokeAllDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ToggleSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun PolicyLine(text: String) {
    val statusColors = LocalStatusColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = statusColors.online, modifier = Modifier.size(15.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}
