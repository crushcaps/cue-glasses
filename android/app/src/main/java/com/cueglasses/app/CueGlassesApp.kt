package com.cueglasses.app

import android.app.Application
import android.util.Log
import com.cueglasses.app.dat.MetaDatGlassesClient
import com.cueglasses.app.dat.VoiceInvocationHub
import com.cueglasses.app.notify.TalkNotifier
import com.cueglasses.app.session.SessionTrigger
import com.cueglasses.app.session.TalkSessionController
import com.cueglasses.app.settings.SettingsRepository
import com.cueglasses.app.update.AppUpdateManager

class CueGlassesApp : Application() {
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var datClient: MetaDatGlassesClient
        private set
    lateinit var sessionController: TalkSessionController
        private set
    lateinit var voiceHub: VoiceInvocationHub
        private set
    lateinit var updateManager: AppUpdateManager
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        datClient = MetaDatGlassesClient(this)
        sessionController = TalkSessionController(this)
        voiceHub = VoiceInvocationHub(datClient) {
            sessionController.start(SessionTrigger.VOICE)
        }
        updateManager = AppUpdateManager(this)
        TalkNotifier.ensureChannel(this)
        startWearables()
    }

    fun startWearables() {
        datClient.initialize().onFailure { error ->
            Log.w(TAG, "DAT init deferred until Bluetooth permission: ${error.message}")
        }
        voiceHub.start()
    }

    companion object {
        private const val TAG = "CueGlassesApp"
    }
}
