package com.cueglasses.app.update

import org.json.JSONObject

data class UpdateManifest(
    val applicationId: String,
    val versionCode: Int,
    val versionName: String,
    val apkAsset: String,
    val sha256: String,
    val notes: String? = null,
) {
    fun isNewerThan(currentVersionCode: Int): Boolean = versionCode > currentVersionCode

    companion object {
        const val APPLICATION_ID = "com.cueglasses.app"
        const val APK_ASSET = "cue-glasses-debug.apk"
        const val MANIFEST_ASSET = "cue-glasses-update.json"
        const val GITHUB_RELEASES_URL =
            "https://api.github.com/repos/crushcaps/cue-glasses/releases?per_page=30"

        fun parse(raw: String): UpdateManifest? {
            return try {
                val json = JSONObject(raw)
                val applicationId = json.optString("applicationId").trim()
                val versionCode = json.optInt("versionCode", -1)
                val versionName = json.optString("versionName").trim()
                val apkAsset = json.optString("apkAsset").ifBlank { APK_ASSET }.trim()
                val sha256 = json.optString("sha256").trim().lowercase()
                if (applicationId != APPLICATION_ID) return null
                if (versionCode <= 0 || versionName.isBlank()) return null
                if (!sha256.matches(Regex("^[0-9a-f]{64}$"))) return null
                UpdateManifest(
                    applicationId = applicationId,
                    versionCode = versionCode,
                    versionName = versionName,
                    apkAsset = apkAsset,
                    sha256 = sha256,
                    notes = json.optString("notes").ifBlank { null },
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}

data class AvailableUpdate(
    val manifest: UpdateManifest,
    val apkUrl: String,
    val source: String,
    val relayAuthorized: Boolean,
)

sealed class UpdateCheckResult {
    data class Available(val update: AvailableUpdate) : UpdateCheckResult()
    data object UpToDate : UpdateCheckResult()
    data class Failed(val message: String) : UpdateCheckResult()
}
