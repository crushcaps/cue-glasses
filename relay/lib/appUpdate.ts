import { UpdateManifest, parseUpdateManifest } from "./updateManifest";

const GITHUB_RELEASES_URL = "https://api.github.com/repos/crushcaps/cue-glasses/releases?per_page=30";
const MANIFEST_ASSET = "cue-glasses-update.json";

export type GithubAsset = {
  id: number;
  name: string;
  browser_download_url?: string;
  url?: string;
};

export type GithubRelease = {
  tag_name?: string;
  draft?: boolean;
  assets?: GithubAsset[];
};

export type ResolvedUpdate = {
  manifest: UpdateManifest;
  apkAssetId: number;
  apkBrowserUrl: string | null;
};

function githubHeaders(): HeadersInit {
  const headers: Record<string, string> = {
    Accept: "application/vnd.github+json",
    "User-Agent": "cue-glasses-relay",
    "X-GitHub-Api-Version": "2022-11-28",
  };
  const token = process.env.GITHUB_RELEASE_TOKEN?.trim() || process.env.GITHUB_TOKEN?.trim();
  if (token) headers.Authorization = `Bearer ${token}`;
  return headers;
}

export async function resolveLatestUpdate(): Promise<ResolvedUpdate | null> {
  const response = await fetch(GITHUB_RELEASES_URL, { headers: githubHeaders(), cache: "no-store" });
  if (!response.ok) return null;
  const releases = (await response.json()) as GithubRelease[];
  let best: ResolvedUpdate | null = null;

  for (const release of releases) {
    if (release.draft) continue;
    const assets = release.assets ?? [];
    const manifestAsset = assets.find((asset) => asset.name === MANIFEST_ASSET);
    const apkAsset = assets.find((asset) => asset.name === "cue-glasses-debug.apk");
    if (!manifestAsset || !apkAsset) continue;
    const manifestResponse = await fetch(manifestAsset.url || manifestAsset.browser_download_url || "", {
      headers: {
        ...githubHeaders(),
        Accept: "application/octet-stream",
      },
      cache: "no-store",
      redirect: "follow",
    });
    if (!manifestResponse.ok) continue;
    const manifest = parseUpdateManifest(await manifestResponse.text());
    if (!manifest) continue;
    if (!best || manifest.versionCode > best.manifest.versionCode) {
      best = {
        manifest,
        apkAssetId: apkAsset.id,
        apkBrowserUrl: apkAsset.browser_download_url ?? null,
      };
    }
  }
  return best;
}

export async function resolveApkDownloadUrl(assetId: number, browserUrl: string | null): Promise<string | null> {
  const token = process.env.GITHUB_RELEASE_TOKEN?.trim() || process.env.GITHUB_TOKEN?.trim();
  if (!token && browserUrl) return browserUrl;

  const response = await fetch(`https://api.github.com/repos/crushcaps/cue-glasses/releases/assets/${assetId}`, {
    headers: {
      ...githubHeaders(),
      Accept: "application/octet-stream",
    },
    redirect: "manual",
    cache: "no-store",
  });
  if (response.status >= 300 && response.status < 400) {
    return response.headers.get("location");
  }
  if (response.ok && browserUrl) return browserUrl;
  return null;
}
