package com.cueglasses.app.update

import org.json.JSONArray
import org.json.JSONObject

data class GithubReleaseAsset(
    val name: String,
    val downloadUrl: String,
)

data class GithubRelease(
    val tag: String,
    val draft: Boolean,
    val assets: List<GithubReleaseAsset>,
)

object ReleasePicker {
    fun parseReleases(raw: String): List<GithubRelease> {
        val array = JSONArray(raw)
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val assetsJson = item.optJSONArray("assets") ?: JSONArray()
                val assets = buildList {
                    for (assetIndex in 0 until assetsJson.length()) {
                        val asset = assetsJson.optJSONObject(assetIndex) ?: continue
                        val name = asset.optString("name").trim()
                        val url = asset.optString("browser_download_url").trim()
                        if (name.isNotBlank() && url.startsWith("https://")) {
                            add(GithubReleaseAsset(name, url))
                        }
                    }
                }
                add(
                    GithubRelease(
                        tag = item.optString("tag_name"),
                        draft = item.optBoolean("draft", false),
                        assets = assets,
                    ),
                )
            }
        }
    }

    fun newestInstallable(
        releases: List<GithubRelease>,
        manifestsByTag: Map<String, UpdateManifest>,
        currentVersionCode: Int,
    ): Pair<GithubRelease, UpdateManifest>? {
        return releases
            .filter { !it.draft }
            .mapNotNull { release ->
                val manifest = manifestsByTag[release.tag] ?: return@mapNotNull null
                val apk = release.assets.firstOrNull { it.name == manifest.apkAsset } ?: return@mapNotNull null
                if (!manifest.isNewerThan(currentVersionCode)) return@mapNotNull null
                Triple(release, manifest, apk)
            }
            .maxByOrNull { it.second.versionCode }
            ?.let { it.first to it.second }
    }

    fun manifestUrl(release: GithubRelease): String? {
        return release.assets.firstOrNull { it.name == UpdateManifest.MANIFEST_ASSET }?.downloadUrl
    }

    fun apkUrl(release: GithubRelease, manifest: UpdateManifest): String? {
        return release.assets.firstOrNull { it.name == manifest.apkAsset }?.downloadUrl
    }
}
