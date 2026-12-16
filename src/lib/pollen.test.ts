import { describe, expect, test } from "bun:test";
import {
  HIGH_FROM,
  anyPollen,
  highSpan,
  leading,
  levelOf,
  parsePollen,
  peak,
  pollenUrl,
} from "./pollen";

const hours = (date: string, n = 24) =>
  Array.from({ length: n }, (_, i) => `${date}T${String(i).padStart(2, "0")}:00`);
const flat = (v: number | null, n = 24) => Array.from({ length: n }, () => v);

function answer(over: Record<string, Array<number | null>> = {}) {
  const base = ["alder", "birch", "grass", "mugwort", "olive", "ragweed"].map((s) => [
    `${s}_pollen`,
    flat(null, 48),
  ]);
  return {
    hourly: {
      time: [...hours("2026-05-10"), ...hours("2026-05-11")],
      ...Object.fromEntries(base),
      ...over,
    },
  };
}

describe("parsePollen", () => {
  test("takes today's hours only", () => {
    const grass = [...flat(10), ...flat(99)];
    const d = parsePollen(answer({ grass_pollen: grass }))!;
    expect(d.date).toBe("2026-05-10");
    expect(d.hours).toHaveLength(24);
    expect(d.hours[0]).toBe("00:00");
    expect(d.counts.grass.every((v) => v === 10)).toBe(true);
  });

  test("outside Europe (all null) or a malformed answer is nothing to show", () => {
    expect(parsePollen(answer())).toBeNull();
    expect(parsePollen(null)).toBeNull();
    expect(parsePollen({})).toBeNull();
    expect(parsePollen({ hourly: { time: [1, 2] } })).toBeNull();
    expect(parsePollen(answer({ grass_pollen: flat(5, 48) }), "2030-01-01")).toBeNull();
  });
});

describe("levels, peaks and spans", () => {
  const curve = flat(0).map((_, i) => (i >= 10 && i <= 16 ? 100 + i : 5));
  const day = parsePollen(
    answer({ birch_pollen: [...curve, ...flat(0)], grass_pollen: [...flat(20), ...flat(0)] }),
  )!;

  test("the levels follow each species' own line", () => {
    expect(levelOf("birch", 89)).toBe("none");
    expect(levelOf("birch", 90)).toBe("high");
    expect(levelOf("birch", 270)).toBe("veryHigh");
    expect(levelOf("grass", 30)).toBe("high");
    expect(levelOf("grass", null)).toBe("none");
    expect(HIGH_FROM.alder).toBe(50);
  });

  test("the peak is the highest hour", () => {
    expect(peak(day, "birch")).toEqual({ grains: 116, hour: "16:00" });
    expect(peak(day, "olive")).toBeNull();
  });

  test("the leading species is the one furthest over its line", () => {
    // birch 116/90 = 1.29, grass 20/30 = 0.67
    expect(leading(day)).toBe("birch");
  });

  test("the high stretch runs from the first to the last high hour", () => {
    expect(highSpan(day, "birch")).toEqual({ from: "10:00", to: "16:00" });
    expect(highSpan(day, "grass")).toBeNull();
  });
});

test("the url asks for the six species, two days, in the place's time", () => {
  const u = pollenUrl(51.11, 17.04);
  expect(u).toContain("birch_pollen");
  expect(u).toContain("ragweed_pollen");
  expect(u).toContain("forecast_days=2");
  expect(u).toContain("timezone=auto");
});

test("out of season (all zeros) there is nothing to chart", () => {
  expect(anyPollen(parsePollen(answer({ grass_pollen: flat(0, 48) }))!)).toBe(false);
  expect(anyPollen(parsePollen(answer({ grass_pollen: flat(1, 48) }))!)).toBe(true);
});
