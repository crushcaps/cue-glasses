import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { getStore, resetStoreCache, resetStoreForTests } from "../lib/store";
import { resetImageStoreCache, resetImageStoreForTests } from "../lib/images";

describe("store adapters", () => {
  beforeEach(() => {
    resetStoreCache();
    resetStoreForTests();
    resetImageStoreCache();
    resetImageStoreForTests();
    delete process.env.UPSTASH_REDIS_REST_URL;
    delete process.env.UPSTASH_REDIS_REST_TOKEN;
    delete process.env.KV_REST_API_URL;
    delete process.env.KV_REST_API_TOKEN;
    delete process.env.SUPABASE_URL;
    delete process.env.SUPABASE_SERVICE_ROLE_KEY;
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    resetStoreCache();
  });

  it("falls back to memory when no remote store is configured", async () => {
    const store = getStore();
    expect(store.kind).toBe("memory");
    await store.put({
      requestId: "req_memory01",
      status: "pending",
      text: "hello",
      source: "glasses",
      createdAt: Date.now(),
    });
    const loaded = await store.get("req_memory01");
    expect(loaded?.text).toBe("hello");
  });

  it("selects Upstash when REST credentials are present", async () => {
    resetStoreCache();
    process.env.UPSTASH_REDIS_REST_URL = "https://upstash.example.test";
    process.env.UPSTASH_REDIS_REST_TOKEN = "upstash-token";
    const fetchMock = vi.fn(async (_url: string, init?: RequestInit) => {
      const args = JSON.parse(String(init?.body)) as string[];
      if (args[0] === "SET") return Response.json({ result: "OK" });
      if (args[0] === "GET") {
        return Response.json({
          result: JSON.stringify({
            requestId: "req_upstash1",
            status: "pending",
            text: "hello",
            source: "glasses",
            createdAt: 1,
          }),
        });
      }
      return Response.json({ result: null });
    });
    vi.stubGlobal("fetch", fetchMock);

    const store = getStore();
    expect(store.kind).toBe("upstash");
    await store.put({
      requestId: "req_upstash1",
      status: "pending",
      text: "hello",
      source: "glasses",
      createdAt: 1,
    });
    const loaded = await store.get("req_upstash1");
    expect(loaded?.requestId).toBe("req_upstash1");
    expect(fetchMock).toHaveBeenCalled();
  });
});
