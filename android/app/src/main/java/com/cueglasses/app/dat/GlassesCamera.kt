package com.cueglasses.app.dat

/**
 * Phase 1b camera surface. The Android app talks to this interface so a DAT
 * snapshot ("look at this") can be dropped in without touching talk/routing.
 */
interface GlassesCamera {
    val isReady: Boolean
    suspend fun captureJpeg(): ByteArray
    suspend fun isCameraPermissionGranted(): Boolean
}

data class DatStatus(
    val initialized: Boolean,
    val registered: Boolean,
    val registrationLabel: String,
    val deviceCount: Int,
    val lastError: String? = null,
)
