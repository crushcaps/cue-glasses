# Meta Wearables Device Access Toolkit (DAT) integration

Phase 1 wires the real DAT Android SDK from Maven Central. No private Maven token is required.

## Artifacts

```toml
mwdat = "1.2.0"
mwdat-core = { group = "com.meta.wearable", name = "mwdat-core", version.ref = "mwdat" }
mwdat-camera = { group = "com.meta.wearable", name = "mwdat-camera", version.ref = "mwdat" }
```

Docs: https://wearables.developer.meta.com/docs/develop/dat/build-integration-android/

Current public SDK is 1.2.0 (DAT 1.0 APIs remain the baseline). Ray-Ban Meta Gen 2 is a supported device.

## Developer Mode

1. Install/update the Meta AI app (V302+ for SDK 1.2.0).
2. Settings → App Info → tap App Version 5 times → enable Developer Mode.
3. Keep `mwdat_application_id` and `mwdat_client_token` at `0` in `local.properties` while using Developer Mode.
4. In Cue Glasses Settings, tap **Register with Meta AI**.

Starting December 9, 2026, Meta requires a verified Wearables Developer Center account (business or identity verification) plus a designated test account before Developer Mode works.

## Phase 1b camera snapshot

`MetaDatGlassesClient.captureJpeg()` already implements the DAT photo flow:

1. `Wearables.createSession(AutoDeviceSelector())`
2. `session.start()` and wait for `STARTED`
3. `session.addCamera()` then read `camera.photo` (Android activates photo implicitly)
4. Subscribe to `photo.errors`, `photo.transferProgressStream`, and `photo.photoStream` **before** waiting for `PhotoState.STARTED`
5. `photo.capturePhoto(PhotoResolution.MEDIUM, PhotoQuality.MEDIUM)`
6. Read `imageData` from the completed capture

Standalone photo capture is beta and cannot be published yet. That is acceptable for Cory's sideloaded personal app.

## Manifest

- Callback scheme: `cueglasses://`
- Metadata: `com.meta.wearable.mwdat.APPLICATION_ID` and `CLIENT_TOKEN`
- Bluetooth + internet permissions

## Audio vs DAT

Phase 1 voice uses Android Bluetooth Hands-Free Profile (SCO) + `SpeechRecognizer` + `TextToSpeech`. DAT camera is independent and reserved for "look at this".
