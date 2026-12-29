# Cue Glasses in-app updates

The Android app checks GitHub releases on its own and can install a newer signed APK in place. Settings also has **Check for updates** and shows the current version.

v0.1.0 and v0.2.0 do not contain the updater. Install v0.3.0 once by hand. After that, later builds can update from inside the app.

## What Cory sees

1. Open Cue Glasses. If a newer release exists, the home screen shows **Update available**.
2. Tap **Download and install**. The app shows download progress.
3. The first update asks for the one-time **Install unknown apps** permission. Allow Cue Glasses, then return to the app.
4. Confirm the Android install prompt. Settings stay in place because the new APK uses the same package and signing key.
5. If a talk session is active, the app waits. It does not download-install over a conversation.

## How a future release must be published

The updater ignores `/releases/latest` because that endpoint skips prereleases. Current Cue Glasses builds are GitHub prereleases, and the app lists recent releases instead.

Each release, including prereleases, must include both of these assets:

| Asset | Purpose |
| --- | --- |
| `cue-glasses-debug.apk` | Signed APK, same package `com.cueglasses.app`, same signing key, higher `versionCode` |
| `cue-glasses-update.json` | Small manifest the app reads before downloading the APK |

Example manifest:

```json
{
  "applicationId": "com.cueglasses.app",
  "versionCode": 4,
  "versionName": "0.3.1",
  "apkAsset": "cue-glasses-debug.apk",
  "sha256": "hex sha-256 of the APK",
  "notes": "Short summary"
}
```

Rules:

- Bump `versionCode` every release. The app installs only a higher `versionCode`.
- Sign with the same key as `v0.1.0-debug`, `v0.2.0-debug`, and `v0.3.0-debug`.
- Publish the GitHub release as a normal release or a prerelease. Do not leave it as a draft.
- Keep the asset names exactly as above.
- After building, compute `sha256sum cue-glasses-debug.apk` and put that value in the JSON.

The app then checks that the downloaded file matches the checksum, is `com.cueglasses.app`, has the advertised `versionCode`, is newer than the installed app, and is signed with the installed app's certificate.

## Private repository

The GitHub token is never stored in the app.

While `crushcaps/cue-glasses` is public, the phone can read releases and download the APK with no token.

If the repo becomes private:

- Unauthenticated GitHub release checks return 404.
- Installed v0.3.0+ builds then fall back to the configured cloud relay: `GET /api/app-update` and `GET /api/app-update/apk` with the existing API token.
- The relay needs a server-side `GITHUB_RELEASE_TOKEN` or `GITHUB_TOKEN` with Contents: Read. That token stays on Vercel.
- The relay returns a short-lived GitHub download URL so the 80 MB APK does not have to pass through Vercel.

That fallback works only after this relay version is deployed and the server token is set. Production relay is unchanged until then. Until that deploy, making the repo private would stop update checks.

## Signing key

The current key is the Android debug keystore created on the build VM:

```text
/home/ubuntu/.android/debug.keystore
alias: androiddebugkey
SHA-256: 93:52:C0:1A:20:EE:CA:3A:52:B8:72:27:81:37:AA:7B:53:20:95:B8:36:93:FC:59:0E:33:10:A0:F0:1D:7F:E3
```

It is not in git. A new VM creates a different debug keystore, and APKs signed with that new key will not upgrade Cory's installed app.

Keep a durable copy of this exact keystore, plus the alias and passwords, in a password manager or encrypted backup. Future builders can restore it to `~/.android/debug.keystore`, or put the path in uncommitted `android/keystore.properties` using [`android/keystore.properties.example`](../android/keystore.properties.example).
