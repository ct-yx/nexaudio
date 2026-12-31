package com.freebuds.controller.nativeui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.freebuds.controller.bluetooth.hasBluetoothConnectPermission

internal class AndroidPermissions(private val activity: Activity) {
    private val usesNearbyDevices: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    private val discoveryPermissions: List<String>
        get() = if (usesNearbyDevices) {
            listOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
        } else {
            listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    fun snapshot(): NativePermissionSnapshot = NativePermissionSnapshot(
        canConnect = activity.hasBluetoothConnectPermission(),
        canScan = discoveryPermissions.all(::granted),
        usesNearbyDevices = usesNearbyDevices,
        notificationsEnabled = NotificationManagerCompat.from(activity).areNotificationsEnabled(),
    )

    fun requestDiscovery() = request(discoveryPermissions)

    fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !granted(Manifest.permission.POST_NOTIFICATIONS)
        ) {
            request(listOf(Manifest.permission.POST_NOTIFICATIONS))
        } else {
            activity.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName)
            })
        }
    }

    fun openAppSettings() {
        val appUri = Uri.fromParts("package", activity.packageName, null)
        activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, appUri))
    }

    private fun request(permissions: List<String>) {
        val missing = permissions.filterNot(::granted)
        if (missing.isNotEmpty()) {
            activity.requestPermissions(missing.toTypedArray(), REQUEST_CODE)
        }
    }

    private fun granted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(activity, permission) == PackageManager.PERMISSION_GRANTED

    companion object {
        const val REQUEST_CODE = 1001
    }
}

data class NativePermissionSnapshot(
    val canConnect: Boolean,
    val canScan: Boolean,
    val usesNearbyDevices: Boolean,
    val notificationsEnabled: Boolean,
)
