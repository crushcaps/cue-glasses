# Meta Wearables Device Access Toolkit (DAT) integration

This app wires the real DAT Android SDK from Maven Central. No private Maven token is required.

## Artifacts

```toml
mwdat = "1.2.0"
mwdat-core = { group = "com.meta.wearable", name = "mwdat-core", version.ref = "mwdat" }
mwdat-camera = { group = "com.meta.wearable", name = "mwdat-camera", version.ref = "mwdat" }
```

Docs:

- https://wearables.developer.meta.com/docs/develop/dat/build-integration-android/
- https://wearables.developer.meta.com/docs/develop/dat/voice-invocations/
- https://wearables.developer.meta.com/docs/develop/dat/camera-capture/
- https://wearables.developer.meta.com/docs/develop/dat/microphones-and-speakers/

Current public SDK is 1.2.0. Ray-Ban Meta Gen 2 is a supported device.

## What Cory still needs to create

The public repo does **not** contain a Wearables Application ID or Client Token. Until those exist, keep Developer Mode values:

```text
mwdat_application_id=0
mwdat_client_token=0
```

Copy [`local.properties.example`](local.properties.example) to `android/local.properties` and fill in the real values after the Wearables Developer Center project exists. Rebuild the APK after that change. Do not commit `local.properties`.

Tap to Talk and Bluetooth HFP listening keep working without Meta registration. Hands-free “Hey Meta, start …” and glasses photos need registration.

## Wearables Developer Center settings

Create a project, then set:

| Field | Value |
| --- | --- |
| Android package name | `com.cueglasses.app` |
| App Signature (SHA-256, base64url, no padding) | `k1LAGiDuyjpSuHIngTeqe1Mglbg2k_xZDjMQoPAdf-M` |
| Signing cert SHA-256 | `93:52:C0:1A:20:EE:CA:3A:52:B8:72:27:81:37:AA:7B:53:20:95:B8:36:93:FC:59:0E:33:10:A0:F0:1D:7F:E3` |
| Callback scheme (Developer Mode) | `cueglasses` |
| Capabilities | Camera, plus Voice Invocation under experimental capabilities |
| Spoken app name | Prefer **Cue Glasses**. “Cue” is short and easy to miss. Avoid names that contain “AI”. |

Voice Invocation is experimental. Create a new integration version with that capability enabled and assign it to the private release channel Developer Center creates for the project (currently named **Beta**). Experimental capabilities cannot go on a production channel. Invite Cory’s Meta account as a tester, then select that release channel in the Meta AI app.

Standalone photo capture is beta. Apps that use it cannot be published yet. That is acceptable for this sideloaded personal app.

Application ID and Client Token come from the Developer Center after the project exists. Put them only in uncommitted `local.properties`.

## Developer Mode

1. Install/update the Meta AI app.
2. Settings → App Info → tap App Version 5 times → enable Developer Mode.
3. Keep `mwdat_application_id` and `mwdat_client_token` at `0` while using Developer Mode.
4. In Cue Glasses Settings, tap **Register with Meta AI**.
5. Tap **Allow glasses camera** and grant camera access in the Meta AI app.

Starting December 9, 2026, Meta requires a verified Wearables Developer Center account plus a designated test account before Developer Mode works.

## Hands-free start

`VoiceInvocationHub` starts `Wearables.startVoiceInvocationsStream(AutoDeviceSelector())` at app launch. `MainActivity` treats `isVoiceInvocationsIntent(intent)` as a voice launch, starts listening, and the hub acknowledges `LaunchApp` with `responseHandle.sendSuccess(null)`.

The wearer says **Hey Meta, start Cue Glasses**. Meta AI launches or foregrounds the app. The app plays a short chime, listens, and after each reply listens again until silence or a stop phrase.

Locked-phone limits:

- Meta AI must be able to launch or foreground the app.
- Android and the phone maker can still restrict background work, especially with battery optimization.
- `SpeechRecognizer` with the screen off is device-dependent.
- Camera permission UI cannot reliably appear from a pocket. Grant it once from Settings while the phone is in hand.

## Camera snapshot

On “look at this” / “what is this”, `MetaDatGlassesClient.captureJpeg()`:

1. Checks `Permission.CAMERA`
2. `Wearables.createSession(AutoDeviceSelector())`
3. `session.start()` and waits for `STARTED`
4. `session.addCamera()` then reads `camera.photo`
5. Subscribes to `photo.errors`, `photo.transferProgressStream`, and `photo.photoStream` before waiting for `PhotoState.STARTED`
6. `photo.capturePhoto(PhotoResolution.MEDIUM, PhotoQuality.MEDIUM)`
7. Stops the camera and session after the image arrives

The JPEG/HEIC is uploaded to the relay. The webhook receives only a short-lived `imageUrl`. If capture fails, the app says so out loud.

## Manifest

- Callback scheme: `cueglasses://`
- Metadata: `com.meta.wearable.mwdat.APPLICATION_ID` and `CLIENT_TOKEN`
- Bluetooth + internet permissions
- `<queries>` for `android.intent.action.TTS_SERVICE` so installed speech engines are visible

## Audio vs DAT

Listening uses Bluetooth Hands-Free Profile (SCO) so the glasses microphones can hear Cory. Spoken replies stop SCO and play over A2DP media audio, which Meta documents as the high-quality TTS path. After the reply, the app starts SCO again for the follow-up listen. DAT camera is independent and used only for “look at this”.
