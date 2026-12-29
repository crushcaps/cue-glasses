package com.cueglasses.app.dat

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.util.Log
import com.meta.wearable.dat.camera.addCamera
import com.meta.wearable.dat.camera.photo.types.PhotoQuality
import com.meta.wearable.dat.camera.photo.types.PhotoResolution
import com.meta.wearable.dat.camera.photo.types.PhotoState
import com.meta.wearable.dat.core.Wearables
import com.meta.wearable.dat.core.selectors.AutoDeviceSelector
import com.meta.wearable.dat.core.session.DeviceSession
import com.meta.wearable.dat.core.session.DeviceSessionState
import com.meta.wearable.dat.core.types.Permission
import com.meta.wearable.dat.core.types.PermissionStatus
import com.meta.wearable.dat.core.types.RegistrationState
import com.meta.wearable.dat.core.types.WearablesError
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger

/**
 * Real Meta Wearables Device Access Toolkit wiring.
 *
 * Maven Central artifacts (no private token):
 *   com.meta.wearable:mwdat-core:1.2.0
 *   com.meta.wearable:mwdat-camera:1.2.0
 *
 * Phase 1 uses this for registration/status. [captureJpeg] is the Phase 1b
 * "look at this" entry point.
 */
class MetaDatGlassesClient(context: Context) : GlassesCamera {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _status = MutableStateFlow(
        DatStatus(
            initialized = false,
            registered = false,
            registrationLabel = "Not initialized",
            deviceCount = 0,
        ),
    )
    val status: StateFlow<DatStatus> = _status.asStateFlow()

    @Volatile
    override var isReady: Boolean = false
        private set

    fun initialize(): Result<Unit> {
        return try {
            Wearables.initialize(appContext).fold(
                onSuccess = {
                    isReady = true
                    observe()
                    Result.success(Unit)
                },
                onFailure = { error, _ ->
                    // ALREADY_INITIALIZED is fine if Application.onCreate ran twice in tests.
                    if (error == WearablesError.ALREADY_INITIALIZED) {
                        isReady = true
                        observe()
                        Result.success(Unit)
                    } else {
                        _status.value = _status.value.copy(lastError = error.description)
                        Result.failure(IllegalStateException(error.description))
                    }
                },
            )
        } catch (error: Exception) {
            Log.w(TAG, "DAT initialize failed", error)
            _status.value = _status.value.copy(lastError = error.message)
            Result.failure(error)
        }
    }

    fun handleIntent(activity: Activity, intent: Intent): Boolean {
        if (!isReady) initialize()
        if (!isReady) return false
        return try {
            Wearables.handleIntent(intent) { request ->
                request.continueRegistration(activity)
            }
            true
        } catch (error: Exception) {
            Log.w(TAG, "DAT handleIntent failed", error)
            false
        }
    }

    fun startRegistration(activity: Activity) {
        if (!isReady) {
            initialize()
        }
        Wearables.startRegistration(activity)
    }

    override suspend fun isCameraPermissionGranted(): Boolean {
        if (!isReady) initialize()
        val result = Wearables.checkPermissionStatus(Permission.CAMERA)
        return result.fold(
            onSuccess = { status -> status == PermissionStatus.Granted },
            onFailure = { _, _ -> false },
        )
    }

    override suspend fun captureJpeg(): ByteArray {
        if (!isReady) initialize().getOrThrow()
        if (!isCameraPermissionGranted()) {
            throw IllegalStateException("Glasses camera permission is not granted")
        }
        return try {
            captureOnce()
        } catch (first: Exception) {
            Log.w(TAG, "Photo capture failed, retrying once", first)
            captureOnce()
        }
    }

    private suspend fun captureOnce(): ByteArray {
        val session = Wearables.createSession(AutoDeviceSelector()).fold(
            onSuccess = { it },
            onFailure = { error, _ -> throw IllegalStateException(error.description) },
        )
        try {
            session.start()
            withTimeoutOrNull(12_000) {
                session.state.first { it == DeviceSessionState.STARTED }
            } ?: throw IllegalStateException("Glasses session did not start")

            val camera = session.addCamera().fold(
                onSuccess = { it },
                onFailure = { error, _ -> throw IllegalStateException(error.description) },
            )
            val photo = camera.photo
            val image = CompletableDeferred<ByteArray>()
            val subscribed = CompletableDeferred<Unit>()
            val remaining = AtomicInteger(3)

            fun markSubscribed() {
                if (remaining.decrementAndGet() == 0) subscribed.complete(Unit)
            }

            val errorsJob = scope.launch {
                photo.errors.onSubscription { markSubscribed() }.collect { error ->
                    if (!image.isCompleted) image.completeExceptionally(IllegalStateException(error.description))
                }
            }
            val progressJob = scope.launch {
                photo.transferProgressStream.onSubscription { markSubscribed() }.collect { }
            }
            val photoJob = scope.launch {
                photo.photoStream.onSubscription { markSubscribed() }.collect { data ->
                    if (!image.isCompleted) image.complete(data.imageData)
                }
            }

            try {
                subscribed.await()
                var sawStarting = false
                val started = withTimeoutOrNull(10_000) {
                    photo.state.first { state ->
                        when (state) {
                            PhotoState.STARTING -> {
                                sawStarting = true
                                false
                            }
                            PhotoState.STARTED -> true
                            PhotoState.STOPPED -> sawStarting
                            else -> false
                        }
                    }
                }
                if (started != PhotoState.STARTED) {
                    camera.stop()
                    throw IllegalStateException("Glasses photo capture failed to start")
                }
                photo.capturePhoto(PhotoResolution.MEDIUM, PhotoQuality.MEDIUM)
                return withTimeoutOrNull(20_000) { image.await() }
                    ?: throw IllegalStateException("Timed out waiting for glasses photo")
            } finally {
                errorsJob.cancel()
                progressJob.cancel()
                photoJob.cancel()
                camera.stop()
            }
        } finally {
            session.stop()
        }
    }

    private fun observe() {
        scope.launch {
            Wearables.registrationState.collect { state ->
                _status.value = _status.value.copy(
                    initialized = true,
                    registered = state == RegistrationState.REGISTERED,
                    registrationLabel = state.name.replace('_', ' ').lowercase()
                        .replaceFirstChar { it.titlecase() },
                )
            }
        }
        scope.launch {
            Wearables.devices.collect { devices ->
                _status.value = _status.value.copy(deviceCount = devices.size, initialized = true)
            }
        }
    }

    companion object {
        private const val TAG = "MetaDatGlassesClient"
    }
}
