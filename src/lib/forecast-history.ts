import type { WeatherResponse } from "./weather-api";

/**
 * How right the forecast was, kept on the device: the high and low it gave the day before, against what the last
 * forecast of that day itself said (by evening that is as good as a measurement: the day is mostly in the model's past).
 * One record per place and date; nothing leaves the phone.
 */
export type DayRecord = {
  date: string;
  /** The forecast made the day before; the first one seen, never overwritten. */
  predMax?: number;
  predMin?: number;
  /** The chance of rain the day before promised, percent. */
  predPop?: number;
  /** The latest forecast made on the day itself. */
  finalMax?: number;
  finalMin?: number;
  /** Rain of the day as the latest forecast has it, mm. */
  finalRainMm?: number;
};

export type History = Record<string, DayRecord>;

/** Days kept per place. */
export const KEEP_DAYS = 14;

/** A day counts as "right" when the high was within this many degrees. */
export const HIT_DEG = 2;

/** A chance at or above this is a call for rain; the day was wet when it brought at least [WET_MM]. */
export const RAIN_CALL_POP = 50;
export const WET_MM = 0.2;

function nextDate(date: string): string {
  const d = new Date(`${date}T12:00:00Z`);
  d.setUTCDate(d.getUTCDate() + 1);
  return d.toISOString().slice(0, 10);
}

/** Folds one fresh forecast into [history]. Pure: returns a new object. */
export function record(history: History, data: WeatherResponse): History {
  const dates = data.daily.time;
  const today = dates[0];
  if (!today) return history;
  const next: History = { ...history };
  const tomorrow = nextDate(today);
  dates.forEach((date, i) => {
    const max = data.daily.temperature_2m_max[i];
    const min = data.daily.temperature_2m_min[i];
    if (!Number.isFinite(max) || !Number.isFinite(min)) return;
    const pop = data.daily.precipitation_probability_max?.[i];
    const mm = data.daily.precipitation_sum?.[i];
    if (date === today) {
      next[date] = {
        ...next[date],
        date,
        finalMax: max,
        finalMin: min,
        ...(Number.isFinite(mm) && { finalRainMm: mm }),
      };
    } else if (date === tomorrow && next[date]?.predMax === undefined) {
      next[date] = {
        ...next[date],
        date,
        predMax: max,
        predMin: min,
        ...(Number.isFinite(pop) && { predPop: pop }),
      };
    }
  });
  const keep = Object.keys(next).sort().slice(-KEEP_DAYS);
  return Object.fromEntries(keep.map((k) => [k, next[k]]));
}

export type Row = {
  date: string;
  predMax: number;
  finalMax: number;
  predMin: number;
  finalMin: number;
  errMax: number;
  errMin: number;
  /** Whether the rain call was right; null when either half is missing. */
  rainRight: boolean | null;
};

/** Said "rain" (or "dry") and it was so. */
export function rainCallRight(predPop: number, finalMm: number): boolean {
  return predPop >= RAIN_CALL_POP === finalMm >= WET_MM;
}

/** The finished days that have both halves, newest first. */
export function rows(history: History, today: string): Row[] {
  return Object.values(history)
    .filter(
      (r) =>
        r.date < today &&
        r.predMax !== undefined &&
        r.finalMax !== undefined &&
        r.predMin !== undefined &&
        r.finalMin !== undefined,
    )
    .map((r) => ({
      date: r.date,
      predMax: r.predMax!,
      finalMax: r.finalMax!,
      predMin: r.predMin!,
      finalMin: r.finalMin!,
      errMax: r.finalMax! - r.predMax!,
      errMin: r.finalMin! - r.predMin!,
      rainRight:
        r.predPop !== undefined && r.finalRainMm !== undefined
          ? rainCallRight(r.predPop, r.finalRainMm)
          : null,
    }))
    .sort((a, b) => b.date.localeCompare(a.date));
}

export type Summary = {
  days: number;
  hits: number;
  meanAbsErr: number;
  meanAbsErrMin: number;
  rainDays: number;
  rainRight: number;
};

export function summarize(list: Row[]): Summary {
  const rain = list.filter((r) => r.rainRight !== null);
  const mean = (xs: number[]) => (xs.length ? xs.reduce((a, b) => a + b, 0) / xs.length : 0);
  const abs = list.map((r) => Math.abs(r.errMax));
  return {
    days: list.length,
    hits: abs.filter((e) => e <= HIT_DEG).length,
    meanAbsErr: mean(abs),
    meanAbsErrMin: mean(list.map((r) => Math.abs(r.errMin))),
    rainDays: rain.length,
    rainRight: rain.filter((r) => r.rainRight).length,
  };
}

const KEY = "hbw:forecast-history:";
const key = (lat: number, lon: number) => `${KEY}${lat.toFixed(2)},${lon.toFixed(2)}`;

export function loadHistory(lat: number, lon: number): History {
  try {
    const raw = localStorage.getItem(key(lat, lon));
    return raw ? (JSON.parse(raw) as History) : {};
  } catch {
    return {};
  }
}

export function recordForecast(lat: number, lon: number, data: WeatherResponse): void {
  try {
    localStorage.setItem(key(lat, lon), JSON.stringify(record(loadHistory(lat, lon), data)));
  } catch {
    // only a convenience
  }
}
