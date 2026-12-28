import type { AskPayload, ReplyPayload } from "./types";

const REQUEST_ID = /^[A-Za-z0-9._:-]{8,128}$/;

export function parseAskPayload(body: unknown): { ok: true; value: AskPayload } | { ok: false; error: string } {
  if (!body || typeof body !== "object") return { ok: false, error: "invalid_json" };
  const input = body as Record<string, unknown>;
  const requestId = typeof input.requestId === "string" ? input.requestId.trim() : "";
  const text = typeof input.text === "string" ? input.text.trim() : "";
  const source = typeof input.source === "string" ? input.source.trim() : "";
  const imageUrl = typeof input.imageUrl === "string" ? input.imageUrl.trim() : undefined;

  if (!REQUEST_ID.test(requestId)) return { ok: false, error: "invalid_request_id" };
  if (!text) return { ok: false, error: "missing_text" };
  if (text.length > 8000) return { ok: false, error: "text_too_long" };
  if (!source) return { ok: false, error: "missing_source" };
  if (source.length > 64) return { ok: false, error: "source_too_long" };
  if (imageUrl) {
    try {
      const parsed = new URL(imageUrl);
      if (parsed.protocol !== "https:" && parsed.protocol !== "http:") {
        return { ok: false, error: "invalid_image_url" };
      }
    } catch {
      return { ok: false, error: "invalid_image_url" };
    }
  }

  return {
    ok: true,
    value: {
      requestId,
      text,
      source,
      ...(imageUrl ? { imageUrl } : {}),
    },
  };
}

export function parseReplyPayload(body: unknown): { ok: true; value: ReplyPayload } | { ok: false; error: string } {
  if (!body || typeof body !== "object") return { ok: false, error: "invalid_json" };
  const input = body as Record<string, unknown>;
  const requestId = typeof input.requestId === "string" ? input.requestId.trim() : "";
  const replyText = typeof input.replyText === "string" ? input.replyText.trim() : "";

  if (!REQUEST_ID.test(requestId)) return { ok: false, error: "invalid_request_id" };
  if (!replyText) return { ok: false, error: "missing_reply_text" };
  if (replyText.length > 16000) return { ok: false, error: "reply_text_too_long" };

  return { ok: true, value: { requestId, replyText } };
}

export function parseRequestId(value: string | null): string | null {
  if (!value) return null;
  const trimmed = value.trim();
  return REQUEST_ID.test(trimmed) ? trimmed : null;
}
