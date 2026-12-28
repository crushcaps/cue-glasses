package com.cueglasses.app.routing

import android.annotation.SuppressLint
import android.content.Context
import android.net.wifi.WifiManager

class WifiSsidMonitor(context: Context) {
    private val wifiManager = context.applicationContext.getSystemService(WifiManager::class.java)

    @SuppressLint("MissingPermission")
    fun currentSsid(): String? {
        val raw = wifiManager?.connectionInfo?.ssid
        return RouteSelector.normalizeSsid(raw)
    }
}
