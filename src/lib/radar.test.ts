import { describe, expect, test } from "bun:test";
import {
  TILE,
  VIEW_SPAN,
  baseTileUrl,
  radarLook,
  clampZoom,
  frameLabel,
  nowIndex,
  parseIndex,
  radarTileUrl,
  viewTiles,
  latLonAt,
  pointToLatLon,
  worldPixel,
} from "./radar";

describe("world pixels", () => {
  test("the origin and the far corner", () => {
    const nw = worldPixel(85.05, -180, 3);
    expect(nw.x).toBeCloseTo(0, 6);
    expect(nw.y).toBeCloseTo(0, 0);
    const mid = worldPixel(0, 0, 3);
    expect(mid.x).toBeCloseTo(TILE * 4, 6);
    expect(mid.y).toBeCloseTo(TILE * 4, 6);
  });

  test("Wrocław at zoom 7 is in tile 70/42, as the tile servers have it", () => {
    const p = worldPixel(51.11, 17.04, 7);
    expect(Math.floor(p.x / TILE)).toBe(70);
    expect(Math.floor(p.y / TILE)).toBe(42);
  });
});

describe("the tiles covering a view", () => {
  test("they cover the whole view, without gaps", () => {
    for (const [lat, lon, z] of [
      [51.11, 17.04, 7],
      [0, 0, 5],
      [-33.9, 151.2, 8],
      [64.1, -21.9, 6],
    ] as const) {
      const tiles = viewTiles(lat, lon, z);
      expect(tiles.length).toBeGreaterThanOrEqual(4);
      expect(tiles.length).toBeLessThanOrEqual(9);
      // every point of the view square lies in some tile
      for (const px of [0, 100, 255, 256, 400, VIEW_SPAN - 1]) {
        for (const py of [0, 100, 255, 256, 400, VIEW_SPAN - 1]) {
          expect(
            tiles.some((t) => px >= t.dx && px < t.dx + TILE && py >= t.dy && py < t.dy + TILE),
          ).toBe(true);
        }
      }
    }
  });

  test("the place is at the centre of the view", () => {
    const [lat, lon, z] = [51.11, 17.04, 7];
    const c = worldPixel(lat, lon, z);
    const t = viewTiles(lat, lon, z).find((tt) => tt.x === 70 && tt.y === 42)!;
    expect(t.dx + (c.x - 70 * TILE)).toBeCloseTo(VIEW_SPAN / 2, 6);
    expect(t.dy + (c.y - 42 * TILE)).toBeCloseTo(VIEW_SPAN / 2, 6);
  });

  test("tiles wrap round the date line and stop at the poles", () => {
    const tiles = viewTiles(0, 179.9, 5);
    expect(tiles.every((t) => t.x >= 0 && t.x < 32)).toBe(true);
    expect(new Set(tiles.map((t) => t.x)).has(0)).toBe(true);
    expect(viewTiles(85, 0, 5).every((t) => t.y >= 0)).toBe(true);
  });
});

describe("the radar index", () => {
  const good = {
    host: "https://tilecache.rainviewer.com",
    radar: {
      past: [
        { time: 200, path: "/v2/radar/bbb" },
        { time: 100, path: "/v2/radar/aaa" },
      ],
      nowcast: [{ time: 300, path: "/v2/radar/ccc" }],
    },
  };

  test("frames come out oldest first, the forecast last", () => {
    expect(parseIndex(good)?.frames.map((f) => f.time)).toEqual([100, 200, 300]);
  });

  test("a foreign host, a strange path or an empty list is refused", () => {
    expect(parseIndex({ ...good, host: "https://evil.example.com" })).toBeNull();
    expect(parseIndex({ ...good, host: "http://tilecache.rainviewer.com" })).toBeNull();
    expect(
      parseIndex({ ...good, radar: { past: [{ time: 1, path: "/v2/radar/../x?y" }] } }),
    ).toBeNull();
    expect(parseIndex({ ...good, radar: { past: [] } })).toBeNull();
    expect(parseIndex(null)).toBeNull();
    expect(parseIndex("x")).toBeNull();
  });

  test("a bad frame is skipped, the others kept", () => {
    const r = parseIndex({
      ...good,
      radar: { past: [{ time: "x", path: "/v2/radar/aaa" }, good.radar.past[0]] },
    });
    expect(r?.frames).toHaveLength(1);
  });
});

describe("urls and labels", () => {
  test("tile urls", () => {
    expect(
      radarTileUrl(
        "https://tilecache.rainviewer.com",
        { time: 1, path: "/v2/radar/aaa" },
        7,
        70,
        42,
      ),
    ).toBe("https://tilecache.rainviewer.com/v2/radar/aaa/256/7/70/42/2/1_1.png");
    expect(baseTileUrl(7, 70, 42)).toBe("https://tile.openstreetmap.org/7/70/42.png");
  });

  test("frame labels", () => {
    expect(frameLabel(1000, 1000)).toBe("now");
    expect(frameLabel(1000 - 120, 1000)).toBe("now");
    expect(frameLabel(1000 - 2400, 1000)).toBe("-40 min");
    expect(frameLabel(1000 + 600, 1000)).toBe("+10 min");
  });

  test("the resting frame is the one nearest now", () => {
    const frames = [100, 700, 1300].map((time) => ({ time, path: "/v2/radar/a" }));
    expect(nowIndex(frames, 1000)).toBe(1);
    expect(nowIndex(frames, 5000)).toBe(2);
  });

  test("zoom is kept in range", () => {
    expect(clampZoom(2)).toBe(5);
    expect(clampZoom(12)).toBe(8);
    expect(clampZoom(6.6)).toBe(7);
  });
});

describe("tap to place", () => {
  test("the middle of the picture is the place itself", () => {
    const p = pointToLatLon(51.1, 17.03, 7, 0.5, 0.5);
    expect(p.lat).toBeCloseTo(51.1, 4);
    expect(p.lon).toBeCloseTo(17.03, 4);
  });
  test("right is east, down is south", () => {
    const e = pointToLatLon(51.1, 17.03, 7, 0.9, 0.5);
    const s = pointToLatLon(51.1, 17.03, 7, 0.5, 0.9);
    expect(e.lon).toBeGreaterThan(17.03);
    expect(s.lat).toBeLessThan(51.1);
  });
  test("it inverts worldPixel", () => {
    const w = worldPixel(48.2, 16.4, 6);
    const back = latLonAt(w.x, w.y, 6);
    expect(back.lat).toBeCloseTo(48.2, 6);
    expect(back.lon).toBeCloseTo(16.4, 6);
  });
});

describe("radar night look", () => {
  test("the clock decides until someone chooses", () => {
    expect(radarLook(null, 23)).toBe("night");
    expect(radarLook(null, 3)).toBe("night");
    expect(radarLook(null, 6)).toBe("day");
    expect(radarLook(null, 14)).toBe("day");
    expect(radarLook(null, 21)).toBe("night");
  });

  test("a choice wins over the clock, junk is ignored", () => {
    expect(radarLook("day", 23)).toBe("day");
    expect(radarLook("night", 12)).toBe("night");
    expect(radarLook("dusk", 23)).toBe("night");
  });
});
