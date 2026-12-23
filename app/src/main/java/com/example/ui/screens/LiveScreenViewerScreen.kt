package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.MainUiState
import com.example.data.StreamQualityPreset
import com.example.data.StreamSessionDoc
import com.example.streaming.LiveStreamPhase
import com.example.streaming.StreamSessionRole
import com.example.ui.components.PhaseNoticeCard
import com.example.ui.components.PulsingStatusDot
import com.example.ui.theme.LocalStatusColors
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

@Composable
fun LiveScreenViewerScreen(
    uiState: MainUiState,
    onSelectDevice: (String) -> Unit,
    onRequestStream: () -> Unit,
    onStopStream: () -> Unit,
    onAcceptShareRequest: (StreamSessionDoc) -> Unit,
    onDeclineShareRequest: (StreamSessionDoc) -> Unit,
    onSelectQuality: (StreamQualityPreset) -> Unit,
    onOpenSupport: () -> Unit,
    onOpenRecording: () -> Unit
) {
    val statusColors = LocalStatusColors.current
    val device = uiState.selectedDevice
    val runtime = uiState.streamRuntime
    val isSelfDevice = device?.id == uiState.currentDeviceId
    val isStreamingActive = runtime.activeSessionId != null &&
        runtime.phase in listOf(
            LiveStreamPhase.REQUESTING,
            LiveStreamPhase.AWAITING_CONSENT,
            LiveStreamPhase.CONNECTING,
            LiveStreamPhase.LIVE,
            LiveStreamPhase.RECONNECTING
        )
    val isSharerActive = isStreamingActive && runtime.role == StreamSessionRole.SHARER
    val badgeColor = when (runtime.phase) {
        LiveStreamPhase.LIVE -> statusColors.online
        LiveStreamPhase.REQUESTING, LiveStreamPhase.AWAITING_CONSENT, LiveStreamPhase.CONNECTING, LiveStreamPhase.RECONNECTING -> statusColors.warning
        LiveStreamPhase.ERROR -> statusColors.offline
        else -> MaterialTheme.colorScheme.secondary
    }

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
            Column(modifier = Modifier.weight(1f)) {
                Text("Live Screen Viewer", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "MediaProjection + WebRTC • Firestore Signaling",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                color = badgeColor.copy(alpha = 0.16f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.5f))
            ) {
                Text(
                    text = runtime.phase.label.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeColor,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }

        // Incoming Share Request Banner if another paired phone is waiting right now
        val incoming = uiState.pendingShareRequest
        if (incoming != null && !isSharerActive) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.secondary)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${incoming.viewerDeviceName} requested your screen",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = "Approve to open Android's official MediaProjection dialog and start a persistent foreground notification.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onAcceptShareRequest(incoming) },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("live_approve_share_request"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.ScreenShare, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share Screen")
                        }
                        OutlinedButton(
                            onClick = { onDeclineShareRequest(incoming) },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("live_decline_share_request"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Decline")
                        }
                    }
                }
            }
        }

        // Error Banner
        if (runtime.errorMessage != null) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                    Text(
                        text = runtime.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        // Device Selector Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            uiState.devices.forEach { d ->
                val chipLabel = if (d.id == uiState.currentDeviceId) "${d.name} (This phone)" else d.name
                FilterChip(
                    selected = d.id == device?.id,
                    onClick = { onSelectDevice(d.id) },
                    label = { Text(chipLabel) },
                    leadingIcon = { PulsingStatusDot(isOnline = d.isOnline, size = 7.dp) }
                )
            }
        }

        // Live WebRTC Viewport Frame
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF060C18)),
            border = BorderStroke(
                1.5.dp,
                if (runtime.phase == LiveStreamPhase.LIVE) statusColors.online.copy(alpha = 0.7f)
                else MaterialTheme.colorScheme.outline
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(370.dp),
                contentAlignment = Alignment.Center
            ) {
                val remoteTrack = runtime.remoteVideoTrack
                val eglContext = runtime.eglBaseContext

                if (runtime.role == StreamSessionRole.VIEWER && remoteTrack != null && eglContext != null) {
                    WebRtcVideoSurface(
                        videoTrack = remoteTrack,
                        eglBaseContext = eglContext,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(22.dp))
                    )
                    // Top HUD Overlay
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = Color(0xCC070D19),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, statusColors.online.copy(alpha = 0.6f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(statusColors.online))
                                Text("WEBRTC LIVE", style = MaterialTheme.typography.labelSmall, color = statusColors.online)
                            }
                        }
                        Surface(color = Color(0xCC070D19), shape = RoundedCornerShape(50)) {
                            Text(
                                text = uiState.qualityPreset.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF00E5FF),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                } else if (isSharerActive) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.radialGradient(listOf(Color(0xFF1A2438), Color(0xFF060C18))))
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.ScreenShare,
                            contentDescription = "Screen sharing active",
                            tint = statusColors.online,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "Sharing Your Screen Live",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color(0xFFF0F6FF)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Streaming securely to ${runtime.peerDeviceName}. Pull down your notification shade anytime to tap Stop Sharing.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF8FA5C6),
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.radialGradient(listOf(Color(0xFF10203A), Color(0xFF060C18))))
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        when (runtime.phase) {
                            LiveStreamPhase.REQUESTING,
                            LiveStreamPhase.AWAITING_CONSENT,
                            LiveStreamPhase.CONNECTING,
                            LiveStreamPhase.RECONNECTING -> {
                                CircularProgressIndicator(color = Color(0xFF00E5FF))
                                Spacer(Modifier.height(14.dp))
                                Text(
                                    text = runtime.phase.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color(0xFFF0F6FF)
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = runtime.statusMessage ?: "Negotiating WebRTC connection...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF8FA5C6),
                                    textAlign = TextAlign.Center
                                )
                            }
                            else -> {
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(22.dp))
                                        .border(1.dp, Color(0xFF28426B), RoundedCornerShape(22.dp))
                                        .background(Color(0xFF0E1B31)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Cast,
                                        contentDescription = null,
                                        tint = Color(0xFF00E5FF),
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                                Spacer(Modifier.height(14.dp))
                                Text(
                                    text = when {
                                        device == null -> "No paired device selected"
                                        isSelfDevice -> "This is your current phone"
                                        !device.isOnline -> "${device.name} is offline"
                                        else -> "Ready to stream ${device.name}"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color(0xFFF0F6FF)
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = when {
                                        isSelfDevice -> "Select another paired Android phone above to view its live screen, or approve incoming requests here."
                                        else -> runtime.statusMessage
                                            ?: "Tap Request Live Screen to send an authenticated WebRTC request. The other phone must approve Android's screen-capture prompt."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF8FA5C6),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }

        // Primary Start / Stop Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    if (isStreamingActive) onStopStream() else onRequestStream()
                },
                enabled = isStreamingActive || (device?.isOnline == true && !isSelfDevice),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("toggle_live_preview_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isStreamingActive) statusColors.offline else MaterialTheme.colorScheme.primary,
                    contentColor = Color.White
                )
            ) {
                Icon(
                    imageVector = if (isStreamingActive) Icons.Default.StopCircle else Icons.Default.Cast,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(if (isStreamingActive) "Stop Sharing" else "Request Live Screen")
            }
            OutlinedButton(
                onClick = onRequestStream,
                enabled = !isStreamingActive && device?.isOnline == true && !isSelfDevice,
                modifier = Modifier.height(50.dp).testTag("reconnect_preview_button"),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 16.dp)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Retry live stream", modifier = Modifier.size(18.dp))
            }
        }

        // Connection Telemetry Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MiniMetricCard("State", runtime.phase.label, Icons.Default.Wifi, Modifier.weight(1f))
            MiniMetricCard("Role", if (runtime.role == StreamSessionRole.NONE) "Ready" else runtime.role.name, Icons.Default.Cast, Modifier.weight(1f))
            MiniMetricCard("Target", uiState.qualityPreset.label, Icons.Default.Wifi, Modifier.weight(1f))
        }

        // Adaptive Resolution Selector
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Adaptive Video Quality", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StreamQualityPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = uiState.qualityPreset == preset,
                            onClick = { onSelectQuality(preset) },
                            label = { Text(preset.label) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Quick Support / Recording buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onOpenSupport,
                modifier = Modifier.weight(1f).height(48.dp).testTag("live_open_support"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.SupportAgent, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Remote Support")
            }
            OutlinedButton(
                onClick = onOpenRecording,
                modifier = Modifier.weight(1f).height(48.dp).testTag("live_open_recording"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Record Screen")
            }
        }

        PhaseNoticeCard(
            title = "Consent-First Foreground Streaming",
            message = "Android always displays the official screen-capture prompt before MediaProjection starts, plus a non-dismissible notification with a one-tap Stop Sharing button. Note: testing live peer-to-peer streaming requires two physical Android devices.",
            icon = Icons.Default.NotificationsActive
        )
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun WebRtcVideoSurface(
    videoTrack: VideoTrack,
    eglBaseContext: EglBase.Context,
    modifier: Modifier = Modifier
) {
    val rendererHolder = androidx.compose.runtime.remember { arrayOfNulls<SurfaceViewRenderer>(1) }
    DisposableEffect(videoTrack, eglBaseContext) {
        onDispose {
            rendererHolder[0]?.let { renderer ->
                try {
                    videoTrack.removeSink(renderer)
                } catch (_: Exception) {
                }
                try {
                    renderer.release()
                } catch (_: Exception) {
                }
            }
            rendererHolder[0] = null
        }
    }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            SurfaceViewRenderer(ctx).apply {
                init(eglBaseContext, null)
                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FIT)
                setEnableHardwareScaler(true)
                videoTrack.addSink(this)
                rendererHolder[0] = this
            }
        }
    )
}

@Composable
private fun MiniMetricCard(
    label: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
            Text(value, style = MaterialTheme.typography.titleSmall)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
