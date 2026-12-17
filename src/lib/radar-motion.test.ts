import { describe, expect, test } from "bun:test";
import {
  GRID,
  arrowFor,
  cellsOf,
  kmPerWorldPixel,
  minutesUntil,
  motion,
  shiftBetween,
  type Cells,
} from "./radar-motion";

function blob(cx: number, cy: number, r = 2): Cells {
  const c = new Uint8Array(GRID * GRID);
  for (let y = cy - r; y <= cy + r; y++)
    for (let x = cx - r; x <= cx + r; x++)
      if (x >= 0 && x < GRID && y >= 0 && y < GRID) c[y * GRID + x] = 1;
  return c;
}

describe("radar motion", () => {
  test("a blob that moved east by two cells shifts (+2, 0)", () => {
    expect(shiftBetween(blob(6, 16), blob(8, 16))).toEqual({ dx: 2, dy: 0 });
  });

  test("a still or tiny picture has no shift", () => {
    expect(shiftBetween(blob(10, 10), blob(10, 10))).toBeNull();
    expect(shiftBetween(blob(10, 10, 0), blob(11, 10, 0))).toBeNull();
  });

  test("speed and bearing: two cells of 6 km in 10 minutes to the east is 72 km/h towards 90", () => {
    const m = motion({ dx: 2, dy: 0 }, 6, 10);
    expect(Math.round(m.kmh)).toBe(72);
    expect(Math.round(m.toward)).toBe(90);
    expect(Math.round(motion({ dx: 0, dy: -1 }, 6, 10).toward)).toBe(0);
    expect(Math.round(motion({ dx: -1, dy: 1 }, 6, 10).toward)).toBe(225);
  });

  test("rain to the west moving east reaches the middle, rain moving away does not", () => {
    const newer = blob(6, 16);
    const eta = minutesUntil(newer, { dx: 2, dy: 0 }, 10);
    expect(eta).not.toBeNull();
    expect(eta!).toBeGreaterThan(0);
    expect(eta!).toBeLessThanOrEqual(120);
    expect(minutesUntil(newer, { dx: -2, dy: 0 }, 10)).toBeNull();
    expect(minutesUntil(blob(16, 16), { dx: 2, dy: 0 }, 10)).toBeNull(); // already there
  });

  test("cells come from the alpha channel, 8x8 pixels at a time", () => {
    const size = 256;
    const data = new Uint8ClampedArray(size * size * 4);
    for (let y = 0; y < 8; y++) for (let x = 0; x < 8; x++) data[(y * size + x) * 4 + 3] = 200;
    const c = cellsOf(data, size);
    expect(c[0]).toBe(1);
    expect(c.reduce((a, b) => a + b, 0)).toBe(1);
  });

  test("arrows and scale", () => {
    expect(arrowFor(0)).toBe("↑");
    expect(arrowFor(90)).toBe("→");
    expect(arrowFor(225)).toBe("↙");
    expect(arrowFor(350)).toBe("↑");
    expect(kmPerWorldPixel(0, 7)).toBeCloseTo(1.2227, 3);
    expect(kmPerWorldPixel(60, 7)).toBeLessThan(kmPerWorldPixel(0, 7));
  });
});
