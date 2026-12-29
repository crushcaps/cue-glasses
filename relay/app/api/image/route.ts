import { authorizeApi, jsonError } from "@/lib/auth";
import {
  createImageToken,
  detectImageContentType,
  getImageStore,
  imageTtlSeconds,
  maxImageBytes,
  publicOrigin,
} from "@/lib/images";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

export async function POST(request: Request) {
  const authError = authorizeApi(request);
  if (authError) return authError;

  const declaredType = request.headers.get("content-type");
  const buffer = Buffer.from(await request.arrayBuffer());
  if (buffer.length === 0) return jsonError(400, "missing_image");
  if (buffer.length > maxImageBytes()) return jsonError(413, "image_too_large");

  const contentType = detectImageContentType(buffer, declaredType);
  if (!contentType) return jsonError(400, "unsupported_image_type");

  const token = createImageToken();
  const expiresAt = Date.now() + imageTtlSeconds() * 1000;
  await getImageStore().put({
    token,
    contentType,
    bytes: buffer,
    expiresAt,
  });

  return Response.json(
    {
      imageUrl: `${publicOrigin(request)}/api/image/${token}`,
      expiresAt: new Date(expiresAt).toISOString(),
      contentType,
    },
    { status: 201 },
  );
}
