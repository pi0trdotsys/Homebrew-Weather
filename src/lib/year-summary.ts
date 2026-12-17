/** A year of daily weather summed up: the numbers on the "year in weather" card. */
export type YearDaily = {
  time: string[];
  temperature_2m_max: (number | null)[];
  temperature_2m_min: (number | null)[];
  precipitation_sum: (number | null)[];
};

export type YearSummary = {
  /** Days with a reading, not the days asked for. */
  days: number;
  hottest: { date: string; temp: number } | null;
  coldest: { date: string; temp: number } | null;
  wettest: { date: string; mm: number } | null;
  /** Days whose low went below 0°. */
  frostDays: number;
  /** Days whose high reached 30° or more. */
  hotDays: number;
  /** Days with 1 mm of rain or more. */
  rainyDays: number;
  totalMm: number;
  /** Mean of the daily means ((high + low) / 2) over days that have both, null when there are none. */
  avgTemp: number | null;
};

export const HOT_DAY_C = 30;
export const RAINY_DAY_MM = 1;

const num = (v: number | null | undefined): v is number =>
  typeof v === "number" && Number.isFinite(v);

/** Sums up [daily]; days with no reading at all are left out, individual gaps skip only that figure. */
export function summarizeYear(daily: YearDaily): YearSummary {
  const out: YearSummary = {
    days: 0,
    hottest: null,
    coldest: null,
    wettest: null,
    frostDays: 0,
    hotDays: 0,
    rainyDays: 0,
    totalMm: 0,
    avgTemp: null,
  };
  let meanSum = 0;
  let meanN = 0;
  daily.time.forEach((date, i) => {
    const hi = daily.temperature_2m_max[i];
    const lo = daily.temperature_2m_min[i];
    const mm = daily.precipitation_sum[i];
    if (!num(hi) && !num(lo) && !num(mm)) return;
    out.days += 1;
    if (num(hi) && num(lo)) {
      meanSum += (hi + lo) / 2;
      meanN += 1;
    }
    if (num(hi)) {
      if (!out.hottest || hi > out.hottest.temp) out.hottest = { date, temp: hi };
      if (hi >= HOT_DAY_C) out.hotDays += 1;
    }
    if (num(lo)) {
      if (!out.coldest || lo < out.coldest.temp) out.coldest = { date, temp: lo };
      if (lo < 0) out.frostDays += 1;
    }
    if (num(mm)) {
      out.totalMm += mm;
      if (mm >= RAINY_DAY_MM) out.rainyDays += 1;
      if (!out.wettest || mm > out.wettest.mm) out.wettest = { date, mm };
    }
  });
  out.totalMm = Math.round(out.totalMm);
  out.avgTemp = meanN > 0 ? meanSum / meanN : null;
  return out;
}

/** ISO date [days] before [from] ("2026-12-18" -> "2026-12-15" for 3), by calendar, not by clock. */
export function daysBefore(from: string, days: number): string {
  const d = new Date(`${from}T12:00:00Z`);
  d.setUTCDate(d.getUTCDate() - days);
  return d.toISOString().slice(0, 10);
}

/** How the year compares with the one before it. Null figures when either year lacks the data. */
export type YearComparison = {
  /** This year's mean temperature minus the year before's, in degrees. */
  tempDelta: number | null;
  /** This year's rain minus the year before's, in mm. */
  rainDelta: number | null;
};

/** Splits [daily] (two years, oldest first) in the middle: the earlier half is "the year before", the later "this year". */
export function splitYears(
  daily: YearDaily,
  thisYearDays = 365,
): { before: YearDaily; current: YearDaily } {
  const cut = Math.max(0, daily.time.length - thisYearDays);
  const part = (a: number, b: number): YearDaily => ({
    time: daily.time.slice(a, b),
    temperature_2m_max: daily.temperature_2m_max.slice(a, b),
    temperature_2m_min: daily.temperature_2m_min.slice(a, b),
    precipitation_sum: daily.precipitation_sum.slice(a, b),
  });
  return { before: part(0, cut), current: part(cut, daily.time.length) };
}

/** Needs at least [minDays] days in the year before to say anything about it. */
export function compareYears(
  current: YearSummary,
  before: YearSummary,
  minDays = 300,
): YearComparison {
  if (before.days < minDays) return { tempDelta: null, rainDelta: null };
  return {
    tempDelta:
      current.avgTemp !== null && before.avgTemp !== null ? current.avgTemp - before.avgTemp : null,
    rainDelta: current.totalMm - before.totalMm,
  };
}

/** The archive reaches about two days back; the year asked for ends [ARCHIVE_LAG_DAYS] before [today] and runs 365 days. */
export const ARCHIVE_LAG_DAYS = 3;

export function yearUrl(lat: number, lon: number, today: string, years = 1): string {
  const end = daysBefore(today, ARCHIVE_LAG_DAYS);
  const start = daysBefore(end, 365 * years - 1);
  return (
    "https://archive-api.open-meteo.com/v1/archive?" +
    `latitude=${lat.toFixed(2)}&longitude=${lon.toFixed(2)}&start_date=${start}&end_date=${end}` +
    "&daily=temperature_2m_max,temperature_2m_min,precipitation_sum&timezone=auto"
  );
}

export async function fetchYear(
  lat: number,
  lon: number,
  today: string,
): Promise<{ summary: YearSummary; comparison: YearComparison }> {
  // two years in one request: the year asked for and the one before it, to compare
  const res = await fetch(yearUrl(lat, lon, today, 2));
  if (!res.ok) throw new Error(`archive ${res.status}`);
  const json = (await res.json()) as { daily?: YearDaily };
  if (!json.daily?.time) throw new Error("archive: no daily data");
  const { before, current } = splitYears(json.daily);
  const summary = summarizeYear(current);
  return { summary, comparison: compareYears(summary, summarizeYear(before)) };
}
