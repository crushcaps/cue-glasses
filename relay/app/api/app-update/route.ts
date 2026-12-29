import { authorizeApi, jsonError } from "@/lib/auth";
import { resolveLatestUpdate } from "@/lib/appUpdate";
import { publicOrigin } from "@/lib/images";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

export async function GET(request: Request) {
  const authError = authorizeApi(request);
  if (authError) return authError;

  const update = await resolveLatestUpdate();
  if (!update) return jsonError(404, "no_update_release");

  return Response.json({
    ...update.manifest,
    apkUrl: `${publicOrigin(request)}/api/app-update/apk`,
  });
}
