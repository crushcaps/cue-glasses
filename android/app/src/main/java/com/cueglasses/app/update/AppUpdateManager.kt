package com.cueglasses.app.update

import android.content.Context
import com.cueglasses.app.BuildConfig
import com.cueglasses.app.CueGlassesApp
import com.cueglasses.app.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

data class UpdateUiState(
    val currentVersionName: String = BuildConfig.VERSION_NAME,
    val currentVersionCode: Int = BuildConfig.VERSION_CODE,
    val available: AvailableUpdate? = null,
    val checking: Boolean = false,
    val downloading: Boolean = false,
    val progress: Float? = null,
    val message: String? = null,
    val needsInstallPermission: Boolean = false,
    val pendingInstallAfterPermission: Boolean = false,
)

class AppUpdateManager(private val app: CueGlassesApp) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val client = AppUpdateClient()
    private val mutex = Mutex()
    private val _state = MutableStateFlow(UpdateUiState())
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    private var lastAutoCheckAt = 0L
    private var pendingApk: File? = null

    fun check(manual: Boolean) {
        scope.launch {
            mutex.withLock {
                if (_state.value.downloading) return@withLock
                if (!manual && System.currentTimeMillis() - lastAutoCheckAt < AUTO_CHECK_MS) return@withLock
                _state.update { it.copy(checking = true, message = if (manual) "Checking for updates" else it.message) }
                try {
                    val settings = app.settingsRepository.current()
                    when (val result = client.findUpdate(settings)) {
                        is UpdateCheckResult.Available -> {
                            lastAutoCheckAt = System.currentTimeMillis()
                            _state.update {
                                it.copy(
                                    checking = false,
                                    available = result.update,
                                    message = "Update available: ${result.update.manifest.versionName}",
                                )
                            }
                        }
                        UpdateCheckResult.UpToDate -> {
                            lastAutoCheckAt = System.currentTimeMillis()
                            _state.update {
                                it.copy(
                                    checking = false,
                                    available = null,
                                    message = if (manual) "Cue Glasses is up to date" else it.message,
                                )
                            }
                        }
                        is UpdateCheckResult.Failed -> {
                            _state.update {
                                it.copy(
                                    checking = false,
                                    message = if (manual) result.message else it.message,
                                )
                            }
                        }
                    }
                } catch (error: Exception) {
                    _state.update {
                        it.copy(
                            checking = false,
                            message = if (manual) error.message ?: "Could not check for updates" else it.message,
                        )
                    }
                }
            }
        }
    }

    fun startUpdate(context: Context) {
        scope.launch {
            mutex.withLock {
                if (app.sessionController.isActive) {
                    _state.update { it.copy(message = "Finish talking to Cue before installing an update") }
                    return@withLock
                }
                val update = _state.value.available ?: run {
                    _state.update { it.copy(message = "No update is ready to install") }
                    return@withLock
                }
                if (!ApkInstaller.canInstall(context)) {
                    _state.update {
                        it.copy(
                            needsInstallPermission = true,
                            pendingInstallAfterPermission = true,
                            message = "Allow Cue Glasses to install updates, then return here",
                        )
                    }
                    context.startActivity(ApkInstaller.installPermissionIntent(context))
                    return@withLock
                }
                downloadAndInstall(context, update)
            }
        }
    }

    fun onResume(context: Context) {
        if (_state.value.pendingInstallAfterPermission && ApkInstaller.canInstall(context)) {
            _state.update { it.copy(needsInstallPermission = false, pendingInstallAfterPermission = false) }
            startUpdate(context)
            return
        }
        check(manual = false)
    }

    fun onInstallFinished(success: Boolean, message: String) {
        pendingApk?.delete()
        pendingApk = null
        _state.update {
            it.copy(
                downloading = false,
                progress = null,
                available = if (success) null else it.available,
                message = message,
            )
        }
    }

    private suspend fun downloadAndInstall(context: Context, update: AvailableUpdate) {
        if (app.sessionController.isActive) {
            _state.update { it.copy(message = "Finish talking to Cue before installing an update") }
            return
        }
        _state.update { it.copy(downloading = true, progress = 0f, message = "Downloading update") }
        val apk = File(context.cacheDir, "updates/cue-glasses-update.apk")
        try {
            val settings: AppSettings = app.settingsRepository.current()
            client.download(update, apk, settings.apiToken) { downloaded, total ->
                val fraction = if (total != null && total > 0) downloaded.toFloat() / total.toFloat() else null
                _state.update { state ->
                    state.copy(
                        progress = fraction,
                        message = if (fraction != null) {
                            "Downloading update ${(fraction * 100).toInt()}%"
                        } else {
                            "Downloading update"
                        },
                    )
                }
            }
            ApkVerifier.verify(context, apk, update.manifest)
            if (app.sessionController.isActive) {
                pendingApk = apk
                _state.update {
                    it.copy(
                        downloading = false,
                        progress = null,
                        message = "Update downloaded. Finish talking to Cue, then install it.",
                    )
                }
                return
            }
            pendingApk = apk
            _state.update { it.copy(message = "Confirm the Android install prompt") }
            ApkInstaller.install(context, apk)
        } catch (error: Exception) {
            apk.delete()
            _state.update {
                it.copy(
                    downloading = false,
                    progress = null,
                    message = error.message ?: "Could not install the update",
                )
            }
        }
    }

    companion object {
        private const val AUTO_CHECK_MS = 6 * 60 * 60 * 1000L
    }
}
