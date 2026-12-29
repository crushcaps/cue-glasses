import { authorizeApi, jsonError } from "@/lib/auth";
import { resolveApkDownloadUrl, resolveLatestUpdate } from "@/lib/appUpdate";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

export async function GET(request: Request) {
  const authError = authorizeApi(request);
  if (authError) return authError;

  const update = await resolveLatestUpdate();
  if (!update) return jsonError(404, "no_update_release");

  const downloadUrl = await resolveApkDownloadUrl(update.apkAssetId, update.apkBrowserUrl);
  if (!downloadUrl) return jsonError(502, "apk_download_unavailable");

  return new Response(null, {
    status: 302,
    headers: {
      Location: downloadUrl,
      "Cache-Control": "no-store",
    },
  });
}
