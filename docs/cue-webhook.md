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
  "imageUrl": "https://optional.example/snap.jpg",
  "replyUrlHint": "/api/reply"
}
```

Cue should accept the request quickly (HTTP 2xx). The actual answer is posted later.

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
