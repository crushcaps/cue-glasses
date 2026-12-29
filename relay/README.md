# Cue Glasses Relay

Lightweight Next.js App Router API for Vercel. The Android app posts questions here when Cory is away from home; Cue's webhook routine posts the spoken reply back.

Photo questions upload a snapshot to `POST /api/image`. Cue then curls the short-lived `imageUrl` from the webhook body.

See the root `README.md` for deploy steps, environment variables, and the Cue webhook contract.
