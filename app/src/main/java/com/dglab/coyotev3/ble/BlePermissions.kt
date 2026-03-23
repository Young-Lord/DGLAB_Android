package com.dglab.coyotev3.ble

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.core.content.ContextCompat
import android.content.pm.PackageManager

object BlePermissions {
    fun requiredPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_BACKGROUND_LOCATION
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    fun missingPermissions(context: Context): List<String> {
        return requiredPermissions().filter { permission ->
            ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED
        }
    }

    fun shortName(permission: String): String {
        return when (permission) {
            Manifest.permission.BLUETOOTH_SCAN -> "BLUETOOTH_SCAN"
            Manifest.permission.BLUETOOTH_CONNECT -> "BLUETOOTH_CONNECT"
            Manifest.permission.ACCESS_FINE_LOCATION -> "ACCESS_FINE_LOCATION"
            Manifest.permission.ACCESS_BACKGROUND_LOCATION -> "ACCESS_BACKGROUND_LOCATION"
            else -> permission
        }
    }
}
