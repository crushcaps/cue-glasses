package com.cueglasses.app.audio

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

data class GlassesLinkState(
    val bluetoothEnabled: Boolean,
    val pairedGlassesName: String?,
    val connected: Boolean,
)

class BluetoothGlassesMonitor(private val context: Context) {
    private val adapter: BluetoothAdapter?
        get() = context.getSystemService(BluetoothManager::class.java)?.adapter

    fun hasConnectPermission(): Boolean {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun snapshot(): GlassesLinkState {
        if (!hasConnectPermission()) {
            return GlassesLinkState(bluetoothEnabled = adapter?.isEnabled == true, pairedGlassesName = null, connected = false)
        }
        val bt = adapter ?: return GlassesLinkState(false, null, false)
        if (!bt.isEnabled) return GlassesLinkState(false, null, false)

        val glasses = bt.bondedDevices.orEmpty().firstOrNull { isGlasses(it) }
        val headsetConnected = bt.getProfileConnectionState(BluetoothProfile.HEADSET) == BluetoothAdapter.STATE_CONNECTED
        val a2dpConnected = bt.getProfileConnectionState(BluetoothProfile.A2DP) == BluetoothAdapter.STATE_CONNECTED
        return GlassesLinkState(
            bluetoothEnabled = true,
            pairedGlassesName = glasses?.name,
            connected = glasses != null && (headsetConnected || a2dpConnected),
        )
    }

    @SuppressLint("MissingPermission")
    private fun isGlasses(device: BluetoothDevice): Boolean {
        val name = device.name.orEmpty()
        val looksLikeMeta = name.contains("Ray-Ban", ignoreCase = true) ||
            name.contains("RayBan", ignoreCase = true) ||
            name.contains("Meta", ignoreCase = true) ||
            name.contains("Oakley", ignoreCase = true)
        val wearable = device.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.WEARABLE ||
            device.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO
        return looksLikeMeta || wearable
    }
}
