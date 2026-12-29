# Cue Glasses

Personal Android companion + lightweight Vercel relay so Cory can talk to Cue through **Meta Ray-Ban Gen 2** glasses.

This version adds hands-free start, follow-up listening, glasses snapshots for “look at this”, clearer spoken replies, a free on-phone voice picker, in-app updates, and light/dark text contrast that follows the phone. Hybrid **Home Local vs Cloud Relay** routing is unchanged. Phase 2 is the local mini-PC / Home Assistant server speaking the same `/api/ask` + `/api/reply` contract.

This project is meant to be deployed to **Vercel** and sideloaded as an Android 12+ debug APK.

## Architecture

```text
 Meta Ray-Ban Gen 2
        │  Bluetooth HFP mic while listening
        │  Bluetooth A2DP speakers while Cue talks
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

Voice path:

1. Start with **Tap to Talk**, the lock-screen notification, or **Hey Meta, start Cue Glasses** after Meta registration.
2. App plays a listening cue, starts Bluetooth SCO, and listens with Android `SpeechRecognizer`.
3. Transcript is posted to the selected relay as `POST /api/ask`.
4. App polls `GET /api/reply?requestId=...` until Cue answers.
5. App stops SCO, waits for the A2DP media route, and speaks the reply with an installed high-quality `TextToSpeech` voice.
6. App starts SCO again and listens for a follow-up. Silence or a stop phrase ends the session and releases the glasses mic.

Camera path:

- “Look at this” / “what is this” takes one glasses photo, uploads it, then turns the camera off.
- Cue receives a short-lived HTTPS `imageUrl` and curls the image. The webhook never carries base64.
- See [`android/DAT_INTEGRATION.md`](android/DAT_INTEGRATION.md) and [`docs/cue-webhook.md`](docs/cue-webhook.md).

## Repo structure

```text
.
├── README.md
├── docs/cue-webhook.md          # Cue routine contract, including image fetch
├── docs/supabase-images.sql     # Additive snapshot table for the Supabase store
├── docs/app-updates.md          # How to publish releases the in-app updater can find
├── relay/                       # Next.js App Router API for Vercel
│   ├── app/api/ask/route.ts
│   ├── app/api/reply/route.ts
│   ├── app/api/health/route.ts
│   ├── app/api/image/route.ts
│   ├── lib/                     # auth, store adapters, webhook signing
│   ├── tests/                   # Vitest route + unit tests
│   ├── vercel.json
│   └── .env.example
└── android/                     # Android 12+ companion (minSdk 31, targetSdk 35)
    ├── app/src/main/java/com/cueglasses/app/
    ├── DAT_INTEGRATION.md
    ├── local.properties.example
    └── gradlew
```

## Relay API

All mutating/polling routes use bearer tokens except the short-lived image download. Secrets come from environment variables only.

| Method | Path | Auth | Purpose |
| --- | --- | --- | --- |
| `GET` | `/api/health` | optional API token | Health check for **Test Connection** |
| `POST` | `/api/ask` | `RELAY_API_TOKEN` | Store a pending request and forward it to Cue |
| `GET` | `/api/reply?requestId=` | `RELAY_API_TOKEN` | Android poll: `{ status: "pending" \| "ready", replyText? }` |
| `POST` | `/api/reply` | `RELAY_CALLBACK_TOKEN` | Cue callback: `{ requestId, replyText }` |
| `POST` | `/api/image` | `RELAY_API_TOKEN` | Upload a glasses snapshot; returns `{ imageUrl, expiresAt }` |
| `GET` | `/api/image/{token}` | none; hard-to-guess token | Cue curls the snapshot until it expires |
| `GET` | `/api/app-update` | `RELAY_API_TOKEN` | Fallback update manifest if GitHub releases are private |
| `GET` | `/api/app-update/apk` | `RELAY_API_TOKEN` | Redirect to a short-lived APK download URL |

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

Production currently uses Supabase table `public.cue_relay_requests`. Photo questions also need the additive table in [`docs/supabase-images.sql`](docs/supabase-images.sql). Do not change `cue_relay_requests`.

If `CUE_WEBHOOK_SECRET` is set, outbound Cue calls include:

- `Authorization: Bearer <secret>`
- `X-Cue-Signature: sha256=<hmac-sha256 of the raw JSON body>`

## Deploy the relay to Vercel

The live project is `cue-glasses-relay` and currently deploys from GitHub `main` with **Root Directory** `relay`.

1. Merge this update to `main`, or deploy the branch after reviewing it.
2. Keep **Root Directory** `relay` and framework Next.js.
3. Existing env vars stay as they are: `RELAY_API_TOKEN`, `RELAY_CALLBACK_TOKEN`, `CUE_WEBHOOK_URL`, `CUE_WEBHOOK_SECRET`, `SUPABASE_URL`, `SUPABASE_SERVICE_ROLE_KEY`, `SUPABASE_RELAY_TABLE`.
4. Optional new env vars, both with safe defaults:
   - `SUPABASE_IMAGE_TABLE=cue_relay_images`
   - `RELAY_IMAGE_TTL_SECONDS=300`
5. In the shared Supabase project, run only [`docs/supabase-images.sql`](docs/supabase-images.sql). Touch no other tables.
6. Confirm `https://cue-glasses-relay.vercel.app/api/health` still returns `"ok": true`.
7. Confirm `POST /api/image` without a token returns 401.

Until the SQL is applied and this relay version is deployed, voice questions keep working and photo upload fails.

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
3. If `imageUrl` is present, `GET` that URL immediately and use the image. No token is required. The URL expires in a few minutes.
4. Do the assistant work.
5. `POST https://<project>.vercel.app/api/reply` with  
   `Authorization: Bearer $RELAY_CALLBACK_TOKEN` and  
   `{ "requestId": "<same id>", "replyText": "<spoken answer>" }`.

Keep `replyText` conversational. The glasses will speak it verbatim.

## Meta setup

Hands-free start and glasses photos need a Wearables Developer Center project. Voice over Tap to Talk still works before that.

Exact settings, signing values, and `local.properties` steps: [`android/DAT_INTEGRATION.md`](android/DAT_INTEGRATION.md).

Recommended spoken name: **Cue Glasses**. “Cue” is short and easier for Meta AI to miss.

## Build and sideload the Android app

Requirements: JDK 17+, Android SDK with platform 35/36.

```bash
cd android
# local.properties is gitignored; copy local.properties.example and point sdk.dir at your SDK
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

The 0.3.0 debug APK is signed with the same debug key as `v0.1.0-debug` and `v0.2.0-debug`, so `adb install -r` upgrades in place and keeps saved settings. v0.1.0 and v0.2.0 do not include the updater, so install 0.3.0 once by hand. Later builds can update from inside the app. See [`docs/app-updates.md`](docs/app-updates.md).

On first launch, grant Bluetooth, microphone, location/nearby Wi-Fi, and notifications. Then open Settings and tap **Allow glasses camera** if you want photo questions.

## First-run checklist

1. Open **Cue Glasses → Settings**.
2. Paste the Vercel URL and `RELAY_API_TOKEN`.
3. Optional: home Wi-Fi SSID + local mini-PC URL, leave **Auto-route to Local Server when on Home Wi-Fi** on.
4. Pick a speech engine and voice, then tap **Preview voice**. The choice is remembered.
5. Tap **Test Connection**.
6. Wear the glasses, tap **Test Glasses Audio**. You should hear the check phrase in the glasses on the clearer media speaker path.
7. Go back and tap **Tap to Talk**. Ask Cue something. After the reply, ask a follow-up or say “stop”.
8. In Settings, confirm the current version and tap **Check for updates**.

The lock-screen notification has the same **Tap to Talk** action.

## Spoken replies

Listening still uses the glasses microphones over Bluetooth SCO / HFP. That call-quality path makes speech sound muffled, so replies no longer play on it.

Meta’s audio guide documents A2DP as the high-quality output route for TTS, and HFP as the microphone route. The two profiles are mutually exclusive. The app therefore:

1. Uses SCO only while listening.
2. Stops SCO, waits for A2DP to come back, then speaks with `USAGE_MEDIA`.
3. Starts SCO again before the follow-up listen.

The waits are short and bounded so the start of a reply is not clipped and follow-up listening still uses the glasses mic.

By default the app picks the highest-quality offline English voice from the engines already installed on the phone. Settings lists every installed TTS engine, including engines added later. Preview plays a sample. No paid voice service is used.

## Hybrid routing rules

The app chooses **Home Local** only when all of these are true:

- Auto-route is on
- Current Wi-Fi SSID matches the saved home SSID
- Local mini-PC URL is set
- Local `/api/health` succeeds (when probing)

Otherwise it uses **Cloud Relay**. If the phone is on home Wi-Fi but the mini-PC is down, it falls back to Vercel automatically.

Phase 2 local server only needs to implement the same routes: `/api/health`, `/api/ask`, `/api/reply`, and `/api/image` if photo questions should work at home.

## Tests

```bash
cd relay && npm test
cd android && ./gradlew :app:testDebugUnitTest
```

Relay tests cover health, ask auth, webhook forward + HMAC, reply callback auth, polling, validation, image upload/download, update lookup, and the Upstash adapter.
