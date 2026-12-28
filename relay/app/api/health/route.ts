import { getStore } from "@/lib/store";
import { readBearerToken, tokensMatch } from "@/lib/auth";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

export async function GET(request: Request) {
  const store = getStore();
  const apiToken = process.env.RELAY_API_TOKEN?.trim();
  const provided = readBearerToken(request);
  const authenticated = Boolean(apiToken && tokensMatch(provided, apiToken));

  return Response.json({
    ok: true,
    service: "cue-glasses-relay",
    store: store.kind,
    webhookConfigured: Boolean(process.env.CUE_WEBHOOK_URL?.trim()),
    authenticated,
    time: new Date().toISOString(),
  });
}
