import type { RelayRecord, RelayStore, StoreKind } from "./types";

const DEFAULT_TTL_SECONDS = 600;

export function ttlSeconds(): number {
  const raw = Number(process.env.RELAY_TTL_SECONDS ?? DEFAULT_TTL_SECONDS);
  if (!Number.isFinite(raw) || raw < 30) return DEFAULT_TTL_SECONDS;
  return Math.min(Math.floor(raw), 86_400);
}

function recordKey(requestId: string): string {
  return `cue:relay:${requestId}`;
}

class MemoryStore implements RelayStore {
  readonly kind: StoreKind = "memory";
  private readonly records = new Map<string, { record: RelayRecord; expiresAt: number }>();

  async get(requestId: string): Promise<RelayRecord | null> {
    this.gc();
    const entry = this.records.get(requestId);
    if (!entry) return null;
    if (entry.expiresAt <= Date.now()) {
      this.records.delete(requestId);
      return null;
    }
    return entry.record;
  }

  async put(record: RelayRecord): Promise<void> {
    this.gc();
    this.records.set(record.requestId, {
      record,
      expiresAt: Date.now() + ttlSeconds() * 1000,
    });
  }

  clear(): void {
    this.records.clear();
  }

  private gc(): void {
    const now = Date.now();
    for (const [key, entry] of this.records) {
      if (entry.expiresAt <= now) this.records.delete(key);
    }
  }
}

class RedisRestStore implements RelayStore {
  constructor(
    readonly kind: StoreKind,
    private readonly url: string,
    private readonly token: string,
  ) {}

  async get(requestId: string): Promise<RelayRecord | null> {
    const result = await this.command(["GET", recordKey(requestId)]);
    if (typeof result !== "string" || !result) return null;
    return JSON.parse(result) as RelayRecord;
  }

  async put(record: RelayRecord): Promise<void> {
    await this.command(["SET", recordKey(record.requestId), JSON.stringify(record), "EX", String(ttlSeconds())]);
  }

  private async command(args: string[]): Promise<unknown> {
    const response = await fetch(this.url, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${this.token}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify(args),
    });
    if (!response.ok) {
      throw new Error(`redis_rest_${response.status}`);
    }
    const payload = (await response.json()) as { result?: unknown; error?: string };
    if (payload.error) throw new Error(payload.error);
    return payload.result ?? null;
  }
}

class SupabaseStore implements RelayStore {
  readonly kind: StoreKind = "supabase";

  constructor(
    private readonly url: string,
    private readonly serviceRoleKey: string,
    private readonly table: string,
  ) {}

  async get(requestId: string): Promise<RelayRecord | null> {
    const endpoint = new URL(`/rest/v1/${this.table}`, this.url);
    endpoint.searchParams.set("request_id", `eq.${requestId}`);
    endpoint.searchParams.set("select", "*");
    const response = await fetch(endpoint, {
      headers: this.headers(),
    });
    if (!response.ok) throw new Error(`supabase_get_${response.status}`);
    const rows = (await response.json()) as Array<Record<string, unknown>>;
    const row = rows[0];
    if (!row) return null;
    return {
      requestId: String(row.request_id),
      status: row.status === "ready" ? "ready" : "pending",
      text: String(row.text ?? ""),
      source: String(row.source ?? ""),
      imageUrl: typeof row.image_url === "string" ? row.image_url : undefined,
      replyText: typeof row.reply_text === "string" ? row.reply_text : undefined,
      createdAt: Date.parse(String(row.created_at ?? "")) || Date.now(),
      repliedAt: row.replied_at ? Date.parse(String(row.replied_at)) : undefined,
    };
  }

  async put(record: RelayRecord): Promise<void> {
    const endpoint = new URL(`/rest/v1/${this.table}`, this.url);
    const response = await fetch(endpoint, {
      method: "POST",
      headers: {
        ...this.headers(),
        Prefer: "resolution=merge-duplicates,return=minimal",
      },
      body: JSON.stringify({
        request_id: record.requestId,
        status: record.status,
        text: record.text,
        source: record.source,
        image_url: record.imageUrl ?? null,
        reply_text: record.replyText ?? null,
        created_at: new Date(record.createdAt).toISOString(),
        replied_at: record.repliedAt ? new Date(record.repliedAt).toISOString() : null,
      }),
    });
    if (!response.ok) throw new Error(`supabase_put_${response.status}`);
  }

  private headers(): Record<string, string> {
    return {
      apikey: this.serviceRoleKey,
      Authorization: `Bearer ${this.serviceRoleKey}`,
      "Content-Type": "application/json",
    };
  }
}

const memoryStore = new MemoryStore();
let cachedStore: RelayStore | null = null;

export function resetStoreForTests(): void {
  memoryStore.clear();
  cachedStore = memoryStore;
}

export function getStoreKind(): StoreKind {
  const upstashUrl = process.env.UPSTASH_REDIS_REST_URL?.trim();
  const upstashToken = process.env.UPSTASH_REDIS_REST_TOKEN?.trim();
  if (upstashUrl && upstashToken) return "upstash";

  const kvUrl = process.env.KV_REST_API_URL?.trim();
  const kvToken = process.env.KV_REST_API_TOKEN?.trim();
  if (kvUrl && kvToken) return "vercel-kv";

  const supabaseUrl = process.env.SUPABASE_URL?.trim();
  const supabaseKey = process.env.SUPABASE_SERVICE_ROLE_KEY?.trim();
  if (supabaseUrl && supabaseKey) return "supabase";

  return "memory";
}

export function getStore(): RelayStore {
  if (cachedStore) return cachedStore;

  const upstashUrl = process.env.UPSTASH_REDIS_REST_URL?.trim();
  const upstashToken = process.env.UPSTASH_REDIS_REST_TOKEN?.trim();
  if (upstashUrl && upstashToken) {
    cachedStore = new RedisRestStore("upstash", upstashUrl.replace(/\/$/, ""), upstashToken);
    return cachedStore;
  }

  const kvUrl = process.env.KV_REST_API_URL?.trim();
  const kvToken = process.env.KV_REST_API_TOKEN?.trim();
  if (kvUrl && kvToken) {
    cachedStore = new RedisRestStore("vercel-kv", kvUrl.replace(/\/$/, ""), kvToken);
    return cachedStore;
  }

  const supabaseUrl = process.env.SUPABASE_URL?.trim();
  const supabaseKey = process.env.SUPABASE_SERVICE_ROLE_KEY?.trim();
  if (supabaseUrl && supabaseKey) {
    const table = process.env.SUPABASE_RELAY_TABLE?.trim() || "cue_relay_requests";
    cachedStore = new SupabaseStore(supabaseUrl.replace(/\/$/, ""), supabaseKey, table);
    return cachedStore;
  }

  cachedStore = memoryStore;
  return cachedStore;
}

export function resetStoreCache(): void {
  cachedStore = null;
}
