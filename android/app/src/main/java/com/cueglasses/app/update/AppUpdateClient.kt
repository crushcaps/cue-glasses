package com.cueglasses.app.update

import com.cueglasses.app.BuildConfig
import com.cueglasses.app.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class AppUpdateClient(
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build(),
) {
    suspend fun findUpdate(settings: AppSettings): UpdateCheckResult = withContext(Dispatchers.IO) {
        val github = runCatching { findFromGithub() }
        if (github.isSuccess) {
            val update = github.getOrNull()
            return@withContext if (update != null) UpdateCheckResult.Available(update) else UpdateCheckResult.UpToDate
        }
        val relay = runCatching { findFromRelay(settings) }
        if (relay.isSuccess) {
            val update = relay.getOrNull()
            return@withContext if (update != null) UpdateCheckResult.Available(update) else UpdateCheckResult.UpToDate
        }
        UpdateCheckResult.Failed("Could not reach GitHub releases or the relay update service")
    }

    suspend fun download(
        update: AvailableUpdate,
        destination: File,
        apiToken: String,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ) = withContext(Dispatchers.IO) {
        destination.parentFile?.mkdirs()
        val request = Request.Builder()
            .url(update.apkUrl)
            .header("User-Agent", USER_AGENT)
            .apply {
                if (update.relayAuthorized && apiToken.isNotBlank()) {
                    header("Authorization", "Bearer $apiToken")
                }
            }
            .get()
            .build()
        val redirectClient = http.newBuilder().followRedirects(false).followSslRedirects(false).build()
        redirectClient.newCall(request).execute().use { response ->
            val downloadUrl = when (response.code) {
                in 300..399 -> response.header("Location")
                    ?: throw IllegalStateException("Update download redirect was missing")
                in 200..299 -> null
                else -> throw IllegalStateException("Update download failed with HTTP ${response.code}")
            }
            if (downloadUrl != null) {
                downloadPlain(downloadUrl, destination, onProgress)
            } else {
                writeBody(response.body?.byteStream(), response.body?.contentLength(), destination, onProgress)
            }
        }
        val digest = sha256(destination)
        if (!digest.equals(update.manifest.sha256, ignoreCase = true)) {
            destination.delete()
            throw IllegalStateException("Downloaded update did not match the published checksum")
        }
    }

    private fun findFromGithub(): AvailableUpdate? {
        val releasesRaw = get(UpdateManifest.GITHUB_RELEASES_URL, acceptJson = true)
            ?: throw IllegalStateException("GitHub releases unavailable")
        val releases = ReleasePicker.parseReleases(releasesRaw)
        val manifests = mutableMapOf<String, UpdateManifest>()
        for (release in releases) {
            if (release.draft) continue
            val manifestUrl = ReleasePicker.manifestUrl(release) ?: continue
            val manifest = get(manifestUrl, acceptJson = true)?.let(UpdateManifest::parse) ?: continue
            manifests[release.tag] = manifest
        }
        val chosen = ReleasePicker.newestInstallable(releases, manifests, BuildConfig.VERSION_CODE) ?: return null
        val apkUrl = ReleasePicker.apkUrl(chosen.first, chosen.second) ?: return null
        return AvailableUpdate(chosen.second, apkUrl, "github", relayAuthorized = false)
    }

    private fun findFromRelay(settings: AppSettings): AvailableUpdate? {
        if (!settings.hasCloudConfig) throw IllegalStateException("Relay is not configured")
        val body = get(
            url = settings.cloudRelayUrl.trimEnd('/') + "/api/app-update",
            acceptJson = true,
            apiToken = settings.apiToken,
        ) ?: throw IllegalStateException("Relay update check failed")
        val json = JSONObject(body)
        val manifest = UpdateManifest.parse(body) ?: UpdateManifest.parse(json.optJSONObject("manifest")?.toString().orEmpty())
            ?: return null
        if (!manifest.isNewerThan(BuildConfig.VERSION_CODE)) return null
        val apkUrl = json.optString("apkUrl").trim()
        if (!apkUrl.startsWith("https://")) return null
        val relayAuthorized = apkUrl.startsWith(settings.cloudRelayUrl.trimEnd('/'))
        return AvailableUpdate(manifest, apkUrl, "relay", relayAuthorized)
    }

    private fun get(url: String, acceptJson: Boolean, apiToken: String? = null): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .apply {
                if (acceptJson) header("Accept", "application/vnd.github+json")
                if (!apiToken.isNullOrBlank()) header("Authorization", "Bearer $apiToken")
            }
            .get()
            .build()
        return try {
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) null else response.body?.string()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun downloadPlain(
        url: String,
        destination: File,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Update download failed with HTTP ${response.code}")
            }
            writeBody(response.body?.byteStream(), response.body?.contentLength(), destination, onProgress)
        }
    }

    private fun writeBody(
        input: java.io.InputStream?,
        total: Long?,
        destination: File,
        onProgress: (downloaded: Long, total: Long?) -> Unit,
    ) {
        val stream = input ?: throw IllegalStateException("Update download was empty")
        destination.outputStream().use { output ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var downloaded = 0L
            while (true) {
                val read = stream.read(buffer)
                if (read <= 0) break
                output.write(buffer, 0, read)
                downloaded += read
                onProgress(downloaded, total?.takeIf { it > 0 })
            }
        }
    }

    companion object {
        private const val USER_AGENT = "CueGlasses-Android"

        fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
        }
    }
}
