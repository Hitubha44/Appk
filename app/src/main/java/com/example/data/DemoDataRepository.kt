package com.example.data

import kotlin.random.Random

object DemoDataRepository {

    fun initialDevices(): List<DeviceItem> = listOf(
        DeviceItem(
            id = "dev_pixel_8",
            name = "Home Desk Phone",
            model = "Pixel 8 Pro",
            androidVersion = "Android 15",
            role = DeviceRole.SHARING,
            isOnline = true,
            batteryPercent = 84,
            isCharging = true,
            lastSeen = "Active now",
            connectionQuality = ConnectionQuality.EXCELLENT,
            temperatureCelsius = 31.4f,
            networkType = "Wi-Fi 6",
            screenSharePermitted = true,
            accessibilityEnabled = false,
            batteryHistory = listOf(62f, 65f, 68f, 71f, 75f, 79f, 82f, 84f),
            isDemoData = true
        ),
        DeviceItem(
            id = "dev_galaxy_s24",
            name = "Travel Backup",
            model = "Galaxy S24",
            androidVersion = "Android 14",
            role = DeviceRole.SHARING,
            isOnline = true,
            batteryPercent = 52,
            isCharging = false,
            lastSeen = "2 min ago",
            connectionQuality = ConnectionQuality.GOOD,
            temperatureCelsius = 33.8f,
            networkType = "5G",
            screenSharePermitted = true,
            accessibilityEnabled = true,
            batteryHistory = listOf(78f, 74f, 69f, 65f, 61f, 58f, 55f, 52f),
            isDemoData = true
        ),
        DeviceItem(
            id = "dev_oneplus_12",
            name = "Shop Display Unit",
            model = "OnePlus 12R",
            androidVersion = "Android 14",
            role = DeviceRole.SHARING,
            isOnline = false,
            batteryPercent = 27,
            isCharging = false,
            lastSeen = "38 min ago",
            connectionQuality = ConnectionQuality.OFFLINE,
            temperatureCelsius = 28.5f,
            networkType = "Disconnected",
            screenSharePermitted = false,
            accessibilityEnabled = false,
            batteryHistory = listOf(51f, 46f, 42f, 38f, 35f, 32f, 29f, 27f),
            isDemoData = true
        )
    )

    fun initialActivityLogs(): List<ActivityLogItem> = listOf(
        ActivityLogItem(
            id = "log_1",
            title = "Screen preview started (Demo)",
            deviceName = "Home Desk Phone",
            timestamp = "Today, 10:14 AM",
            detail = "Explicit consent banner reviewed. Preview mode active.",
            category = ActivityCategory.SESSION,
            outcome = ActivityOutcome.ACTIVE,
            duration = "04:12"
        ),
        ActivityLogItem(
            id = "log_2",
            title = "Battery telemetry updated",
            deviceName = "Travel Backup",
            timestamp = "Today, 09:58 AM",
            detail = "52% discharging • Network 5G (Demo snapshot).",
            category = ActivityCategory.PERMISSION,
            outcome = ActivityOutcome.INFO
        ),
        ActivityLogItem(
            id = "log_3",
            title = "Single-use pairing code expired",
            deviceName = "Unpaired slot",
            timestamp = "Today, 09:30 AM",
            detail = "Code #401829 automatically expired after 5 minutes.",
            category = ActivityCategory.SECURITY,
            outcome = ActivityOutcome.COMPLETED
        ),
        ActivityLogItem(
            id = "log_4",
            title = "Device authorized by owner",
            deviceName = "Galaxy S24",
            timestamp = "Yesterday, 07:42 PM",
            detail = "QR pairing confirmed on both devices (Demo record).",
            category = ActivityCategory.PAIRING,
            outcome = ActivityOutcome.ALLOWED
        ),
        ActivityLogItem(
            id = "log_5",
            title = "Remote support ended",
            deviceName = "Shop Display Unit",
            timestamp = "Yesterday, 04:18 PM",
            detail = "Owner tapped Stop Support button.",
            category = ActivityCategory.SESSION,
            outcome = ActivityOutcome.COMPLETED,
            duration = "08:45"
        )
    )

    fun initialRecordings(): List<RecordingItem> = listOf(
        RecordingItem(
            id = "rec_1",
            deviceName = "Home Desk Phone",
            fileName = "demo_support_clip_01.mp4",
            recordedAt = "Yesterday, 06:15 PM",
            durationLabel = "01:24",
            sizeLabel = "14.2 MB",
            resolution = "720p",
            isLocalOnly = true,
            isDemoData = true
        ),
        RecordingItem(
            id = "rec_2",
            deviceName = "Travel Backup",
            fileName = "demo_setup_walkthrough.mp4",
            recordedAt = "Dec 21, 11:02 AM",
            durationLabel = "02:51",
            sizeLabel = "28.6 MB",
            resolution = "1080p",
            isLocalOnly = true,
            isDemoData = true
        )
    )

    fun initialPermissions(): List<PermissionSummary> = listOf(
        PermissionSummary(
            id = "perm_camera",
            title = "Camera (QR Pairing Scanner)",
            statusLabel = "Phase 2 Active",
            description = "Used only when scanning a pairing QR code. Manual 6-digit entry always available.",
            isGranted = true,
            phaseNote = "Requested at runtime only when opening the scanner."
        ),
        PermissionSummary(
            id = "perm_projection",
            title = "Screen Capture (MediaProjection)",
            statusLabel = "Phase 5",
            description = "Always requests explicit Android system dialog before each capture session.",
            isGranted = false,
            phaseNote = "Foreground notification mandatory while sharing."
        ),
        PermissionSummary(
            id = "perm_accessibility",
            title = "Accessibility Service (Optional)",
            statusLabel = "Phase 7",
            description = "Strictly user-enabled in Android Settings for approved support gestures.",
            isGranted = false,
            phaseNote = "Never enabled silently or hidden."
        ),
        PermissionSummary(
            id = "perm_notifications",
            title = "Foreground Service Notice",
            statusLabel = "Planned",
            description = "Displays a persistent bar so the owner always knows when sharing is active.",
            isGranted = true,
            phaseNote = "Core transparency safeguard."
        )
    )

    fun initialRoadmap(): List<RoadmapPhase> = listOf(
        RoadmapPhase(1, "App UI & Navigation", "13-screen dark/light Compose UI.", isCompleted = true, isCurrent = false),
        RoadmapPhase(2, "Firebase Auth & Secure Pairing", "Google Sign-In, Firestore devices, dual-approval QR pairing & rules.", isCompleted = true, isCurrent = true),
        RoadmapPhase(3, "Live Multi-Device Sync", "Extended device groups, push alerts & remote session invites.", isCompleted = false, isCurrent = false),
        RoadmapPhase(4, "Continuous Battery Telemetry", "Background battery trend history via WorkManager / listeners.", isCompleted = false, isCurrent = false),
        RoadmapPhase(5, "MediaProjection Screen Capture", "User-approved screen capture with persistent notification.", isCompleted = false, isCurrent = false),
        RoadmapPhase(6, "WebRTC Live Streaming", "Encrypted low-latency peer-to-peer screen stream.", isCompleted = false, isCurrent = false),
        RoadmapPhase(7, "User-Approved Remote Support", "Transparent Accessibility-backed support controls.", isCompleted = false, isCurrent = false),
        RoadmapPhase(8, "Consent-Based Recording", "Local-only MP4 recording with explicit consent dialog.", isCompleted = false, isCurrent = false),
        RoadmapPhase(9, "Security Testing & Hardening", "Session expiration, revocation checks, and rules audit.", isCompleted = false, isCurrent = false),
        RoadmapPhase(10, "APK Build & Installation", "Cloud APK generation and real two-phone testing.", isCompleted = false, isCurrent = false)
    )

    fun generatePairingCode(): String {
        val code = Random.nextInt(100000, 999999)
        return code.toString()
    }
}
