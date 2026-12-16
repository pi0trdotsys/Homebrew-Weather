import { wmoToKind } from "./wmo";
import type { WeatherResponse } from "./weather-api";

/**
 * The best hours of a day for a run, a ride or hanging washing out: the web twin of the widget's ActivityWindow.kt, with
 * the same profiles, so the app and the widget agree on what a good hour is.
 */
export type ActivityKey = "run" | "bike" | "laundry";

type Profile = {
  tempFrom: number;
  tempTo: number;
  ideal: number;
  maxPop: number;
  maxGust: number;
  minHours: number;
  dayFrom: number;
  dayTo: number;
};

export const PROFILES: Record<ActivityKey, Profile> = {
  run: {
    tempFrom: 3,
    tempTo: 22,
    ideal: 12,
    maxPop: 30,
    maxGust: 40,
    minHours: 1,
    dayFrom: 6,
    dayTo: 21,
  },
  bike: {
    tempFrom: 8,
    tempTo: 29,
    ideal: 18,
    maxPop: 20,
    maxGust: 30,
    minHours: 2,
    dayFrom: 6,
    dayTo: 21,
  },
  laundry: {
    tempFrom: 10,
    tempTo: 40,
    ideal: 22,
    maxPop: 20,
    maxGust: 45,
    minHours: 4,
    dayFrom: 9,
    dayTo: 17,
  },
};

export type Window = { from: number; to: number };

export type Hour = {
  time: string;
  temp: number;
  pop: number;
  code: number;
  isDay: boolean | null;
  mm: number | null;
  gust: number | null;
};

/** The hours of [date] ("2026-12-19") from the forecast's hourly arrays. */
export function hoursOf(data: WeatherResponse, date: string): Hour[] {
  const h = data.hourly;
  const out: Hour[] = [];
  h.time.forEach((time, i) => {
    if (!time.startsWith(date)) return;
    out.push({
      time,
      temp: h.temperature_2m[i],
      pop: h.precipitation_probability[i],
      code: h.weather_code[i],
      isDay: h.is_day ? h.is_day[i] === 1 : null,
      mm: h.precipitation ? h.precipitation[i] : null,
      gust: h.wind_gusts_10m ? h.wind_gusts_10m[i] : null,
    });
  });
  return out;
}

const hourOf = (time: string) => Number(time.slice(11, 13));

/** The best window among [hours] for [activity]; [nowHour] hides hours already past (0 for a later day). */
export function bestWindow(hours: Hour[], activity: ActivityKey, nowHour = 0): Window | null {
  const p = PROFILES[activity];
  const good: { hr: number; temp: number }[] = [];
  const seen = new Set<number>();
  for (const h of hours) {
    const hr = hourOf(h.time);
    if (Number.isNaN(hr) || seen.has(hr)) continue;
    if (hr < nowHour || hr < p.dayFrom || hr >= p.dayTo) continue;
    if (!Number.isFinite(h.temp) || h.temp < p.tempFrom || h.temp > p.tempTo) continue;
    if (h.isDay === false) continue;
    if (h.pop > p.maxPop) continue;
    if (h.mm !== null && h.mm >= 0.1) continue;
    if (h.gust !== null && h.gust > p.maxGust) continue;
    const kind = wmoToKind(h.code);
    if (kind === "rain" || kind === "snow" || kind === "thunder" || kind === "fog") continue;
    seen.add(hr);
    good.push({ hr, temp: h.temp });
  }
  good.sort((a, b) => a.hr - b.hr);
  const runs: { hr: number; temp: number }[][] = [];
  let cur: { hr: number; temp: number }[] = [];
  for (const g of good) {
    if (cur.length && g.hr !== cur[cur.length - 1].hr + 1) {
      runs.push(cur);
      cur = [];
    }
    cur.push(g);
  }
  if (cur.length) runs.push(cur);
  const score = (r: { hr: number; temp: number }[]) =>
    r.reduce((a, x) => a + Math.abs(x.temp - p.ideal), 0) / r.length;
  const best = runs
    .filter((r) => r.length >= p.minHours)
    .sort((a, b) => b.length - a.length || score(a) - score(b) || a[0].hr - b[0].hr)[0];
  return best ? { from: best[0].hr, to: best[best.length - 1].hr + 1 } : null;
}

/** The upcoming Saturday and Sunday dates present in the forecast, from [today] ("2026-12-16"). */
export function weekendDates(dates: string[], today: string): string[] {
  return dates.filter((d) => {
    if (d < today) return false;
    const dow = new Date(`${d}T12:00:00Z`).getUTCDay();
    return dow === 6 || dow === 0;
  });
}
