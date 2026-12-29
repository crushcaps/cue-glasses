package com.cueglasses.app.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore(name = "cue_glasses_settings")

class SettingsRepository(private val context: Context) {
    val settings: Flow<AppSettings> = context.settingsStore.data.map { prefs ->
        AppSettings(
            cloudRelayUrl = prefs[CLOUD_URL].orEmpty(),
            apiToken = prefs[API_TOKEN].orEmpty(),
            homeWifiSsid = prefs[HOME_SSID].orEmpty(),
            localMiniPcUrl = prefs[LOCAL_URL].orEmpty(),
            autoRouteLocal = prefs[AUTO_ROUTE] ?: true,
            ttsEngine = prefs[TTS_ENGINE].orEmpty(),
            ttsVoice = prefs[TTS_VOICE].orEmpty(),
        )
    }

    suspend fun current(): AppSettings = settings.first()

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(current())
        context.settingsStore.edit { prefs ->
            prefs[CLOUD_URL] = next.cloudRelayUrl.trim().trimEnd('/')
            prefs[API_TOKEN] = next.apiToken.trim()
            prefs[HOME_SSID] = next.homeWifiSsid.trim().trim('"')
            prefs[LOCAL_URL] = next.localMiniPcUrl.trim().trimEnd('/')
            prefs[AUTO_ROUTE] = next.autoRouteLocal
            prefs[TTS_ENGINE] = next.ttsEngine.trim()
            prefs[TTS_VOICE] = next.ttsVoice.trim()
        }
    }

    companion object {
        private val CLOUD_URL = stringPreferencesKey("cloud_relay_url")
        private val API_TOKEN = stringPreferencesKey("api_token")
        private val HOME_SSID = stringPreferencesKey("home_wifi_ssid")
        private val LOCAL_URL = stringPreferencesKey("local_mini_pc_url")
        private val AUTO_ROUTE = booleanPreferencesKey("auto_route_local")
        private val TTS_ENGINE = stringPreferencesKey("tts_engine")
        private val TTS_VOICE = stringPreferencesKey("tts_voice")
    }
}
