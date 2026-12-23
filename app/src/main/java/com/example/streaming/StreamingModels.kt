package com.example.streaming

import org.webrtc.EglBase
import org.webrtc.VideoTrack

enum class StreamSessionRole {
    NONE,
    VIEWER,
    SHARER
}

enum class LiveStreamPhase(val label: String) {
    IDLE("Idle"),
    REQUESTING("Requesting"),
    AWAITING_CONSENT("Awaiting Approval"),
    CONNECTING("Connecting"),
    LIVE("Live"),
    RECONNECTING("Reconnecting"),
    STOPPED("Stopped"),
    ERROR("Error")
}

data class StreamRuntimeState(
    val activeSessionId: String? = null,
    val role: StreamSessionRole = StreamSessionRole.NONE,
    val phase: LiveStreamPhase = LiveStreamPhase.IDLE,
    val peerDeviceId: String = "",
    val peerDeviceName: String = "",
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val remoteVideoTrack: VideoTrack? = null,
    val eglBaseContext: EglBase.Context? = null,
    val isForegroundServiceActive: Boolean = false
)
