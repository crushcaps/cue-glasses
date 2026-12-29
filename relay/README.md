# Cue Glasses Relay

Lightweight Next.js App Router API for Vercel. The Android app posts questions here when Cory is away from home; Cue's webhook routine posts the spoken reply back.

Photo questions upload a snapshot to `POST /api/image`. Cue then curls the short-lived `imageUrl` from the webhook body.

If the GitHub repo becomes private, `GET /api/app-update` can serve the Android updater using a server-side `GITHUB_RELEASE_TOKEN`. Do not put that token in the app.

See the root `README.md` for deploy steps, environment variables, and the Cue webhook contract.
