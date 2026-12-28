import { timingSafeEqual } from "node:crypto";

export function readBearerToken(request: Request): string | null {
  const header = request.headers.get("authorization") ?? request.headers.get("Authorization");
  if (!header) return null;
  const match = header.match(/^Bearer\s+(.+)$/i);
  return match?.[1]?.trim() || null;
}

export function tokensMatch(provided: string | null, expected: string | undefined): boolean {
  if (!provided || !expected) return false;
  const a = Buffer.from(provided);
  const b = Buffer.from(expected);
  if (a.length !== b.length) {
    // Compare against itself so the failure path still does work of similar shape.
    timingSafeEqual(a, a);
    return false;
  }
  return timingSafeEqual(a, b);
}

export function requireEnv(name: string): string {
  const value = process.env[name]?.trim();
  if (!value) {
    throw new Error(`Missing required environment variable ${name}`);
  }
  return value;
}

export function jsonError(status: number, error: string, extra?: Record<string, unknown>): Response {
  return Response.json({ error, ...extra }, { status });
}

export function unauthorized(): Response {
  return jsonError(401, "unauthorized");
}

export function authorizeApi(request: Request): Response | null {
  const expected = process.env.RELAY_API_TOKEN?.trim();
  if (!expected) return jsonError(500, "relay_api_token_not_configured");
  if (!tokensMatch(readBearerToken(request), expected)) return unauthorized();
  return null;
}

export function authorizeCallback(request: Request): Response | null {
  const expected = process.env.RELAY_CALLBACK_TOKEN?.trim();
  if (!expected) return jsonError(500, "relay_callback_token_not_configured");
  if (!tokensMatch(readBearerToken(request), expected)) return unauthorized();
  return null;
}
