import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { GET as updateGet } from "../app/api/app-update/route";
import { GET as apkGet } from "../app/api/app-update/apk/route";
import { jsonRequest, setRelayEnv } from "./helpers";

const UPDATE_URL = "https://relay.test/api/app-update";
const APK_URL = "https://relay.test/api/app-update/apk";
const MANIFEST = {
  applicationId: "com.cueglasses.app",
  versionCode: 3,
  versionName: "0.3.0-updater",
  apkAsset: "cue-glasses-debug.apk",
  sha256: "a".repeat(64),
};

describe("relay app updates", () => {
  beforeEach(() => {
    setRelayEnv();
    delete process.env.GITHUB_TOKEN;
    delete process.env.GITHUB_RELEASE_TOKEN;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        const url = String(input);
        if (url.includes("/releases?")) {
          return Response.json([
            {
              tag_name: "v0.3.0-debug",
              draft: false,
              assets: [
                {
                  id: 11,
                  name: "cue-glasses-update.json",
                  url: "https://api.github.test/manifest",
                  browser_download_url: "https://github.test/manifest",
                },
                {
                  id: 12,
                  name: "cue-glasses-debug.apk",
                  url: "https://api.github.test/apk",
                  browser_download_url: "https://github.test/cue-glasses-debug.apk",
                },
              ],
            },
          ]);
        }
        if (url.includes("manifest")) {
          return new Response(JSON.stringify(MANIFEST), { status: 200 });
        }
        if (url.includes("/releases/assets/12")) {
          return new Response(null, {
            status: 302,
            headers: { Location: "https://release-assets.githubusercontent.com/signed-apk" },
          });
        }
        return new Response("missing", { status: 404 });
      }),
    );
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it("rejects unauthenticated update checks", async () => {
    const response = await updateGet(new Request(UPDATE_URL));
    expect(response.status).toBe(401);
  });

  it("returns the newest release manifest and a relay APK URL", async () => {
    const response = await updateGet(jsonRequest(UPDATE_URL, { token: "api-token-test" }));
    expect(response.status).toBe(200);
    expect(await response.json()).toMatchObject({
      versionCode: 3,
      versionName: "0.3.0-updater",
      apkUrl: "https://relay.test/api/app-update/apk",
    });
  });

  it("redirects APK downloads to a short-lived GitHub URL", async () => {
    process.env.GITHUB_RELEASE_TOKEN = "server-side-token";
    const response = await apkGet(jsonRequest(APK_URL, { token: "api-token-test" }));
    expect(response.status).toBe(302);
    expect(response.headers.get("Location")).toBe("https://release-assets.githubusercontent.com/signed-apk");
  });
});
