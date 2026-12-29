import { afterEach, beforeEach, describe, expect, it } from "vitest";
import { POST as imagePost } from "../app/api/image/route";
import { GET as imageGet } from "../app/api/image/[token]/route";
import { resetImageStoreCache, resetImageStoreForTests } from "../lib/images";
import { resetStoreCache, resetStoreForTests } from "../lib/store";
import { setRelayEnv } from "./helpers";

const JPEG = Buffer.from([0xff, 0xd8, 0xff, 0xd9, 0x00, 0x01, 0x02, 0x03]);

describe("relay images", () => {
  beforeEach(() => {
    setRelayEnv();
    resetStoreCache();
    resetStoreForTests();
    resetImageStoreCache();
    resetImageStoreForTests();
  });

  afterEach(() => {
    resetStoreCache();
    resetImageStoreCache();
  });

  it("rejects unauthenticated uploads", async () => {
    const response = await imagePost(
      new Request("https://relay.test/api/image", {
        method: "POST",
        headers: { "Content-Type": "image/jpeg" },
        body: JPEG,
      }),
    );
    expect(response.status).toBe(401);
  });

  it("stores a JPEG and serves it from a hard-to-guess HTTPS URL", async () => {
    const upload = await imagePost(
      new Request("https://relay.test/api/image", {
        method: "POST",
        headers: {
          Authorization: "Bearer api-token-test",
          "Content-Type": "image/jpeg",
        },
        body: JPEG,
      }),
    );
    expect(upload.status).toBe(201);
    const body = await upload.json();
    expect(body.imageUrl).toMatch(/^https:\/\/relay\.test\/api\/image\/[A-Za-z0-9_-]{32,}$/);
    expect(body.contentType).toBe("image/jpeg");

    const token = String(body.imageUrl).split("/").pop()!;
    const download = await imageGet(new Request(body.imageUrl), {
      params: Promise.resolve({ token }),
    });
    expect(download.status).toBe(200);
    expect(download.headers.get("Content-Type")).toBe("image/jpeg");
    expect(Buffer.from(await download.arrayBuffer()).equals(JPEG)).toBe(true);
  });

  it("returns 404 for an unknown image token", async () => {
    const token = "a".repeat(43);
    const download = await imageGet(new Request(`https://relay.test/api/image/${token}`), {
      params: Promise.resolve({ token }),
    });
    expect(download.status).toBe(404);
  });

  it("returns 404 after a stored image expires", async () => {
    const { getImageStore } = await import("../lib/images");
    const token = "b".repeat(43);
    await getImageStore().put({
      token,
      contentType: "image/jpeg",
      bytes: JPEG,
      expiresAt: Date.now() - 1,
    });
    const download = await imageGet(new Request(`https://relay.test/api/image/${token}`), {
      params: Promise.resolve({ token }),
    });
    expect(download.status).toBe(404);
  });
});
