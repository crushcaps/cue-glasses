import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { GET as healthGet } from "../app/api/health/route";
import { POST as askPost } from "../app/api/ask/route";
import { GET as replyGet, POST as replyPost } from "../app/api/reply/route";
import { resetStoreCache, resetStoreForTests } from "../lib/store";
import { resetImageStoreCache, resetImageStoreForTests } from "../lib/images";
import { jsonRequest, setRelayEnv } from "./helpers";

const ASK_URL = "https://relay.test/api/ask";
const REPLY_URL = "https://relay.test/api/reply";
const HEALTH_URL = "https://relay.test/api/health";

describe("relay routes", () => {
  beforeEach(() => {
    setRelayEnv();
    resetStoreCache();
    resetStoreForTests();
    resetImageStoreCache();
    resetImageStoreForTests();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => new Response(JSON.stringify({ ok: true }), { status: 200 })),
    );
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    resetStoreCache();
    resetImageStoreCache();
  });

  it("GET /api/health reports service status without requiring a token", async () => {
    const response = await healthGet(new Request(HEALTH_URL));
    expect(response.status).toBe(200);
    const body = await response.json();
    expect(body.ok).toBe(true);
    expect(body.service).toBe("cue-glasses-relay");
    expect(body.store).toBe("memory");
    expect(body.webhookConfigured).toBe(true);
    expect(body.authenticated).toBe(false);
  });

  it("GET /api/health marks a valid API token as authenticated", async () => {
    const response = await healthGet(jsonRequest(HEALTH_URL, { token: "api-token-test" }));
    const body = await response.json();
    expect(body.authenticated).toBe(true);
  });

  it("POST /api/ask rejects missing bearer tokens", async () => {
    const response = await askPost(
      jsonRequest(ASK_URL, {
        method: "POST",
        body: JSON.stringify({
          requestId: "req_12345678",
          text: "Hello Cue",
          source: "glasses",
        }),
      }),
    );
    expect(response.status).toBe(401);
  });

  it("POST /api/ask stores a pending request and forwards it to Cue", async () => {
    const response = await askPost(
      jsonRequest(ASK_URL, {
        method: "POST",
        token: "api-token-test",
        body: JSON.stringify({
          requestId: "req_12345678",
          text: "What's the weather?",
          source: "glasses",
        }),
      }),
    );
    expect(response.status).toBe(202);
    expect(await response.json()).toEqual({ requestId: "req_12345678", status: "pending" });

    const fetchMock = globalThis.fetch as unknown as ReturnType<typeof vi.fn>;
    expect(fetchMock).toHaveBeenCalledTimes(1);
    const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect(url).toBe("https://cue.example.test/webhook");
    expect(init.method).toBe("POST");
    const headers = init.headers as Record<string, string>;
    expect(headers.Authorization).toBe("Bearer webhook-secret-test");
    expect(headers["X-Cue-Signature"]).toMatch(/^sha256=[0-9a-f]{64}$/);
    expect(JSON.parse(String(init.body))).toMatchObject({
      requestId: "req_12345678",
      text: "What's the weather?",
      source: "glasses",
    });
  });

  it("POST /api/ask still forwards an optional imageUrl", async () => {
    const response = await askPost(
      jsonRequest(ASK_URL, {
        method: "POST",
        token: "api-token-test",
        body: JSON.stringify({
          requestId: "req_image0001",
          text: "What is this?",
          source: "rayban-gen2",
          imageUrl: "https://relay.test/api/image/abcdefghijklmnopqrstuvwxyz0123456789ABCDE",
        }),
      }),
    );
    expect(response.status).toBe(202);
    const fetchMock = globalThis.fetch as unknown as ReturnType<typeof vi.fn>;
    const [, init] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect(JSON.parse(String(init.body))).toMatchObject({
      requestId: "req_image0001",
      imageUrl: "https://relay.test/api/image/abcdefghijklmnopqrstuvwxyz0123456789ABCDE",
    });
  });

  it("POST /api/ask is idempotent for a repeated requestId", async () => {
    const payload = {
      method: "POST" as const,
      token: "api-token-test",
      body: JSON.stringify({
        requestId: "req_duplicate1",
        text: "Repeat me",
        source: "glasses",
      }),
    };
    const first = await askPost(jsonRequest(ASK_URL, payload));
    expect(first.status).toBe(202);
    const second = await askPost(jsonRequest(ASK_URL, payload));
    expect(second.status).toBe(200);
    expect(await second.json()).toMatchObject({
      requestId: "req_duplicate1",
      status: "pending",
      duplicate: true,
    });
    expect(globalThis.fetch).toHaveBeenCalledTimes(1);
  });

  it("GET /api/reply returns pending until Cue posts a callback", async () => {
    await askPost(
      jsonRequest(ASK_URL, {
        method: "POST",
        token: "api-token-test",
        body: JSON.stringify({
          requestId: "req_pending01",
          text: "Ping",
          source: "glasses",
        }),
      }),
    );

    const pending = await replyGet(
      jsonRequest(`${REPLY_URL}?requestId=req_pending01`, { token: "api-token-test" }),
    );
    expect(pending.status).toBe(200);
    expect(await pending.json()).toEqual({ status: "pending" });
  });

  it("POST /api/reply rejects the Android API token", async () => {
    const response = await replyPost(
      jsonRequest(REPLY_URL, {
        method: "POST",
        token: "api-token-test",
        body: JSON.stringify({ requestId: "req_pending01", replyText: "Nope" }),
      }),
    );
    expect(response.status).toBe(401);
  });

  it("POST /api/reply stores Cue's answer and GET /api/reply returns it", async () => {
    await askPost(
      jsonRequest(ASK_URL, {
        method: "POST",
        token: "api-token-test",
        body: JSON.stringify({
          requestId: "req_ready0001",
          text: "Tell me a joke",
          source: "glasses",
        }),
      }),
    );

    const callback = await replyPost(
      jsonRequest(REPLY_URL, {
        method: "POST",
        token: "callback-token-test",
        body: JSON.stringify({
          requestId: "req_ready0001",
          replyText: "Glasses walk into a bar.",
        }),
      }),
    );
    expect(callback.status).toBe(200);
    expect(await callback.json()).toEqual({ requestId: "req_ready0001", status: "ready" });

    const ready = await replyGet(
      jsonRequest(`${REPLY_URL}?requestId=req_ready0001`, { token: "api-token-test" }),
    );
    expect(await ready.json()).toEqual({
      status: "ready",
      replyText: "Glasses walk into a bar.",
    });
  });

  it("POST /api/reply returns 404 for an unknown requestId", async () => {
    const response = await replyPost(
      jsonRequest(REPLY_URL, {
        method: "POST",
        token: "callback-token-test",
        body: JSON.stringify({ requestId: "req_missing01", replyText: "Hello" }),
      }),
    );
    expect(response.status).toBe(404);
  });

  it("POST /api/ask returns 503 when the Cue webhook URL is missing", async () => {
    delete process.env.CUE_WEBHOOK_URL;
    const response = await askPost(
      jsonRequest(ASK_URL, {
        method: "POST",
        token: "api-token-test",
        body: JSON.stringify({
          requestId: "req_nowebhook",
          text: "Hello",
          source: "glasses",
        }),
      }),
    );
    expect(response.status).toBe(503);
    expect(await response.json()).toMatchObject({ error: "cue_webhook_url_not_configured" });
  });
});
