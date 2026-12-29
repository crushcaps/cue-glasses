-- Additive only. Do not alter public.cue_relay_requests or any other table.
-- Run this in the Cue Glasses Supabase project before photo questions will work
-- against production. The relay uses the service role key and does not need
-- anon/authenticated policies.

create table if not exists public.cue_relay_images (
  token text primary key,
  content_type text not null,
  image_base64 text not null,
  expires_at timestamptz not null
);

create index if not exists cue_relay_images_expires_at_idx
  on public.cue_relay_images (expires_at);

alter table public.cue_relay_images enable row level security;
