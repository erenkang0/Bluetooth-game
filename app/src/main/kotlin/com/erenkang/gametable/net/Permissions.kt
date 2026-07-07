package com.erenkang.gametable.net

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/** Runtime permission sets needed per transport, by Android version. */
object Permissions {

    fun bluetooth(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_ADVERTISE,
            )
        } else {
            // Legacy discovery needs location; BLUETOOTH/ADMIN are install-time.
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    /** LAN uses only normal (install-time) permissions. */
    fun lan(): Array<String> = emptyArray()

    fun forKind(kind: TransportKind): Array<String> = when (kind) {
        TransportKind.BLUETOOTH -> bluetooth()
        TransportKind.LAN -> lan()
    }

    fun allGranted(context: Context, permissions: Array<String>): Boolean =
        permissions.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
}
