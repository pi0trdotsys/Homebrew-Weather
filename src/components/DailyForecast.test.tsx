import { describe, expect, test } from "bun:test";
import { renderToStaticMarkup } from "react-dom/server";
import type { WeatherResponse } from "@/lib/weather-api";
import { DailyForecast } from "./DailyForecast";

const DAYS = ["2026-12-24", "2026-12-25", "2026-12-26", "2026-12-27"];

/** Four days: dry today, rain twice tomorrow, rain once, and a dry one with a long sky label. */
function week(): WeatherResponse {
  const wet: [number, number][][] = [[], [[8, 19], [21, 23]], [[8, 19]], []]; // prettier-ignore
  const hours = DAYS.flatMap((day, i) =>
    Array.from({ length: 24 }, (_, h) => ({
      time: `${day}T${String(h).padStart(2, "0")}:00`,
      wet: wet[i].some(([from, to]) => h >= from && h < to),
    })),
  );
  return {
    current: {
      time: "2026-12-24T12:00",
      temperature_2m: -12,
      apparent_temperature: -18,
      relative_humidity_2m: 80,
      weather_code: 2,
      wind_speed_10m: 10,
      is_day: 1,
      surface_pressure: 1010,
    },
    hourly: {
      time: hours.map((h) => h.time),
      temperature_2m: hours.map(() => -12),
      weather_code: hours.map((h) => (h.wet ? 63 : 2)),
      precipitation_probability: hours.map((h) => (h.wet ? 85 : 5)),
      precipitation: hours.map((h) => (h.wet ? 1.2 : 0)),
    },
    daily: {
      time: DAYS,
      weather_code: [2, 63, 63, 2],
      temperature_2m_max: [-10, -10, -10, -10],
      temperature_2m_min: [-16, -16, -16, -16],
      precipitation_probability_max: [5, 85, 85, 5],
      precipitation_sum: [0, 15.6, 13.2, 0],
      sunrise: DAYS.map((d) => `${d}T07:50`),
      sunset: DAYS.map((d) => `${d}T15:45`),
    },
    timezone: "Europe/Warsaw",
  };
}

const rows = () =>
  renderToStaticMarkup(<DailyForecast data={week()} focusDay={null} onFocusDay={() => {}} />)
    .split("<button")
    .slice(1);

describe("day list", () => {
  test("every day says its sentence in full", () => {
    const [today, twice, once, dry] = rows();
    expect(today).toContain(">partly cloudy<");
    expect(twice).toContain(">rain 08:00–19:00, again later<");
    expect(once).toContain(">rain 08:00–19:00<");
    expect(dry).toContain(">partly cloudy<");
  });

  // On a phone the sentence had a column of its own, 15 px wide next to the amount and the
  // temperatures, and `truncate` made "d…" of it while the weekday's column stood empty.
  test("nothing in a row can cut the sentence", () => {
    for (const row of rows()) {
      expect(row).not.toMatch(/truncate|ellipsis|line-clamp|overflow-(x-)?(hidden|clip)|nowrap/);
      expect(row).not.toContain("grid-cols-");
    }
  });

  test("a sentence that does not fit beside the rest may take the whole width below", () => {
    for (const row of rows()) {
      expect(row).toMatch(/class="inline-block max-w-full [^"]*">(rain|partly)/);
    }
  });
});
