# Cue webhook contract

The Vercel relay forwards each glasses question to `CUE_WEBHOOK_URL`.

## Relay → Cue

`POST $CUE_WEBHOOK_URL`

Headers:

- `Content-Type: application/json`
- `Authorization: Bearer $CUE_WEBHOOK_SECRET` (when the secret is set)
- `X-Cue-Signature: sha256=<hmac-sha256 of the raw body>` (when the secret is set)
- `X-Cue-Timestamp: <unix millis>`

Body:

```json
{
  "requestId": "req_abc123",
  "text": "What's on my calendar?",
  "source": "rayban-gen2",
  "imageUrl": "https://cue-glasses-relay.vercel.app/api/image/optional-hard-to-guess-token",
  "replyUrlHint": "/api/reply"
}
```

`imageUrl` is present only for “look at this” / “what is this” questions. The webhook body stays small: it never includes base64 image bytes.

Cue should accept the request quickly (HTTP 2xx). The actual answer is posted later.

## How Cue fetches a glasses photo

When `imageUrl` is present:

1. `GET` that HTTPS URL immediately. No Authorization header is required.
2. The path token is 32 random bytes, URL-safe, and unguessable.
3. A successful response is the raw image (`image/jpeg`, `image/png`, or `image/heic`) with `Cache-Control: no-store`.
4. The URL expires quickly (default 300 seconds). After that, `GET` returns 404.
5. Treat a missing, expired, or failed download as “no photo” and still answer the spoken question if you can.

Example:

```bash
curl -fsSL "$imageUrl" --output /tmp/cue-glasses-snap.jpg
```

The phone uploads the snapshot first with `POST /api/image` and `Authorization: Bearer $RELAY_API_TOKEN`. Cue never talks to that upload route.

## Cue → Relay

`POST https://<your-relay>.vercel.app/api/reply`

Headers:

- `Authorization: Bearer $RELAY_CALLBACK_TOKEN`
- `Content-Type: application/json`

Body:

```json
{
  "requestId": "req_abc123",
  "replyText": "You have a 3pm with Liz."
}
```

The Android app polls `GET /api/reply?requestId=req_abc123` with `Authorization: Bearer $RELAY_API_TOKEN` until `status` is `ready`.
