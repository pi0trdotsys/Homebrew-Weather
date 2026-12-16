import { describe, expect, test } from "bun:test";
import { rainCallRight, record, rows, summarize, type History } from "./forecast-history";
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
      {
        date: "a",
        predMax: 5,
        finalMax: 6,
        predMin: 0,
        finalMin: 0,
        errMax: 1,
        errMin: 0,
        rainRight: true,
      },
      {
        date: "b",
        predMax: 5,
        finalMax: 9,
        predMin: 0,
        finalMin: 0,
        errMax: 4,
        errMin: 2,
        rainRight: false,
      },
    ]);
    expect(s.days).toBe(2);
    expect(s.hits).toBe(1);
    expect(s.meanAbsErr).toBe(2.5);
    expect(s.meanAbsErrMin).toBe(1);
    expect(s.rainDays).toBe(2);
    expect(s.rainRight).toBe(1);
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

describe("rain calls", () => {
  test("a call is right when chance and rain agree", () => {
    expect(rainCallRight(80, 3)).toBe(true);
    expect(rainCallRight(80, 0)).toBe(false);
    expect(rainCallRight(10, 0)).toBe(true);
    expect(rainCallRight(10, 2)).toBe(false);
  });

  test("the day's chance and rain are kept and made into a row", () => {
    const day1 = {
      daily: {
        time: ["2026-12-10", "2026-12-11"],
        temperature_2m_max: [5, 8],
        temperature_2m_min: [1, 3],
        precipitation_probability_max: [10, 70],
        precipitation_sum: [0, 4],
      },
    } as unknown as WeatherResponse;
    const day2 = {
      daily: {
        time: ["2026-12-11", "2026-12-12"],
        temperature_2m_max: [9, 7],
        temperature_2m_min: [4, 1],
        precipitation_probability_max: [90, 0],
        precipitation_sum: [6, 0],
      },
    } as unknown as WeatherResponse;
    const h = record(record({}, day1), day2);
    const r = rows(h, "2026-12-12");
    expect(r[0].rainRight).toBe(true);
    expect(r[0].errMin).toBe(1);
  });
});
