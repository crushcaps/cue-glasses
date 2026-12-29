export function jsonRequest(url: string, init: RequestInit & { token?: string } = {}): Request {
  const headers = new Headers(init.headers);
  if (init.token) headers.set("Authorization", `Bearer ${init.token}`);
  if (init.body && !headers.has("Content-Type")) {
    headers.set("Content-Type", "application/json");
  }
  return new Request(url, { ...init, headers });
}

export function setRelayEnv(): void {
  process.env.RELAY_API_TOKEN = "api-token-test";
  process.env.RELAY_CALLBACK_TOKEN = "callback-token-test";
  process.env.CUE_WEBHOOK_URL = "https://cue.example.test/webhook";
  process.env.CUE_WEBHOOK_SECRET = "webhook-secret-test";
  delete process.env.UPSTASH_REDIS_REST_URL;
  delete process.env.UPSTASH_REDIS_REST_TOKEN;
  delete process.env.KV_REST_API_URL;
  delete process.env.KV_REST_API_TOKEN;
  delete process.env.SUPABASE_URL;
  delete process.env.SUPABASE_SERVICE_ROLE_KEY;
  delete process.env.SUPABASE_IMAGE_TABLE;
  delete process.env.RELAY_IMAGE_TTL_SECONDS;
  delete process.env.GITHUB_TOKEN;
  delete process.env.GITHUB_RELEASE_TOKEN;
}
