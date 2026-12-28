# Cue Glasses — Phase 1

Personal Android companion + lightweight Vercel relay so Cory can talk to Cue through **Meta Ray-Ban Gen 2** glasses.

Phase 1 is voice in / spoken reply out, with hybrid **Home Local vs Cloud Relay** routing already in the app. Phase 1b camera snapshots ("look at this") plug into the DAT module that is already wired. Phase 2 is the local mini-PC / Home Assistant server speaking the same `/api/ask` + `/api/reply` contract.

This project is meant to be deployed to **Vercel** and sideloaded as an Android 12+ debug APK.

## Architecture

```text
 Meta Ray-Ban Gen 2
        │  Bluetooth HFP (mic + speaker)
        ▼
 Android Cue Glasses app  (Kotlin + Jetpack Compose)
        │
        │  hybrid router
        ├────────────── on home Wi-Fi + local healthy ──►  Home mini-PC / Home Assistant   [Phase 2]
        │                                                         │
        └────────────── away, or local unreachable ─────►  Vercel Relay  (this repo: relay/)
                                                                  │
                                                                  ▼
                                                         Cue webhook routine
                                                                  │
                                                                  ▼
                                                         POST /api/reply
                                                                  │
                                                                  ▼
                                              Android polls GET /api/reply
                                                                  │
                                                                  ▼
                                              TextToSpeech back through the glasses
```

Voice path in Phase 1:

1. Tap to Talk (main screen or lock-screen notification).
2. App starts Bluetooth SCO and listens with Android `SpeechRecognizer`.
3. Transcript is posted to the selected relay as `POST /api/ask`.
4. App polls `GET /api/reply?requestId=...` until Cue answers.
5. Reply is spoken with `TextToSpeech` routed to the glasses.

Camera path (ready, not on the main talk button yet):

- Maven Central SDK: `com.meta.wearable:mwdat-core:1.2.0` and `mwdat-camera:1.2.0`
- See [`android/DAT_INTEGRATION.md`](android/DAT_INTEGRATION.md)

## Repo structure

```text
.
├── README.md
├── docs/cue-webhook.md          # Cue routine contract
├── relay/                       # Next.js App Router API for Vercel
│   ├── app/api/ask/route.ts
│   ├── app/api/reply/route.ts
│   ├── app/api/health/route.ts
│   ├── lib/                     # auth, store adapters, webhook signing
│   ├── tests/                   # Vitest route + unit tests
│   ├── vercel.json
│   └── .env.example
└── android/                     # Android 12+ companion (minSdk 31, targetSdk 35)
    ├── app/src/main/java/com/cueglasses/app/
    ├── DAT_INTEGRATION.md
    └── gradlew
```

## Relay API

All mutating/polling routes use bearer tokens. Secrets come from environment variables only.

| Method | Path | Auth | Purpose |
| --- | --- | --- | --- |
| `GET` | `/api/health` | optional API token | Health check for **Test Connection** |
| `POST` | `/api/ask` | `RELAY_API_TOKEN` | Store a pending request and forward it to Cue |
| `GET` | `/api/reply?requestId=` | `RELAY_API_TOKEN` | Android poll: `{ status: "pending" \| "ready", replyText? }` |
| `POST` | `/api/reply` | `RELAY_CALLBACK_TOKEN` | Cue callback: `{ requestId, replyText }` |

`POST /api/ask` body:

```json
{
  "requestId": "req_...",
  "text": "What's on my calendar?",
  "source": "rayban-gen2",
  "imageUrl": "https://optional.example/snap.jpg"
}
```

Store adapters, first match wins:

1. Upstash Redis (`UPSTASH_REDIS_REST_URL` + `UPSTASH_REDIS_REST_TOKEN`)
2. Vercel KV (`KV_REST_API_URL` + `KV_REST_API_TOKEN`)
3. Supabase (`SUPABASE_URL` + `SUPABASE_SERVICE_ROLE_KEY`)
4. In-memory fallback (fine for local `next dev`; **not** reliable across Vercel serverless instances)

Use Upstash or Vercel KV in production so the phone's poll can land on a different instance than the original ask.

If `CUE_WEBHOOK_SECRET` is set, outbound Cue calls include:

- `Authorization: Bearer <secret>`
- `X-Cue-Signature: sha256=<hmac-sha256 of the raw JSON body>`

## Deploy the relay to Vercel

1. Create a Vercel project from this repo.
2. Set **Root Directory** to `relay`.
3. Add the variables from [`relay/.env.example`](relay/.env.example):
   - `RELAY_API_TOKEN` — long random string; paste the same value into the Android app
   - `RELAY_CALLBACK_TOKEN` — different long random string; Cue uses this to post replies
   - `CUE_WEBHOOK_URL` — Cue's webhook routine URL
   - `CUE_WEBHOOK_SECRET` — optional shared secret for signing
   - Upstash or Vercel KV credentials
4. Deploy. Confirm `https://<project>.vercel.app/api/health` returns `"ok": true`.

Local relay:

```bash
cd relay
cp .env.example .env.local   # fill in tokens + Cue webhook URL
npm install
npm test
npm run dev
```

## Wire the Cue webhook routine

Full contract: [`docs/cue-webhook.md`](docs/cue-webhook.md)

Cue's routine should:

1. Accept `POST` from the relay with `{ requestId, text, source, imageUrl? }`.
2. Verify `Authorization: Bearer $CUE_WEBHOOK_SECRET` and/or `X-Cue-Signature` if you set the secret.
3. Do the assistant work.
4. `POST https://<project>.vercel.app/api/reply` with  
   `Authorization: Bearer $RELAY_CALLBACK_TOKEN` and  
   `{ "requestId": "<same id>", "replyText": "<spoken answer>" }`.

Keep `replyText` conversational. The glasses will speak it verbatim.

## Enable Developer Mode in the Meta AI app

Needed later for DAT camera / registration. Phase 1 voice works over ordinary Bluetooth HFP even before DAT registration.

1. Update the Meta AI app and Ray-Ban Gen 2 firmware.
2. Pair the glasses to the Android phone as a Bluetooth audio device.
3. In Meta AI: **Settings → App Info**, tap **App version** five times, enable **Developer Mode**.
4. As of December 9, 2026, Meta also requires a verified Wearables Developer Center account and a designated test account before Developer Mode works.
5. In Cue Glasses Settings, tap **Register with Meta AI** when you are ready for Phase 1b.

Developer Mode builds use `mwdat_application_id=0` and `mwdat_client_token=0`.

## Build and sideload the Android app

Requirements: JDK 17+, Android SDK with platform 35/36.

```bash
cd android
# local.properties is gitignored; point sdk.dir at your SDK if ANDROID_HOME is unset
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

Debug APK:

```text
android/app/build/outputs/apk/debug/app-debug.apk
```

Sideload:

```bash
adb install -r android/app/build/outputs/apk/debug/app-debug.apk
```

Or copy the APK to the phone and open it (allow install from unknown sources).

On first launch, grant Bluetooth, microphone, location/nearby Wi-Fi, and notifications.

## First-run checklist

1. Open **Cue Glasses → Settings**.
2. Paste the Vercel URL and `RELAY_API_TOKEN`.
3. Optional: home Wi-Fi SSID + local mini-PC URL, leave **Auto-route to Local Server when on Home Wi-Fi** on.
4. Tap **Test Connection**.
5. Wear the glasses, tap **Test Glasses Audio**. You should hear the check phrase in the glasses.
6. Go back and tap **Tap to Talk**. Ask Cue something. The transcript and spoken reply should appear.

The lock-screen notification has the same **Tap to Talk** action.

## Hybrid routing rules

The app chooses **Home Local** only when all of these are true:

- Auto-route is on
- Current Wi-Fi SSID matches the saved home SSID
- Local mini-PC URL is set
- Local `/api/health` succeeds (when probing)

Otherwise it uses **Cloud Relay**. If the phone is on home Wi-Fi but the mini-PC is down, it falls back to Vercel automatically.

Phase 2 local server only needs to implement the same three routes: `/api/health`, `/api/ask`, `/api/reply`.

## Tests

```bash
cd relay && npm test
cd android && ./gradlew :app:testDebugUnitTest
```

Relay tests cover health, ask auth, webhook forward + HMAC, reply callback auth, polling, validation, and the Upstash adapter.
