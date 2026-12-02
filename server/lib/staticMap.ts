/**
 * 네이버 클라우드 Maps — Static Map (이슈 #72). 지도 이미지 한 장을 받아 앱에 넘긴다.
 * 문서: https://api.ncloud-docs.com/docs/application-maps-static
 * - 인증: 헤더 x-ncp-apigw-api-key-id / x-ncp-apigw-api-key (키는 서버에만)
 * - center·level 없이 markers만 주면 마커가 다 보이게 범위를 자동으로 맞춘다
 * - 선·원 그리기는 지원하지 않는다
 */
export const STATIC_MAP_ENDPOINT = "https://maps.apigw.ntruss.com/map-static/v2/raster";

export const STATIC_MAP_LIMITS = {
  maxSize: 1024,
  maxPlaces: 3,
};

export interface LatLon {
  lat: number;
  lon: number;
}

export interface StaticMapRequest {
  here: LatLon;
  places: LatLon[];
  width: number;
  height: number;
  /** 주면 here를 중심으로 이 레벨로 그리고 마커는 넣지 않는다 (앱이 마커·점선·원을 직접 그림) */
  level?: number;
}

/** 요청 → 네이버 Static Map URL. 지금 위치는 주황 기본 마커, 후보는 파란 번호 마커(1~3) */
export function staticMapUrl(req: StaticMapRequest): string {
  const clamp = (n: number) => Math.max(1, Math.min(STATIC_MAP_LIMITS.maxSize, Math.round(n)));
  const params = new URLSearchParams({
    w: String(clamp(req.width)),
    h: String(clamp(req.height)),
    scale: "2",
    format: "png",
  });
  const pos = (p: LatLon) => `${p.lon} ${p.lat}`;
  if (req.level !== undefined) {
    params.set("center", `${req.here.lon},${req.here.lat}`);
    params.set("level", String(Math.max(1, Math.min(20, Math.round(req.level)))));
    return `${STATIC_MAP_ENDPOINT}?${params}`;
  }
  params.append("markers", `type:d|size:mid|color:0xF26B21|pos:${pos(req.here)}`);
  req.places.slice(0, STATIC_MAP_LIMITS.maxPlaces).forEach((p, i) => {
    params.append("markers", `type:n|size:mid|color:0x1A73E8|label:${i + 1}|pos:${pos(p)}`);
  });
  return `${STATIC_MAP_ENDPOINT}?${params}`;
}

/** "lat,lon;lat,lon" → 좌표 목록. 숫자가 아닌 항목은 버린다 */
export function parsePlaces(raw: string | null): LatLon[] {
  if (!raw) return [];
  return raw
    .split(";")
    .map((s) => s.split(",").map(Number))
    .filter(([lat, lon]) => Number.isFinite(lat) && Number.isFinite(lon))
    .map(([lat, lon]) => ({ lat, lon }));
}
