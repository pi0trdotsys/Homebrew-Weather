import { describe, expect, test } from "bun:test";
import { bestWindow, weekendDates, type Hour } from "./activity-window";

function day(from: number, to: number, over: Partial<Hour> = {}): Hour[] {
  const out: Hour[] = [];
  for (let h = from; h < to; h++) {
    out.push({
      time: `2026-12-19T${String(h).padStart(2, "0")}:00`,
      temp: 14,
      pop: 0,
      code: 1,
      isDay: true,
      mm: 0,
      gust: 10,
      ...over,
    });
  }
  return out;
}

describe("best window", () => {
  test("a dry mild day gives the longest run", () => {
    expect(bestWindow(day(6, 21), "run")).toEqual({ from: 6, to: 21 });
  });

  test("rain breaks the day and the longest dry stretch wins", () => {
    const hours = day(6, 21);
    for (const h of hours)
      if (h.time.slice(11, 13) >= "09" && h.time.slice(11, 13) < "12") h.code = 61;
    expect(bestWindow(hours, "run")).toEqual({ from: 12, to: 21 });
  });

  test("laundry needs four dry hours in daylight", () => {
    expect(bestWindow(day(9, 12), "laundry")).toBeNull();
    expect(bestWindow(day(9, 17), "laundry")).toEqual({ from: 9, to: 17 });
  });

  test("a cold day is no day for a ride", () => {
    expect(bestWindow(day(6, 21, { temp: 2 }), "bike")).toBeNull();
  });

  test("weekend dates are the Saturdays and Sundays ahead", () => {
    const dates = [
      "2026-12-16",
      "2026-12-17",
      "2026-12-18",
      "2026-12-19",
      "2026-12-20",
      "2026-12-21",
    ];
    expect(weekendDates(dates, "2026-12-16")).toEqual(["2026-12-19", "2026-12-20"]);
    expect(weekendDates(dates, "2026-12-20")).toEqual(["2026-12-20"]);
  });
});
