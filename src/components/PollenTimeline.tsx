import { useEffect, useState } from "react";
import { useI18n } from "@/lib/i18n";
import {
  HIGH_FROM,
  SPECIES,
  anyPollen,
  highSpan,
  leading,
  levelOf,
  parsePollen,
  peak,
  pollenUrl,
  type PollenDay,
  type Species,
} from "@/lib/pollen";

const HEIGHT = 96;

const LEVEL_COLOR = {
  none: "var(--phosphor-dim)",
  high: "var(--amber)",
  veryHigh: "var(--crimson, #ff5555)",
} as const;

/**
 * "When will the pollen be worst today": the model's hourly count for one species at a time, the line from which this
 * app calls it high drawn across. Shown only where the model has numbers (Europe) and only once they have come.
 */
export function PollenTimeline({ lat, lon }: { lat: number; lon: number }) {
  const { t } = useI18n();
  const [day, setDay] = useState<PollenDay | null>(null);
  const [chosen, setChosen] = useState<Species | null>(null);

  useEffect(() => {
    let alive = true;
    setDay(null);
    setChosen(null);
    fetch(pollenUrl(lat, lon))
      .then((r) => (r.ok ? r.json() : null))
      .then((json) => alive && setDay(parsePollen(json)))
      .catch(() => alive && setDay(null));
    return () => {
      alive = false;
    };
  }, [lat, lon]);

  if (!day || !anyPollen(day)) return null;
  const available = SPECIES.filter((s) => peak(day, s) !== null);
  const species = chosen && available.includes(chosen) ? chosen : leading(day);
  if (!species) return null;

  const counts = day.counts[species];
  const line = HIGH_FROM[species];
  const top = peak(day, species);
  // the scale reaches the day's peak, or a little over the high line, whichever is more
  const max = Math.max(top?.grains ?? 0, line * 1.25);
  const span = highSpan(day, species);

  return (
    <section className="terminal-box p-4" aria-label={t.pollenTitle}>
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <h2 className="text-xs uppercase tracking-widest text-[color:var(--phosphor-dim)]">
          {t.pollenTitle}
        </h2>
        <div className="flex flex-wrap gap-1">
          {available.map((s) => (
            <button
              key={s}
              type="button"
              aria-pressed={s === species}
              onClick={() => setChosen(s)}
              className={
                "border px-2 py-0.5 text-[10px] uppercase tracking-widest " +
                (s === species
                  ? "border-[color:var(--phosphor)] bg-[color:var(--phosphor)] text-black"
                  : "border-[color:var(--phosphor-dim)]/50 hover:border-[color:var(--phosphor)]")
              }
            >
              {t.pollenSpecies[s]}
            </button>
          ))}
        </div>
      </div>

      <div className="relative mt-3" style={{ height: HEIGHT }}>
        <div className="flex h-full items-end gap-[2px]">
          {counts.map((v, i) => (
            <div
              key={day.hours[i]}
              title={`${day.hours[i]} · ${v === null ? "–" : Math.round(v)}`}
              className="flex-1"
              style={{
                height: v === null ? 2 : Math.max(2, (v / max) * HEIGHT),
                background: LEVEL_COLOR[levelOf(species, v)],
                opacity: v === null ? 0.25 : 1,
              }}
            />
          ))}
        </div>
        <div
          className="pointer-events-none absolute left-0 right-0 border-t border-dashed border-[color:var(--amber)]/70"
          style={{ bottom: (line / max) * HEIGHT }}
        >
          <span className="absolute -top-4 right-0 bg-black/70 px-1 text-[9px] uppercase tracking-widest text-[color:var(--amber)]">
            {t.pollenLine} {line}
          </span>
        </div>
      </div>
      <div
        className="mt-1 flex justify-between text-[10px] text-[color:var(--phosphor-dim)]"
        aria-hidden
      >
        {[0, 6, 12, 18, 23].map((h) => (
          <span key={h}>{String(h).padStart(2, "0")}:00</span>
        ))}
      </div>

      <p className="mt-2 text-sm">
        {top &&
          (span
            ? `${t.pollenPeak(top.hour, Math.round(top.grains))} · ${t.pollenHighSpan(span.from, span.to)}`
            : t.pollenBelow)}
      </p>
      <p className="mt-2 text-[10px] uppercase tracking-widest text-[color:var(--phosphor-dim)]">
        {t.pollenTimelineNote}
      </p>
    </section>
  );
}
