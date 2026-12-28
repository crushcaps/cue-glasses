import { authorizeApi, jsonError } from "@/lib/auth";
import { getStore } from "@/lib/store";
import { parseAskPayload } from "@/lib/validate";
import { forwardToCue } from "@/lib/webhook";
import type { RelayRecord } from "@/lib/types";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

export async function POST(request: Request) {
  const authError = authorizeApi(request);
  if (authError) return authError;

  let body: unknown;
  try {
    body = await request.json();
  } catch {
    return jsonError(400, "invalid_json");
  }

  const parsed = parseAskPayload(body);
  if (!parsed.ok) return jsonError(400, parsed.error);

  const store = getStore();
  const existing = await store.get(parsed.value.requestId);
  if (existing) {
    return Response.json({
      requestId: existing.requestId,
      status: existing.status,
      duplicate: true,
    });
  }

  const record: RelayRecord = {
    requestId: parsed.value.requestId,
    status: "pending",
    text: parsed.value.text,
    source: parsed.value.source,
    imageUrl: parsed.value.imageUrl,
    createdAt: Date.now(),
  };
  await store.put(record);

  const forwarded = await forwardToCue(parsed.value);
  if (!forwarded.ok) {
    const status = forwarded.error === "cue_webhook_url_not_configured" ? 503 : 502;
    return jsonError(status, forwarded.error, {
      requestId: record.requestId,
      webhookStatus: forwarded.status,
    });
  }

  return Response.json(
    {
      requestId: record.requestId,
      status: "pending",
    },
    { status: 202 },
  );
}
