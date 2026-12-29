package com.cueglasses.app.settings

data class AppSettings(
    val cloudRelayUrl: String = "",
    val apiToken: String = "",
    val homeWifiSsid: String = "",
    val localMiniPcUrl: String = "",
    val autoRouteLocal: Boolean = true,
    val ttsEngine: String = "",
    val ttsVoice: String = "",
) {
    val hasCloudConfig: Boolean
        get() = cloudRelayUrl.isNotBlank() && apiToken.isNotBlank()

    val hasLocalConfig: Boolean
        get() = localMiniPcUrl.isNotBlank() && apiToken.isNotBlank()
}
