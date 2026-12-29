export type UpdateManifest = {
  applicationId: string;
  versionCode: number;
  versionName: string;
  apkAsset: string;
  sha256: string;
  notes?: string;
};

const SHA256 = /^[0-9a-f]{64}$/;

export function parseUpdateManifest(raw: string): UpdateManifest | null {
  try {
    const json = JSON.parse(raw) as Record<string, unknown>;
    const applicationId = typeof json.applicationId === "string" ? json.applicationId.trim() : "";
    const versionCode = typeof json.versionCode === "number" ? json.versionCode : Number(json.versionCode);
    const versionName = typeof json.versionName === "string" ? json.versionName.trim() : "";
    const apkAsset = typeof json.apkAsset === "string" && json.apkAsset.trim() ? json.apkAsset.trim() : "cue-glasses-debug.apk";
    const sha256 = typeof json.sha256 === "string" ? json.sha256.trim().toLowerCase() : "";
    const notes = typeof json.notes === "string" ? json.notes : undefined;
    if (applicationId !== "com.cueglasses.app") return null;
    if (!Number.isInteger(versionCode) || versionCode <= 0 || !versionName) return null;
    if (!SHA256.test(sha256)) return null;
    return { applicationId, versionCode, versionName, apkAsset, sha256, notes };
  } catch {
    return null;
  }
}
