import { jsonError } from "@/lib/auth";
import { getImageStore, parseImageToken } from "@/lib/images";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

export async function GET(
  _request: Request,
  context: { params: Promise<{ token: string }> },
) {
  const { token: rawToken } = await context.params;
  const token = parseImageToken(rawToken);
  if (!token) return jsonError(400, "invalid_image_token");

  const image = await getImageStore().get(token);
  if (!image) return jsonError(404, "image_not_found");

  return new Response(new Uint8Array(image.bytes), {
    status: 200,
    headers: {
      "Content-Type": image.contentType,
      "Cache-Control": "no-store",
      "Content-Length": String(image.bytes.length),
    },
  });
}
