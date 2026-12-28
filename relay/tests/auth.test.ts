import { describe, expect, it } from "vitest";
import { readBearerToken, tokensMatch } from "../lib/auth";

describe("auth helpers", () => {
  it("reads a bearer token", () => {
    const request = new Request("https://relay.test/api/health", {
      headers: { Authorization: "Bearer abc123" },
    });
    expect(readBearerToken(request)).toBe("abc123");
  });

  it("rejects missing or malformed authorization", () => {
    expect(readBearerToken(new Request("https://relay.test"))).toBeNull();
    expect(
      readBearerToken(
        new Request("https://relay.test", { headers: { Authorization: "Basic abc" } }),
      ),
    ).toBeNull();
  });

  it("compares tokens in constant time", () => {
    expect(tokensMatch("same-token", "same-token")).toBe(true);
    expect(tokensMatch("same-token", "other-token")).toBe(false);
    expect(tokensMatch(null, "same-token")).toBe(false);
    expect(tokensMatch("short", "much-longer-token")).toBe(false);
  });
});
