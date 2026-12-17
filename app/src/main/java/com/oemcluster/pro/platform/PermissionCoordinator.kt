package com.oemcluster.pro.platform

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat

@Immutable
data class PermissionHealth(
    val fineLocation: Boolean,
    val recordAudio: Boolean,
    val vibrate: Boolean,
    val highRateSensors: Boolean,
)

/**
 * İzin durumunu güvenli okur; izin reddedilse dahi fırlatmaz.
 * INTERNET izni manifestte hiç bulunmadığı için burada yer almaz.
 */
fun inspectPermissions(context: Context): PermissionHealth {
    fun granted(permission: String): Boolean = runCatching {
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    val highRate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        granted(Manifest.permission.HIGH_SAMPLING_RATE_SENSORS)
    } else {
        true
    }
    return PermissionHealth(
        fineLocation = granted(Manifest.permission.ACCESS_FINE_LOCATION),
        recordAudio = granted(Manifest.permission.RECORD_AUDIO),
        vibrate = granted(Manifest.permission.VIBRATE),
        highRateSensors = highRate,
    )
}
