package com.cueglasses.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReleasePickerTest {
    @Test
    fun choosesNewestManifestWithApkAndIgnoresOlderOrDraftReleases() {
        val releases = ReleasePicker.parseReleases(
            """
            [
              {
                "tag_name": "v0.3.0-debug",
                "draft": false,
                "assets": [
                  {"name": "cue-glasses-update.json", "browser_download_url": "https://example.test/v3.json"},
                  {"name": "cue-glasses-debug.apk", "browser_download_url": "https://example.test/v3.apk"}
                ]
              },
              {
                "tag_name": "v0.4.0-debug",
                "draft": true,
                "assets": [
                  {"name": "cue-glasses-update.json", "browser_download_url": "https://example.test/v4.json"},
                  {"name": "cue-glasses-debug.apk", "browser_download_url": "https://example.test/v4.apk"}
                ]
              },
              {
                "tag_name": "v0.2.0-debug",
                "draft": false,
                "assets": [
                  {"name": "cue-glasses-debug.apk", "browser_download_url": "https://example.test/v2.apk"}
                ]
              }
            ]
            """.trimIndent(),
        )
        val manifests = mapOf(
            "v0.3.0-debug" to UpdateManifest(
                applicationId = "com.cueglasses.app",
                versionCode = 3,
                versionName = "0.3.0-updater",
                apkAsset = "cue-glasses-debug.apk",
                sha256 = "a".repeat(64),
            ),
        )
        val chosen = ReleasePicker.newestInstallable(releases, manifests, currentVersionCode = 2)
        assertEquals("v0.3.0-debug", chosen?.first?.tag)
        assertEquals(3, chosen?.second?.versionCode)
        assertNull(ReleasePicker.newestInstallable(releases, manifests, currentVersionCode = 3))
    }

    @Test
    fun rejectsManifestForAnotherAppOrBadChecksum() {
        assertNull(UpdateManifest.parse("""{"applicationId":"com.other.app","versionCode":9,"versionName":"x","sha256":"${"a".repeat(64)}"}"""))
        assertNull(UpdateManifest.parse("""{"applicationId":"com.cueglasses.app","versionCode":9,"versionName":"x","sha256":"nope"}"""))
    }
}
