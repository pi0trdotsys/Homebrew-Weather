import { describe, expect, test } from "bun:test";
import { compareYears, daysBefore, splitYears, summarizeYear, yearUrl } from "./year-summary";

describe("year summary", () => {
  test("finds the extremes and counts the kinds of day", () => {
    const s = summarizeYear({
      time: ["2026-01-05", "2026-01-06", "2026-07-20", "2026-07-21", "2026-09-02"],
      temperature_2m_max: [-1, 2, 34, 31, 18],
      temperature_2m_min: [-9, -4, 20, 18, 9],
      precipitation_sum: [0, 4.2, 0, 0.5, 21.4],
    });
    expect(s.days).toBe(5);
    expect(s.hottest).toEqual({ date: "2026-07-20", temp: 34 });
    expect(s.coldest).toEqual({ date: "2026-01-05", temp: -9 });
    expect(s.wettest).toEqual({ date: "2026-09-02", mm: 21.4 });
    expect(s.frostDays).toBe(2);
    expect(s.hotDays).toBe(2);
    expect(s.rainyDays).toBe(2);
    expect(s.totalMm).toBe(26);
  });

  test("gaps skip a figure and empty days are left out", () => {
    const s = summarizeYear({
      time: ["a", "b", "c"],
      temperature_2m_max: [null, 10, null],
      temperature_2m_min: [null, null, null],
      precipitation_sum: [null, null, null],
    });
    expect(s.days).toBe(1);
    expect(s.hottest?.temp).toBe(10);
    expect(s.coldest).toBeNull();
    expect(s.wettest).toBeNull();
    expect(
      summarizeYear({
        time: [],
        temperature_2m_max: [],
        temperature_2m_min: [],
        precipitation_sum: [],
      }).days,
    ).toBe(0);
  });

  test("the year asked for ends three days back and runs 365 days", () => {
    expect(daysBefore("2026-03-02", 3)).toBe("2026-02-27");
    const u = yearUrl(51.1079, 17.0385, "2026-12-18");
    expect(u).toContain("end_date=2026-12-15");
    expect(u).toContain("start_date=2025-12-16");
    expect(u).toContain("latitude=51.11&longitude=17.04");
  });
});

describe("year comparison", () => {
  const days = (n: number, hi: number, lo: number, mm: number) => ({
    time: Array.from({ length: n }, (_, i) => `d${i}`),
    temperature_2m_max: Array(n).fill(hi),
    temperature_2m_min: Array(n).fill(lo),
    precipitation_sum: Array(n).fill(mm),
  });
  const two = () => {
    const a = days(365, 10, 0, 1);
    const b = days(365, 13, 3, 2);
    return {
      time: [...a.time, ...b.time],
      temperature_2m_max: [...a.temperature_2m_max, ...b.temperature_2m_max],
      temperature_2m_min: [...a.temperature_2m_min, ...b.temperature_2m_min],
      precipitation_sum: [...a.precipitation_sum, ...b.precipitation_sum],
    };
  };

  test("the later 365 days are this year, the days before are the year before", () => {
    const { before, current } = splitYears(two());
    expect(before.time).toHaveLength(365);
    expect(current.temperature_2m_max[0]).toBe(13);
    expect(before.temperature_2m_max[0]).toBe(10);
  });

  test("the difference of the means and of the rain", () => {
    const { before, current } = splitYears(two());
    const c = compareYears(summarizeYear(current), summarizeYear(before));
    expect(c.tempDelta).toBeCloseTo(3, 5);
    expect(c.rainDelta).toBe(365);
  });

  test("a thin year before says nothing", () => {
    const cur = summarizeYear(days(365, 13, 3, 2));
    expect(compareYears(cur, summarizeYear(days(100, 10, 0, 1)))).toEqual({
      tempDelta: null,
      rainDelta: null,
    });
  });

  test("two years are asked for in one request", () => {
    expect(yearUrl(51.1, 17.0, "2026-12-18", 2)).toContain("start_date=2024-12-16");
  });
});
