package com.freebuds.controller.ui

import android.app.Activity
import android.content.Intent
import com.freebuds.controller.nativeui.AndroidPermissions
import com.freebuds.controller.nativeui.AndroidWallpaper
import com.freebuds.controller.nativeui.NativeUiBridge
import com.freebuds.controller.service.BluetoothService
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine

/** Flutter host for the new presentation layer. */
class MainActivity : FlutterActivity() {
    private var nativeUiBridge: NativeUiBridge? = null
    private var canConnectBluetooth = false

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        nativeUiBridge = NativeUiBridge(this, flutterEngine)
    }

    override fun onResume() {
        super.onResume()
        nativeUiBridge?.nativeController?.setAppInForeground(true)
        refreshPermissions(startConnectionOnResume = true)
    }

    override fun onPause() {
        nativeUiBridge?.nativeController?.setAppInForeground(false)
        super.onPause()
    }

    override fun onDestroy() {
        nativeUiBridge?.close()
        nativeUiBridge = null
        super.onDestroy()
    }

    @Deprecated("Platform document-picker callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == AndroidWallpaper.REQUEST_CODE && resultCode == Activity.RESULT_OK) {
            nativeUiBridge?.acceptWallpaper(data)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == AndroidPermissions.REQUEST_CODE) {
            refreshPermissions()
        }
    }

    private fun refreshPermissions(startConnectionOnResume: Boolean = false) {
        val permissions = nativeUiBridge?.refreshPermissions() ?: return
        val connectionPermissionGranted = !canConnectBluetooth && permissions.canConnect
        canConnectBluetooth = permissions.canConnect
        if (canConnectBluetooth && (startConnectionOnResume || connectionPermissionGranted)) {
            val intent = Intent(this, BluetoothService::class.java).apply {
                action = BluetoothService.ACTION_AUTO_CONNECT_LAST
            }
            startForegroundService(intent)
        }
    }
}
