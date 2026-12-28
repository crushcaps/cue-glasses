package com.cueglasses.app

import android.app.Application
import android.util.Log
import com.cueglasses.app.dat.MetaDatGlassesClient
import com.cueglasses.app.notify.TalkNotifier
import com.cueglasses.app.settings.SettingsRepository

class CueGlassesApp : Application() {
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var datClient: MetaDatGlassesClient
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        datClient = MetaDatGlassesClient(this)
        TalkNotifier.ensureChannel(this)
        datClient.initialize().onFailure { error ->
            Log.w(TAG, "DAT init deferred until Bluetooth permission: ${error.message}")
        }
    }

    companion object {
        private const val TAG = "CueGlassesApp"
    }
}
