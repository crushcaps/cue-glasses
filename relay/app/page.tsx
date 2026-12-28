export default function HomePage() {
  return (
    <main style={{ maxWidth: 640, margin: "0 auto", padding: "48px 24px" }}>
      <p style={{ letterSpacing: "0.12em", textTransform: "uppercase", color: "#8ea0b5" }}>
        Cue Glasses
      </p>
      <h1 style={{ fontSize: 36, margin: "8px 0 16px" }}>Relay is running</h1>
      <p style={{ lineHeight: 1.6, color: "#c5d0db" }}>
        This Vercel app is the away-from-home bridge between the Android companion
        and Cue. Use <code>GET /api/health</code> to confirm the deployment.
      </p>
    </main>
  );
}
