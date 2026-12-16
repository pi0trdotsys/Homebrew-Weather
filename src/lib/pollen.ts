// Pollen through the day: Open-Meteo's air-quality model, hourly, for Europe only (elsewhere every value is null).
//
// The thresholds mirror the native side's `Pollen.kt`: a species is "high" from its own count (grains/m³), and three
// times that is "very high". A nudge for people who already know they react, not a medical scale.

export const SPECIES = ["alder", "birch", "grass", "mugwort", "olive", "ragweed"] as const;
export type Species = (typeof SPECIES)[number];

export const HIGH_FROM: Record<Species, number> = {
  alder: 50,
  birch: 90,
  grass: 30,
  mugwort: 30,
  olive: 50,
  ragweed: 30,
};

export const VERY_HIGH_FACTOR = 3;

export type PollenDay = {
  /** Local date, "2026-05-10". */
  date: string;
  /** "HH:00" of each hour, in order. */
  hours: string[];
  /** Grains/m³ per hour for each species; null where the model has nothing. */
  counts: Record<Species, Array<number | null>>;
};

export function pollenUrl(lat: number, lon: number): string {
  const hourly = SPECIES.map((s) => `${s}_pollen`).join(",");
  return (
    "https://air-quality-api.open-meteo.com/v1/air-quality" +
    `?latitude=${lat}&longitude=${lon}&hourly=${hourly}&forecast_days=2&timezone=auto`
  );
}

/**
 * Today's hours out of the API's answer (two days of hourly data in the place's own time), or null when there is nothing
 * to show: a malformed answer, or no species with any number at all (outside Europe).
 */
export function parsePollen(json: unknown, todayIso?: string): PollenDay | null {
  if (typeof json !== "object" || json === null) return null;
  const h = (json as { hourly?: Record<string, unknown> }).hourly;
  if (!h || !Array.isArray(h.time)) return null;
  const time = h.time as unknown[];
  if (!time.every((t) => typeof t === "string")) return null;
  const date = todayIso ?? (time[0] as string | undefined)?.slice(0, 10);
  if (!date) return null;
  const idx = time.map((t, i) => [t as string, i] as const).filter(([t]) => t.startsWith(date));
  if (!idx.length) return null;
  const counts = {} as Record<Species, Array<number | null>>;
  let any = false;
  for (const s of SPECIES) {
    const col = h[`${s}_pollen`];
    counts[s] = idx.map(([, i]) => {
      const v = Array.isArray(col) ? col[i] : null;
      if (typeof v === "number" && Number.isFinite(v)) {
        any = true;
        return v;
      }
      return null;
    });
  }
  if (!any) return null;
  return { date, hours: idx.map(([t]) => t.slice(11, 16)), counts };
}

export type Level = "none" | "high" | "veryHigh";

export function levelOf(species: Species, grains: number | null): Level {
  if (grains === null || grains < HIGH_FROM[species]) return "none";
  return grains >= HIGH_FROM[species] * VERY_HIGH_FACTOR ? "veryHigh" : "high";
}

/** The day's highest count for a species, and the hour it is at, or null when it has no numbers. */
export function peak(day: PollenDay, species: Species): { grains: number; hour: string } | null {
  let best: { grains: number; hour: string } | null = null;
  day.counts[species].forEach((v, i) => {
    if (v !== null && (best === null || v > best.grains)) best = { grains: v, hour: day.hours[i] };
  });
  return best;
}

/**
 * The species to show first: the one furthest over its own line at its peak (by ratio, as on the native side), or, when
 * none is over it, the one closest to it. Null when no species has numbers.
 */
export function leading(day: PollenDay): Species | null {
  let best: Species | null = null;
  let bestRatio = -1;
  for (const s of SPECIES) {
    const p = peak(day, s);
    if (!p) continue;
    const ratio = p.grains / HIGH_FROM[s];
    if (ratio > bestRatio) {
      best = s;
      bestRatio = ratio;
    }
  }
  return best;
}

/** The contiguous stretch of hours (first to last, inclusive) in which [species] is high, or null when it never is. */
export function highSpan(day: PollenDay, species: Species): { from: string; to: string } | null {
  const idx = day.counts[species]
    .map((v, i) => (levelOf(species, v) !== "none" ? i : -1))
    .filter((i) => i >= 0);
  if (!idx.length) return null;
  return { from: day.hours[idx[0]], to: day.hours[idx[idx.length - 1]] };
}

/** Whether any species has any pollen at all today; out of season every count is zero and there is nothing to chart. */
export function anyPollen(day: PollenDay): boolean {
  return SPECIES.some((s) => (peak(day, s)?.grains ?? 0) > 0);
}
