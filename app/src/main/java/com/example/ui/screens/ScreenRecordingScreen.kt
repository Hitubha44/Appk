package com.example.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.MainUiState
import com.example.data.RecordingItem
import com.example.ui.AppViewModel
import com.example.ui.components.PhaseNoticeCard
import com.example.ui.components.SubScreenTopBar
import com.example.ui.theme.LocalStatusColors

@Composable
fun ScreenRecordingScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onRequestRecord: () -> Unit,
    onConfirmConsent: () -> Unit,
    onDismissConsent: () -> Unit,
    onDeleteRecording: (String) -> Unit
) {
    val statusColors = LocalStatusColors.current
    var pendingDelete by remember { mutableStateOf<RecordingItem?>(null) }

    val pulse = rememberInfiniteTransition(label = "rec_pulse")
    val recAlpha by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "rec_alpha"
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SubScreenTopBar(
                title = "Screen Recording",
                subtitle = "EXPLICIT CONSENT • LOCAL ONLY",
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                PhaseNoticeCard(
                    title = "Phase 8: Local MP4 Capture",
                    message = "Recordings never upload to the cloud without a separate explicit choice. In Phase 1, this screen previews the consent dialog, live indicator, and local list.",
                    icon = Icons.Default.Security
                )
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        if (uiState.isRecordingActive) statusColors.offline else MaterialTheme.colorScheme.outline
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            color = if (uiState.isRecordingActive) statusColors.offlineContainer else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(50)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .alpha(if (uiState.isRecordingActive) recAlpha else 1f)
                                        .clip(CircleShape)
                                        .background(if (uiState.isRecordingActive) statusColors.offline else MaterialTheme.colorScheme.onSurfaceVariant)
                                )
                                Text(
                                    text = if (uiState.isRecordingActive) "RECORDING • ${AppViewModel.formatTimer(uiState.recordingElapsedSeconds)}" else "READY TO RECORD",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (uiState.isRecordingActive) statusColors.offline else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Text(
                            text = uiState.selectedDevice?.name ?: "Demo Device",
                            style = MaterialTheme.typography.titleMedium
                        )

                        Button(
                            onClick = onRequestRecord,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("recording_toggle_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (uiState.isRecordingActive) statusColors.offline else MaterialTheme.colorScheme.primary,
                                contentColor = Color.White
                            )
                        ) {
                            Icon(
                                imageVector = if (uiState.isRecordingActive) Icons.Default.StopCircle else Icons.Default.FiberManualRecord,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(if (uiState.isRecordingActive) "Stop & Save Locally" else "Start Recording")
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Saved Locally (${uiState.recordings.size})",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            if (uiState.recordings.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(32.dp))
                            Text("No local recordings yet", style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            } else {
                items(uiState.recordings, key = { it.id }) { item ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Videocam, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.fileName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${item.deviceName} • ${item.durationLabel} • ${item.sizeLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${item.recordedAt} • Local only (Demo)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            IconButton(
                                onClick = { pendingDelete = item },
                                modifier = Modifier.testTag("delete_recording_${item.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Delete recording",
                                    tint = statusColors.offline
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(10.dp)) }
        }
    }

    if (uiState.showRecordingConsentDialog) {
        AlertDialog(
            onDismissRequest = onDismissConsent,
            icon = { Icon(Icons.Default.Security, contentDescription = null, tint = MaterialTheme.colorScheme.secondary) },
            title = { Text("Explicit Recording Consent") },
            text = {
                Text(
                    "Do you approve recording this session? A visible recording indicator will stay active the entire time, and the file will only be saved locally on this device (never uploaded automatically)."
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmConsent,
                    modifier = Modifier.testTag("consent_confirm_record")
                ) {
                    Text("Approve & Record")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissConsent) {
                    Text("Decline")
                }
            }
        )
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete Recording?") },
            text = { Text("Delete \"${target.fileName}\" from local storage list?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteRecording(target.id)
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = statusColors.offline, contentColor = Color.White)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}
