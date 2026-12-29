import { randomBytes } from "node:crypto";
import { getStoreKind } from "./store";

export type StoredImage = {
  token: string;
  contentType: string;
  bytes: Buffer;
  expiresAt: number;
};

export interface ImageStore {
  put(image: StoredImage): Promise<void>;
  get(token: string): Promise<StoredImage | null>;
}

const DEFAULT_IMAGE_TTL_SECONDS = 300;
const MAX_IMAGE_BYTES = 2_500_000;
const TOKEN_PATTERN = /^[A-Za-z0-9_-]{32,128}$/;

export function imageTtlSeconds(): number {
  const raw = Number(process.env.RELAY_IMAGE_TTL_SECONDS ?? DEFAULT_IMAGE_TTL_SECONDS);
  if (!Number.isFinite(raw) || raw < 30) return DEFAULT_IMAGE_TTL_SECONDS;
  return Math.min(Math.floor(raw), 3_600);
}

export function maxImageBytes(): number {
  return MAX_IMAGE_BYTES;
}

export function createImageToken(): string {
  return randomBytes(32).toString("base64url");
}

export function parseImageToken(value: string | null | undefined): string | null {
  if (!value) return null;
  const trimmed = value.trim();
  return TOKEN_PATTERN.test(trimmed) ? trimmed : null;
}

export function detectImageContentType(bytes: Buffer, declared?: string | null): string | null {
  if (bytes.length >= 3 && bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff) {
    return "image/jpeg";
  }
  if (
    bytes.length >= 8 &&
    bytes[0] === 0x89 &&
    bytes[1] === 0x50 &&
    bytes[2] === 0x4e &&
    bytes[3] === 0x47
  ) {
    return "image/png";
  }
  if (bytes.length >= 12 && bytes.subarray(4, 8).toString("ascii") === "ftyp") {
    const brand = bytes.subarray(8, 12).toString("ascii");
    if (brand.startsWith("hei") || brand.startsWith("mif") || brand === "heic" || brand === "heix") {
      return "image/heic";
    }
  }
  const normalized = declared?.split(";")[0]?.trim().toLowerCase();
  if (normalized === "image/jpeg" || normalized === "image/png" || normalized === "image/heic") {
    return normalized;
  }
  return null;
}

class MemoryImageStore implements ImageStore {
  private readonly images = new Map<string, StoredImage>();

  async put(image: StoredImage): Promise<void> {
    this.gc();
    this.images.set(image.token, image);
  }

  async get(token: string): Promise<StoredImage | null> {
    this.gc();
    const image = this.images.get(token);
    if (!image) return null;
    if (image.expiresAt <= Date.now()) {
      this.images.delete(token);
      return null;
    }
    return image;
  }

  clear(): void {
    this.images.clear();
  }

  private gc(): void {
    const now = Date.now();
    for (const [token, image] of this.images) {
      if (image.expiresAt <= now) this.images.delete(token);
    }
  }
}

class RedisImageStore implements ImageStore {
  constructor(
    private readonly url: string,
    private readonly token: string,
  ) {}

  async put(image: StoredImage): Promise<void> {
    const ttl = Math.max(1, Math.ceil((image.expiresAt - Date.now()) / 1000));
    await this.command([
      "SET",
      imageKey(image.token),
      JSON.stringify({
        contentType: image.contentType,
        base64: image.bytes.toString("base64"),
        expiresAt: image.expiresAt,
      }),
      "EX",
      String(ttl),
    ]);
  }

  async get(token: string): Promise<StoredImage | null> {
    const result = await this.command(["GET", imageKey(token)]);
    if (typeof result !== "string" || !result) return null;
    const parsed = JSON.parse(result) as { contentType?: string; base64?: string; expiresAt?: number };
    if (!parsed.base64 || !parsed.contentType) return null;
    const expiresAt = Number(parsed.expiresAt ?? 0);
    if (expiresAt && expiresAt <= Date.now()) return null;
    return {
      token,
      contentType: parsed.contentType,
      bytes: Buffer.from(parsed.base64, "base64"),
      expiresAt: expiresAt || Date.now() + imageTtlSeconds() * 1000,
    };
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
    if (!response.ok) throw new Error(`redis_rest_${response.status}`);
    const payload = (await response.json()) as { result?: unknown; error?: string };
    if (payload.error) throw new Error(payload.error);
    return payload.result ?? null;
  }
}

class SupabaseImageStore implements ImageStore {
  constructor(
    private readonly url: string,
    private readonly serviceRoleKey: string,
    private readonly table: string,
  ) {}

  async put(image: StoredImage): Promise<void> {
    await this.deleteExpired();
    const endpoint = new URL(`/rest/v1/${this.table}`, this.url);
    const response = await fetch(endpoint, {
      method: "POST",
      headers: {
        ...this.headers(),
        Prefer: "resolution=merge-duplicates,return=minimal",
      },
      body: JSON.stringify({
        token: image.token,
        content_type: image.contentType,
        image_base64: image.bytes.toString("base64"),
        expires_at: new Date(image.expiresAt).toISOString(),
      }),
    });
    if (!response.ok) throw new Error(`supabase_image_put_${response.status}`);
  }

  async get(token: string): Promise<StoredImage | null> {
    const endpoint = new URL(`/rest/v1/${this.table}`, this.url);
    endpoint.searchParams.set("token", `eq.${token}`);
    endpoint.searchParams.set("select", "token,content_type,image_base64,expires_at");
    const response = await fetch(endpoint, { headers: this.headers() });
    if (!response.ok) throw new Error(`supabase_image_get_${response.status}`);
    const rows = (await response.json()) as Array<Record<string, unknown>>;
    const row = rows[0];
    if (!row) return null;
    const expiresAt = Date.parse(String(row.expires_at ?? ""));
    if (!Number.isFinite(expiresAt) || expiresAt <= Date.now()) {
      await this.deleteToken(token);
      return null;
    }
    const base64 = typeof row.image_base64 === "string" ? row.image_base64 : "";
    if (!base64) return null;
    return {
      token,
      contentType: String(row.content_type ?? "image/jpeg"),
      bytes: Buffer.from(base64, "base64"),
      expiresAt,
    };
  }

  private async deleteExpired(): Promise<void> {
    const endpoint = new URL(`/rest/v1/${this.table}`, this.url);
    endpoint.searchParams.set("expires_at", `lt.${new Date().toISOString()}`);
    await fetch(endpoint, {
      method: "DELETE",
      headers: this.headers(),
    }).catch(() => undefined);
  }

  private async deleteToken(token: string): Promise<void> {
    const endpoint = new URL(`/rest/v1/${this.table}`, this.url);
    endpoint.searchParams.set("token", `eq.${token}`);
    await fetch(endpoint, {
      method: "DELETE",
      headers: this.headers(),
    }).catch(() => undefined);
  }

  private headers(): Record<string, string> {
    return {
      apikey: this.serviceRoleKey,
      Authorization: `Bearer ${this.serviceRoleKey}`,
      "Content-Type": "application/json",
    };
  }
}

const memoryImages = new MemoryImageStore();
let cachedImages: ImageStore | null = null;

export function resetImageStoreForTests(): void {
  memoryImages.clear();
  cachedImages = memoryImages;
}

export function resetImageStoreCache(): void {
  cachedImages = null;
}

export function getImageStore(): ImageStore {
  if (cachedImages) return cachedImages;

  const kind = getStoreKind();
  if (kind === "upstash") {
    cachedImages = new RedisImageStore(
      process.env.UPSTASH_REDIS_REST_URL!.trim().replace(/\/$/, ""),
      process.env.UPSTASH_REDIS_REST_TOKEN!.trim(),
    );
    return cachedImages;
  }
  if (kind === "vercel-kv") {
    cachedImages = new RedisImageStore(
      process.env.KV_REST_API_URL!.trim().replace(/\/$/, ""),
      process.env.KV_REST_API_TOKEN!.trim(),
    );
    return cachedImages;
  }
  if (kind === "supabase") {
    const table = process.env.SUPABASE_IMAGE_TABLE?.trim() || "cue_relay_images";
    cachedImages = new SupabaseImageStore(
      process.env.SUPABASE_URL!.trim().replace(/\/$/, ""),
      process.env.SUPABASE_SERVICE_ROLE_KEY!.trim(),
      table,
    );
    return cachedImages;
  }

  cachedImages = memoryImages;
  return cachedImages;
}

function imageKey(token: string): string {
  return `cue:image:${token}`;
}

export function publicOrigin(request: Request): string {
  const url = new URL(request.url);
  const proto = request.headers.get("x-forwarded-proto")?.split(",")[0]?.trim() || url.protocol.replace(":", "");
  const host =
    request.headers.get("x-forwarded-host")?.split(",")[0]?.trim() ||
    request.headers.get("host") ||
    url.host;
  return `${proto}://${host}`;
}
