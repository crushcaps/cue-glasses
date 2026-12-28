import { describe, expect, it } from "vitest";
import { parseAskPayload, parseReplyPayload, parseRequestId } from "../lib/validate";

describe("payload validation", () => {
  it("accepts a well-formed ask payload", () => {
    const parsed = parseAskPayload({
      requestId: "req_12345678",
      text: "What's on my calendar?",
      source: "glasses",
      imageUrl: "https://example.com/snap.jpg",
    });
    expect(parsed.ok).toBe(true);
    if (parsed.ok) {
      expect(parsed.value.imageUrl).toBe("https://example.com/snap.jpg");
    }
  });

  it("rejects ask payloads with bad ids or empty text", () => {
    expect(parseAskPayload({ requestId: "short", text: "hi", source: "glasses" }).ok).toBe(false);
    expect(parseAskPayload({ requestId: "req_12345678", text: "  ", source: "glasses" }).ok).toBe(false);
    expect(parseAskPayload({ requestId: "req_12345678", text: "hi", source: "" }).ok).toBe(false);
  });

  it("accepts a well-formed reply payload", () => {
    const parsed = parseReplyPayload({ requestId: "req_12345678", replyText: "You have a 3pm." });
    expect(parsed).toEqual({
      ok: true,
      value: { requestId: "req_12345678", replyText: "You have a 3pm." },
    });
  });

  it("parses request ids from query strings", () => {
    expect(parseRequestId("req_12345678")).toBe("req_12345678");
    expect(parseRequestId("nope")).toBeNull();
  });
});
