package com.example.data

enum class DeviceRole(val label: String) {
    VIEWER("Viewer"),
    SHARING("Sharing"),
    BOTH("Viewer & Sharing")
}

enum class ConnectionQuality(val label: String, val latencyMs: Int, val bitrateMbps: String, val resolution: String) {
    EXCELLENT("Excellent", 28, "4.2 Mbps", "1080p"),
    GOOD("Good", 54, "2.8 Mbps", "720p"),
    FAIR("Fair", 118, "1.3 Mbps", "540p"),
    OFFLINE("Offline", 0, "0.0 Mbps", "—")
}

enum class StreamQualityPreset(val label: String, val resolution: String, val bitrate: String) {
    AUTO("Auto", "Adaptive", "1.5–4.5 Mbps"),
    HD_720("720p", "1280 × 720", "2.6 Mbps"),
    FHD_1080("1080p", "1920 × 1080", "4.4 Mbps")
}

enum class ActivityCategory(val label: String) {
    SESSION("Sessions"),
    PAIRING("Pairing"),
    SECURITY("Security"),
    PERMISSION("Permissions")
}

enum class ActivityOutcome(val label: String) {
    ALLOWED("Approved"),
    ACTIVE("Active"),
    COMPLETED("Completed"),
    REVOKED("Revoked"),
    INFO("Notice")
}

data class DeviceItem(
    val id: String,
    val name: String,
    val model: String,
    val androidVersion: String,
    val role: DeviceRole,
    val isOnline: Boolean,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val lastSeen: String,
    val connectionQuality: ConnectionQuality,
    val temperatureCelsius: Float,
    val networkType: String,
    val screenSharePermitted: Boolean,
    val accessibilityEnabled: Boolean,
    val batteryHistory: List<Float>,
    val isDemoData: Boolean = true
)

data class ActivityLogItem(
    val id: String,
    val title: String,
    val deviceName: String,
    val timestamp: String,
    val detail: String,
    val category: ActivityCategory,
    val outcome: ActivityOutcome,
    val duration: String? = null
)

data class RecordingItem(
    val id: String,
    val deviceName: String,
    val fileName: String,
    val recordedAt: String,
    val durationLabel: String,
    val sizeLabel: String,
    val resolution: String,
    val isLocalOnly: Boolean = true,
    val isDemoData: Boolean = true
)

data class SupportActionLog(
    val id: String,
    val actionName: String,
    val detail: String,
    val timestamp: String
)

data class PermissionSummary(
    val id: String,
    val title: String,
    val statusLabel: String,
    val description: String,
    val isGranted: Boolean,
    val phaseNote: String
)

data class RoadmapPhase(
    val number: Int,
    val title: String,
    val description: String,
    val isCompleted: Boolean,
    val isCurrent: Boolean
)

data class UserProfileState(
    val displayName: String,
    val email: String,
    val preferredRole: DeviceRole,
    val isSignedInDemo: Boolean
)

data class MainUiState(
    val isDarkTheme: Boolean = true,
    val userProfile: UserProfileState = UserProfileState(
        displayName = "Owner",
        email = "",
        preferredRole = DeviceRole.VIEWER,
        isSignedInDemo = false
    ),
    val currentDeviceId: String = "",
    val currentDeviceName: String = "",
    val isLoadingDevices: Boolean = true,
    val isPairingBusy: Boolean = false,
    val cloudError: String? = null,
    val devices: List<DeviceItem> = emptyList(),
    val selectedDeviceId: String = "",
    val activityLogs: List<ActivityLogItem> = emptyList(),
    val selectedActivityFilter: ActivityCategory? = null,
    val recordings: List<RecordingItem> = emptyList(),
    val permissions: List<PermissionSummary> = emptyList(),
    val roadmapPhases: List<RoadmapPhase> = emptyList(),
    // Real dual-approval pairing state
    val pairingCode: String = "",
    val pairingRole: DeviceRole = DeviceRole.SHARING,
    val pairingSecondsRemaining: Int = 0,
    val pairingSessions: List<PairingSessionDoc> = emptyList(),
    val activeHostPairing: PairingSessionDoc? = null,
    // Live screen WebRTC signaling state (Phase 3)
    val isLivePreviewActive: Boolean = false,
    val isReconnecting: Boolean = false,
    val qualityPreset: StreamQualityPreset = StreamQualityPreset.AUTO,
    val streamSessions: List<StreamSessionDoc> = emptyList(),
    val streamRuntime: com.example.streaming.StreamRuntimeState = com.example.streaming.StreamRuntimeState(),
    val pendingShareRequest: StreamSessionDoc? = null,
    // Remote support UI preview state (Phase 7)
    val isSupportSessionActive: Boolean = false,
    val supportElapsedSeconds: Int = 0,
    val supportLogs: List<SupportActionLog> = emptyList(),
    // Screen recording consent state (Phase 8)
    val isRecordingActive: Boolean = false,
    val recordingElapsedSeconds: Int = 0,
    val showRecordingConsentDialog: Boolean = false,
    // Security preferences
    val appLockEnabled: Boolean = true,
    val requireExplicitConsentPrompt: Boolean = true,
    val autoTerminateMinutes: Int = 15,
    val snackbarMessage: String? = null
) {
    val selectedDevice: DeviceItem?
        get() = devices.firstOrNull { it.id == selectedDeviceId } ?: devices.firstOrNull()

    val onlineCount: Int
        get() = devices.count { it.isOnline }

    val offlineCount: Int
        get() = devices.count { !it.isOnline }

    val pendingPairingApprovals: List<PairingSessionDoc>
        get() = pairingSessions.filter {
            it.status in listOf("WAITING", "SCANNED") &&
                it.expiresAtMs > System.currentTimeMillis()
        }
}
