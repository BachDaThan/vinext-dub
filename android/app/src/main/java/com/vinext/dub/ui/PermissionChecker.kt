package com.vinext.dub.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat

data class PermissionStatus(
    val overlayGranted: Boolean,
    val recordAudioGranted: Boolean,
    val notificationGranted: Boolean,
    val batteryUnrestricted: Boolean
) {
    fun allGranted(): Boolean =
        overlayGranted && recordAudioGranted && notificationGranted && batteryUnrestricted
}

object PermissionChecker {

    fun check(context: Context): PermissionStatus {
        val overlay = Settings.canDrawOverlays(context)
        val audio = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val battery = pm.isIgnoringBatteryOptimizations(context.packageName)

        return PermissionStatus(
            overlayGranted = overlay,
            recordAudioGranted = audio,
            notificationGranted = notification,
            batteryUnrestricted = battery
        )
    }
}
