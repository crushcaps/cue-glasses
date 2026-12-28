import { createHmac } from "node:crypto";
import { describe, expect, it } from "vitest";
import { signBody } from "../lib/webhook";

describe("webhook signing", () => {
  it("signs the raw JSON body with HMAC-SHA256", () => {
    const body = JSON.stringify({ requestId: "req_12345678", text: "hello" });
    const secret = "webhook-secret-test";
    const expected = createHmac("sha256", secret).update(body).digest("hex");
    expect(signBody(body, secret)).toBe(expected);
  });
});
