import { test } from "node:test";
import assert from "node:assert/strict";
import { parsePlaces, staticMapUrl } from "../lib/staticMap.js";

test("지금 위치 + 후보 번호 마커, 후보는 3곳까지", () => {
  const url = new URL(
    staticMapUrl({
      here: { lat: 36.5, lon: 126.33 },
      places: [1, 2, 3, 4].map((i) => ({ lat: 36.5 + i / 100, lon: 126.33 })),
      width: 640,
      height: 480,
    }),
  );
  const markers = url.searchParams.getAll("markers");
  assert.equal(markers.length, 4);
  assert.match(markers[0], /type:d.*pos:126\.33 36\.5$/);
  assert.match(markers[1], /type:n.*label:1/);
  assert.match(markers[3], /label:3/);
  assert.equal(url.searchParams.get("scale"), "2");
});

test("크기는 1~1024로 자른다", () => {
  const url = new URL(staticMapUrl({ here: { lat: 36.5, lon: 126.33 }, places: [], width: 3000, height: 0 }));
  assert.equal(url.searchParams.get("w"), "1024");
  assert.equal(url.searchParams.get("h"), "1");
});

test("places 파싱: 잘못된 항목은 버린다", () => {
  assert.deepEqual(parsePlaces("36.5,126.3;abc;36.6,126.4"), [
    { lat: 36.5, lon: 126.3 },
    { lat: 36.6, lon: 126.4 },
  ]);
  assert.deepEqual(parsePlaces(null), []);
});

test("level을 주면 중심·레벨 고정, 마커 없음", () => {
  const url = new URL(staticMapUrl({ here: { lat: 36.5, lon: 126.33 }, places: [{ lat: 36.6, lon: 126.4 }], width: 400, height: 300, level: 12 }));
  assert.equal(url.searchParams.get("center"), "126.33,36.5");
  assert.equal(url.searchParams.get("level"), "12");
  assert.equal(url.searchParams.getAll("markers").length, 0);
});
