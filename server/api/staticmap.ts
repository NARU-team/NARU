import { inKorea } from "../lib/geo.js";
import { parsePlaces, staticMapUrl } from "../lib/staticMap.js";

const TIMEOUT_MS = 5_000;

/**
 * GET /api/staticmap?lat&lon&places=lat,lon;lat,lon&w&h[&level] — 다른 곳 찾기 지도 이미지 (이슈 #72)
 * → PNG. 키가 없거나 네이버 호출이 실패하면 503 (앱은 지도 없이 카드만 보여 준다)
 */
export async function GET(request: Request): Promise<Response> {
  const url = new URL(request.url);
  const lat = Number(url.searchParams.get("lat"));
  const lon = Number(url.searchParams.get("lon"));
  if (!Number.isFinite(lat) || !Number.isFinite(lon) || !inKorea(lat, lon)) {
    return Response.json({ error: "대한민국 안의 lat, lon이 필요합니다" }, { status: 400 });
  }
  const id = process.env.NCP_MAPS_CLIENT_ID;
  const secret = process.env.NCP_MAPS_CLIENT_SECRET;
  if (!id || !secret) return Response.json({ error: "지도 키가 없습니다" }, { status: 503 });

  const target = staticMapUrl({
    here: { lat, lon },
    places: parsePlaces(url.searchParams.get("places")).filter((p) => inKorea(p.lat, p.lon)),
    width: Number(url.searchParams.get("w")) || 640,
    height: Number(url.searchParams.get("h")) || 480,
    level: url.searchParams.has("level") ? Number(url.searchParams.get("level")) || undefined : undefined,
  });
  try {
    const res = await fetch(target, {
      headers: { "x-ncp-apigw-api-key-id": id, "x-ncp-apigw-api-key": secret },
      signal: AbortSignal.timeout(TIMEOUT_MS),
    });
    if (!res.ok) {
      console.warn(`네이버 Static Map 실패: HTTP ${res.status} ${(await res.text()).slice(0, 200)}`);
      return Response.json({ error: "지도를 불러오지 못했습니다" }, { status: 503 });
    }
    return new Response(await res.arrayBuffer(), {
      headers: {
        "Content-Type": res.headers.get("Content-Type") ?? "image/png",
        "Cache-Control": "public, s-maxage=3600",
      },
    });
  } catch (e) {
    console.warn(`네이버 Static Map 실패: ${e}`);
    return Response.json({ error: "지도를 불러오지 못했습니다" }, { status: 503 });
  }
}
