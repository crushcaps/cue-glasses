import { authorizeApi, authorizeCallback, jsonError } from "@/lib/auth";
import { getStore } from "@/lib/store";
import { parseReplyPayload, parseRequestId } from "@/lib/validate";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

export async function POST(request: Request) {
  const authError = authorizeCallback(request);
  if (authError) return authError;

  let body: unknown;
  try {
    body = await request.json();
  } catch {
    return jsonError(400, "invalid_json");
  }

  const parsed = parseReplyPayload(body);
  if (!parsed.ok) return jsonError(400, parsed.error);

  const store = getStore();
  const existing = await store.get(parsed.value.requestId);
  if (!existing) return jsonError(404, "unknown_request_id");

  await store.put({
    ...existing,
    status: "ready",
    replyText: parsed.value.replyText,
    repliedAt: Date.now(),
  });

  return Response.json({
    requestId: parsed.value.requestId,
    status: "ready",
  });
}

export async function GET(request: Request) {
  const authError = authorizeApi(request);
  if (authError) return authError;

  const url = new URL(request.url);
  const requestId = parseRequestId(url.searchParams.get("requestId"));
  if (!requestId) return jsonError(400, "invalid_request_id");

  const record = await getStore().get(requestId);
  if (!record) return jsonError(404, "unknown_request_id");

  if (record.status === "ready") {
    return Response.json({
      status: "ready",
      replyText: record.replyText ?? "",
    });
  }

  return Response.json({ status: "pending" });
}
