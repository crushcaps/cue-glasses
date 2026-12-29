package com.cueglasses.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cueglasses.app.notify.TalkNotifier
import com.cueglasses.app.session.TalkViewModel
import com.cueglasses.app.ui.MainScreen
import com.cueglasses.app.ui.SettingsScreen
import com.cueglasses.app.ui.theme.CueGlassesTheme
import com.meta.wearable.dat.core.Wearables
import com.meta.wearable.dat.core.types.Permission
import com.meta.wearable.dat.core.types.PermissionStatus

class MainActivity : ComponentActivity() {
    private val viewModel: TalkViewModel by viewModels()
    private val app get() = application as CueGlassesApp

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        app.startWearables()
        TalkNotifier.showIdle(this)
    }

    private val cameraPermissionLauncher = registerForActivityResult(
        Wearables.RequestPermissionContract(),
    ) { result ->
        val granted = result.getOrNull() == PermissionStatus.Granted
        viewModel.onCameraPermissionResult(granted, result.errorOrNull()?.description)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        app.datClient.handleIntent(this, intent)
        requestRuntimePermissions()
        maybeStartTalk(intent)

        setContent {
            CueGlassesTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                if (state.showSettings) {
                    SettingsScreen(
                        state = state,
                        onBack = viewModel::closeSettings,
                        onSave = viewModel::saveSettings,
                        onTestConnection = viewModel::testConnection,
                        onTestAudio = viewModel::testGlassesAudio,
                        onRegisterDat = { viewModel.registerDat(this) },
                        onRequestCameraPermission = { cameraPermissionLauncher.launch(Permission.CAMERA) },
                        onEngineSelected = viewModel::loadTtsOptions,
                        onVoiceRemembered = viewModel::rememberVoice,
                        onPreviewVoice = viewModel::previewVoice,
                        onCheckUpdates = viewModel::checkForUpdates,
                        onInstallUpdate = { viewModel.installUpdate(this) },
                    )
                } else {
                    MainScreen(
                        state = state,
                        onTalk = viewModel::tapToTalk,
                        onOpenSettings = viewModel::openSettings,
                        onInstallUpdate = { viewModel.installUpdate(this) },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppVisible(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        app.datClient.handleIntent(this, intent)
        maybeStartTalk(intent)
    }

    private fun maybeStartTalk(intent: Intent?) {
        if (intent?.action == TalkNotifier.ACTION_TALK) {
            viewModel.startFromNotification()
            return
        }
        if (app.voiceHub.handleLaunchIntent(intent)) {
            app.voiceHub.start()
            viewModel.startFromVoice()
        }
    }

    private fun requestRuntimePermissions() {
        val needed = buildList {
            add(Manifest.permission.BLUETOOTH_CONNECT)
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) {
                add(Manifest.permission.POST_NOTIFICATIONS)
                add(Manifest.permission.NEARBY_WIFI_DEVICES)
            }
        }.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (needed.isEmpty()) {
            app.startWearables()
            TalkNotifier.showIdle(this)
        } else {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }
}
