import { useEffect, useState } from "react";
import { useI18n } from "@/lib/i18n";
import { loadHistory, rows, summarize, type Row } from "@/lib/forecast-history";

/** "How the forecast did": the high it promised the day before against what the day turned out to be. */
export function AccuracyCard({ lat, lon, today }: { lat: number; lon: number; today: string }) {
  const { t } = useI18n();
  const [list, setList] = useState<Row[]>([]);
  useEffect(() => {
    setList(rows(loadHistory(lat, lon), today).slice(0, 7));
  }, [lat, lon, today]);
  if (list.length < 2) return null;
  const s = summarize(list);
  return (
    <section className="terminal-box space-y-2 p-4" aria-label={t.accuracyTitle}>
      <h2 className="text-xs uppercase tracking-widest text-[color:var(--phosphor-dim)]">
        {t.accuracyTitle}
      </h2>
      <p className="text-sm">{t.accuracySummary(s.hits, s.days, s.meanAbsErr)}</p>
      <p className="text-sm">{t.accuracyMin(s.meanAbsErrMin)}</p>
      {s.rainDays > 0 && <p className="text-sm">{t.accuracyRain(s.rainRight, s.rainDays)}</p>}
      <ul className="grid grid-cols-1 gap-1 text-xs sm:grid-cols-2">
        {list.map((r) => (
          <li key={r.date} className="flex justify-between gap-2">
            <span className="text-[color:var(--phosphor-dim)]">{r.date.slice(5)}</span>
            <span>
              {Math.round(r.predMax)}° → {Math.round(r.finalMax)}°{" "}
              <span
                className={
                  Math.abs(r.errMax) <= 2
                    ? "text-[color:var(--phosphor)]"
                    : "text-[color:var(--amber)]"
                }
              >
                ({r.errMax >= 0 ? "+" : "−"}
                {Math.abs(Math.round(r.errMax))})
              </span>
              {r.rainRight !== null && (
                <span
                  className={
                    r.rainRight ? "text-[color:var(--phosphor)]" : "text-[color:var(--amber)]"
                  }
                  title={t.accuracyRainDay}
                >
                  {" "}
                  ▽{r.rainRight ? "✓" : "✗"}
                </span>
              )}
            </span>
          </li>
        ))}
      </ul>
    </section>
  );
}
