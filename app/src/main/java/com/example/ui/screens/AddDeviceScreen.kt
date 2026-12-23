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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DeviceRole
import com.example.data.MainUiState
import com.example.ui.AppViewModel
import com.example.ui.components.PhaseNoticeCard
import com.example.ui.components.QrMatrixCanvas
import com.example.ui.components.SubScreenTopBar
import com.example.ui.theme.LocalStatusColors

@Composable
fun AddDeviceScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onSelectRole: (DeviceRole) -> Unit,
    onCreatePairingSession: () -> Unit,
    onApproveAsHost: (String) -> Unit,
    onRejectPairing: (String) -> Unit,
    onOpenScanner: () -> Unit,
    onCodeCopied: () -> Unit
) {
    val statusColors = LocalStatusColors.current
    val clipboardManager = LocalClipboardManager.current
    val scrollState = rememberScrollState()
    val activeSession = uiState.activeHostPairing
    val code = uiState.pairingCode
    val formattedCode = if (code.length == 6) code.chunked(3).joinToString(" ") else "••• •••"
    val expired = code.isNotBlank() && uiState.pairingSecondsRemaining == 0 && activeSession?.status != "APPROVED"

    LaunchedEffect(Unit) {
        if (uiState.pairingCode.isBlank() && !uiState.isPairingBusy) {
            onCreatePairingSession()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SubScreenTopBar(
                title = "Add New Device",
                subtitle = "DUAL-APPROVAL QR PAIRING • FIRESTORE",
                onBack = onBack
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            PhaseNoticeCard(
                title = "Secure Two-Device Pairing",
                message = "Scan this real QR code from your second Android phone signed into the same Google account. Both devices must explicitly tap Approve before pairing completes.",
                icon = Icons.Default.QrCode2
            )

            // Role selector
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Select Role for the New Phone", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(DeviceRole.SHARING, DeviceRole.VIEWER).forEach { role ->
                            FilterChip(
                                selected = uiState.pairingRole == role,
                                onClick = { onSelectRole(role) },
                                label = { Text(role.label) },
                                modifier = Modifier.weight(1f).testTag("role_chip_${role.name.lowercase()}")
                            )
                        }
                    }
                    Text(
                        text = "Tap New Code after changing role to generate a matching single-use session.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Live Scannable QR Code Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (uiState.isPairingBusy && code.isBlank()) {
                        CircularProgressIndicator()
                        Text("Creating secure Firestore pairing session...", style = MaterialTheme.typography.bodySmall)
                    } else if (code.length == 6) {
                        QrMatrixCanvas(code = code)
                    }

                    // Live Pairing Status Pill
                    if (activeSession?.status == "APPROVED") {
                        Surface(color = statusColors.onlineContainer, shape = RoundedCornerShape(50)) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = statusColors.online, modifier = Modifier.size(16.dp))
                                Text("Paired & Approved by Both Devices!", style = MaterialTheme.typography.labelSmall, color = statusColors.online)
                            }
                        }
                    } else {
                        Surface(
                            color = if (expired) statusColors.offlineContainer else statusColors.onlineContainer,
                            shape = RoundedCornerShape(50)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Timer,
                                    contentDescription = null,
                                    tint = if (expired) statusColors.offline else statusColors.online,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (expired) "Code expired — tap New Code"
                                    else "Expires in ${AppViewModel.formatTimer(uiState.pairingSecondsRemaining)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (expired) statusColors.offline else statusColors.online
                                )
                            }
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("6-DIGIT PAIRING CODE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = formattedCode,
                                style = MaterialTheme.typography.displaySmall.copy(letterSpacing = 6.sp),
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }

                    // Dual-Approval Live Checklist
                    if (activeSession != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Dual-Device Approval Status", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    text = "• Scanning device: ${if (activeSession.scannerApproved) "Approved (${activeSession.scannerDeviceName ?: "Phone 2"})" else "Waiting for scan..."}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (activeSession.scannerApproved) statusColors.online else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "• This host device: ${if (activeSession.hostApproved) "Approved" else "Waiting for your approval"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (activeSession.hostApproved) statusColors.online else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (activeSession.status in listOf("WAITING", "SCANNED") && !activeSession.hostApproved) {
                                    Spacer(Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { onApproveAsHost(code) },
                                            enabled = !uiState.isPairingBusy,
                                            modifier = Modifier.weight(1f).height(48.dp).testTag("host_approve_pairing"),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text("Approve Pairing")
                                        }
                                        OutlinedButton(
                                            onClick = { onRejectPairing(code) },
                                            enabled = !uiState.isPairingBusy,
                                            modifier = Modifier.weight(1f).height(48.dp),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text("Decline")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (code.isNotBlank()) {
                                    clipboardManager.setText(AnnotatedString(code))
                                    onCodeCopied()
                                }
                            },
                            enabled = code.length == 6,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("copy_pairing_code"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy")
                        }
                        OutlinedButton(
                            onClick = onCreatePairingSession,
                            enabled = !uiState.isPairingBusy,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("regenerate_pairing_code"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("New Code")
                        }
                    }
                }
            }

            Button(
                onClick = onOpenScanner,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("open_qr_scanner_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White
                )
            ) {
                Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Scan QR from Another Phone", style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
