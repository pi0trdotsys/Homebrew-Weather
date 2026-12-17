import { describe, expect, test } from "bun:test";
import { daysBefore, summarizeYear, yearUrl } from "./year-summary";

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
