import { describe, expect, test } from "bun:test";
import { record, rows, summarize, type History } from "./forecast-history";
import type { WeatherResponse } from "./weather-api";

function forecast(dates: string[], maxes: number[], mins: number[]): WeatherResponse {
  return {
    daily: { time: dates, temperature_2m_max: maxes, temperature_2m_min: mins },
  } as unknown as WeatherResponse;
}

describe("forecast history", () => {
  test("keeps the first forecast for tomorrow and the latest for today", () => {
    let h: History = {};
    h = record(h, forecast(["2026-12-10", "2026-12-11"], [5, 8], [1, 3]));
    h = record(h, forecast(["2026-12-10", "2026-12-11"], [6, 9], [2, 4]));
    expect(h["2026-12-11"].predMax).toBe(8);
    expect(h["2026-12-10"].finalMax).toBe(6);
    h = record(h, forecast(["2026-12-11", "2026-12-12"], [11, 7], [4, 1]));
    expect(h["2026-12-11"].finalMax).toBe(11);
    expect(h["2026-12-11"].predMax).toBe(8);
  });

  test("a finished day with both halves becomes a row, today does not", () => {
    let h: History = {};
    h = record(h, forecast(["2026-12-10", "2026-12-11"], [5, 8], [1, 3]));
    h = record(h, forecast(["2026-12-11", "2026-12-12"], [11, 7], [4, 1]));
    expect(rows(h, "2026-12-11")).toEqual([]);
    const r = rows(h, "2026-12-12");
    expect(r).toHaveLength(1);
    expect(r[0].errMax).toBe(3);
  });

  test("the summary counts days within two degrees", () => {
    const s = summarize([
      { date: "a", predMax: 5, finalMax: 6, predMin: 0, finalMin: 0, errMax: 1 },
      { date: "b", predMax: 5, finalMax: 9, predMin: 0, finalMin: 0, errMax: 4 },
    ]);
    expect(s.days).toBe(2);
    expect(s.hits).toBe(1);
    expect(s.meanAbsErr).toBe(2.5);
    expect(summarize([]).days).toBe(0);
  });

  test("old days are dropped", () => {
    let h: History = {};
    for (let d = 1; d <= 20; d++) {
      const a = `2026-11-${String(d).padStart(2, "0")}`;
      const b = `2026-11-${String(d + 1).padStart(2, "0")}`;
      h = record(h, forecast([a, b], [1, 2], [0, 0]));
    }
    expect(Object.keys(h).length).toBeLessThanOrEqual(14);
  });
});
