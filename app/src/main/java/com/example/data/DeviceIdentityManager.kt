package com.example.data

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import java.util.Locale
import java.util.UUID

data class LocalDeviceSnapshot(
    val deviceId: String,
    val name: String,
    val model: String,
    val androidVersion: String,
    val batteryPercent: Int,
    val charging: Boolean,
    val networkType: String
)

class DeviceIdentityManager(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    val deviceId: String by lazy {
        val existing = prefs.getString(KEY_DEVICE_ID, null)
        if (!existing.isNullOrBlank() && existing.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) {
            existing
        } else {
            val generated = "dev_" + UUID.randomUUID().toString().replace("-", "").take(16)
            prefs.edit().putString(KEY_DEVICE_ID, generated).apply()
            generated
        }
    }

    fun getDeviceName(): String {
        val saved = prefs.getString(KEY_DEVICE_NAME, null)
        if (!saved.isNullOrBlank()) return saved.take(60)
        return defaultModelLabel().take(60)
    }

    fun saveDeviceName(name: String) {
        val clean = name.trim().take(60)
        if (clean.isNotEmpty()) {
            prefs.edit().putString(KEY_DEVICE_NAME, clean).apply()
        }
    }

    fun captureSnapshot(): LocalDeviceSnapshot {
        val batteryIntent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val network = readNetworkType()
        val version = "Android ${Build.VERSION.RELEASE ?: "Unknown"}".take(40)

        return LocalDeviceSnapshot(
            deviceId = deviceId,
            name = getDeviceName(),
            model = defaultModelLabel().take(80),
            androidVersion = version,
            batteryPercent = pct,
            charging = charging,
            networkType = network.take(30)
        )
    }

    private fun defaultModelLabel(): String {
        val manufacturer = (Build.MANUFACTURER ?: "Android").trim()
            .replaceFirstChar { it.titlecase(Locale.US) }
        val model = (Build.MODEL ?: "Phone").trim()
        return if (model.startsWith(manufacturer, ignoreCase = true)) {
            model
        } else {
            "$manufacturer $model"
        }
    }

    private fun readNetworkType(): String {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return "Unknown"
        val network = cm.activeNetwork ?: return "Offline"
        val caps = cm.getNetworkCapabilities(network) ?: return "Offline"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }
    }

    companion object {
        private const val PREFS_NAME = "ai_remote_monitor_prefs"
        private const val KEY_DEVICE_ID = "persistent_device_id"
        private const val KEY_DEVICE_NAME = "friendly_device_name"
    }
}
