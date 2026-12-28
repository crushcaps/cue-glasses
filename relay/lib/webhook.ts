import { createHmac } from "node:crypto";
import type { AskPayload } from "./types";

export function signBody(body: string, secret: string): string {
  return createHmac("sha256", secret).update(body).digest("hex");
}

export async function forwardToCue(payload: AskPayload): Promise<{ ok: true } | { ok: false; error: string; status?: number }> {
  const webhookUrl = process.env.CUE_WEBHOOK_URL?.trim();
  if (!webhookUrl) {
    return { ok: false, error: "cue_webhook_url_not_configured" };
  }

  const body = JSON.stringify({
    requestId: payload.requestId,
    text: payload.text,
    source: payload.source,
    ...(payload.imageUrl ? { imageUrl: payload.imageUrl } : {}),
    replyUrlHint: "/api/reply",
  });

  const headers: Record<string, string> = {
    "Content-Type": "application/json",
    "User-Agent": "cue-glasses-relay/0.1",
  };

  const secret = process.env.CUE_WEBHOOK_SECRET?.trim();
  if (secret) {
    headers.Authorization = `Bearer ${secret}`;
    headers["X-Cue-Signature"] = `sha256=${signBody(body, secret)}`;
    headers["X-Cue-Timestamp"] = String(Date.now());
  }

  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 12_000);

  try {
    const response = await fetch(webhookUrl, {
      method: "POST",
      headers,
      body,
      signal: controller.signal,
    });
    if (!response.ok) {
      return { ok: false, error: "cue_webhook_rejected", status: response.status };
    }
    return { ok: true };
  } catch (error) {
    const message = error instanceof Error ? error.message : "cue_webhook_unreachable";
    return { ok: false, error: message.includes("abort") ? "cue_webhook_timeout" : "cue_webhook_unreachable" };
  } finally {
    clearTimeout(timeout);
  }
}
