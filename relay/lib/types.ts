export type AskPayload = {
  requestId: string;
  text: string;
  source: string;
  imageUrl?: string;
};

export type ReplyPayload = {
  requestId: string;
  replyText: string;
};

export type RelayStatus = "pending" | "ready";

export type RelayRecord = {
  requestId: string;
  status: RelayStatus;
  text: string;
  source: string;
  imageUrl?: string;
  replyText?: string;
  createdAt: number;
  repliedAt?: number;
};

export type StoreKind = "memory" | "upstash" | "vercel-kv" | "supabase";

export interface RelayStore {
  readonly kind: StoreKind;
  get(requestId: string): Promise<RelayRecord | null>;
  put(record: RelayRecord): Promise<void>;
}
