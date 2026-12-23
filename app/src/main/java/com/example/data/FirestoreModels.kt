package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val preferredRole: String = DeviceRole.VIEWER.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RegisteredDeviceDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val model: String = "",
    val androidVersion: String = "",
    val role: String = DeviceRole.SHARING.name,
    val online: Boolean = false,
    val authorized: Boolean = true,
    val batteryPercent: Long = 0L,
    val charging: Boolean = false,
    val networkType: String = "Unknown",
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PairingSessionDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val pairingCode: String = "",
    val hostDeviceId: String = "",
    val hostDeviceName: String = "",
    val targetRole: String = DeviceRole.SHARING.name,
    val scannerDeviceId: String? = null,
    val scannerDeviceName: String? = null,
    val hostApproved: Boolean = false,
    val scannerApproved: Boolean = false,
    val status: String = "WAITING",
    val expiresAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ActivityLogDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val deviceName: String = "",
    val detail: String = "",
    val category: String = ActivityCategory.SECURITY.name,
    val outcome: String = ActivityOutcome.INFO.name,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StreamSessionDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val viewerDeviceId: String = "",
    val viewerDeviceName: String = "",
    val sharerDeviceId: String = "",
    val sharerDeviceName: String = "",
    val status: String = "REQUESTED",
    val qualityPreset: String = StreamQualityPreset.AUTO.name,
    val offerSdp: String? = null,
    val answerSdp: String? = null,
    val errorMessage: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class IceCandidateDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sdpMid: String = "",
    val sdpMLineIndex: Long = 0L,
    val candidate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

fun RegisteredDeviceDoc.toDeviceItem(nowMs: Long = System.currentTimeMillis()): DeviceItem {
    val lastSeenMs = lastSeenAt?.toDate()?.time ?: 0L
    val recentlyActive = online && (nowMs - lastSeenMs) <= 180_000L
    val parsedRole = enumValues<DeviceRole>().firstOrNull { it.name == role } ?: DeviceRole.SHARING
    val lastSeenText = when {
        lastSeenMs == 0L -> "Just now"
        recentlyActive -> "Active now"
        else -> formatRelativeTime(nowMs - lastSeenMs)
    }
    val pct = batteryPercent.toInt().coerceIn(0, 100)
    return DeviceItem(
        id = id,
        name = name,
        model = model,
        androidVersion = androidVersion,
        role = parsedRole,
        isOnline = recentlyActive && authorized,
        batteryPercent = pct,
        isCharging = charging,
        lastSeen = lastSeenText,
        connectionQuality = if (recentlyActive && authorized) ConnectionQuality.GOOD else ConnectionQuality.OFFLINE,
        temperatureCelsius = 30.0f,
        networkType = if (recentlyActive && authorized) networkType else "Disconnected",
        screenSharePermitted = authorized,
        accessibilityEnabled = false,
        batteryHistory = listOf(pct.toFloat(), pct.toFloat()),
        isDemoData = false
    )
}

fun ActivityLogDoc.toActivityLogItem(): ActivityLogItem {
    val cat = enumValues<ActivityCategory>().firstOrNull { it.name == category } ?: ActivityCategory.SECURITY
    val out = enumValues<ActivityOutcome>().firstOrNull { it.name == outcome } ?: ActivityOutcome.INFO
    val ts = createdAt?.toDate()?.time ?: System.currentTimeMillis()
    val diff = (System.currentTimeMillis() - ts).coerceAtLeast(0L)
    return ActivityLogItem(
        id = id,
        title = title,
        deviceName = deviceName,
        timestamp = if (diff < 60_000L) "Just now" else formatRelativeTime(diff),
        detail = detail,
        category = cat,
        outcome = out
    )
}

private fun formatRelativeTime(diffMs: Long): String {
    val secs = diffMs / 1000L
    return when {
        secs < 60L -> "Just now"
        secs < 3600L -> "${secs / 60L} min ago"
        secs < 86_400L -> "${secs / 3600L} hr ago"
        else -> "${secs / 86_400L} d ago"
    }
}
