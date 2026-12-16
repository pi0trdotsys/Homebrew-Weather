import { useMemo } from "react";
import { useI18n } from "@/lib/i18n";
import { wmoLabelIn } from "@/lib/wmo";
import { bestWindow, hoursOf, weekendDates, type ActivityKey } from "@/lib/activity-window";
import type { WeatherResponse } from "@/lib/weather-api";

const ACTIVITIES: ActivityKey[] = ["run", "bike", "laundry"];

/** Saturday and Sunday on one card: the weather, and the best hours for a run, a ride or washing outside. */
export function WeekendCard({ data }: { data: WeatherResponse }) {
  const { t, lang } = useI18n();
  const days = useMemo(() => {
    const dates = weekendDates(data.daily.time, data.daily.time[0]);
    return dates.map((date) => {
      const i = data.daily.time.indexOf(date);
      const hours = hoursOf(data, date);
      return {
        date,
        label: wmoLabelIn(data.daily.weather_code[i], lang),
        max: data.daily.temperature_2m_max[i],
        min: data.daily.temperature_2m_min[i],
        pop: data.daily.precipitation_probability_max[i],
        windows: ACTIVITIES.map((a) => [a, bestWindow(hours, a)] as const),
        hasHours: hours.length > 0,
      };
    });
  }, [data, lang]);
  if (days.length === 0) return null;
  return (
    <section className="terminal-box space-y-3 p-4" aria-label={t.weekendTitle}>
      <h2 className="text-xs uppercase tracking-widest text-[color:var(--phosphor-dim)]">
        {t.weekendTitle}
      </h2>
      <div className="grid gap-3 sm:grid-cols-2">
        {days.map((d) => (
          <div key={d.date} className="space-y-1 text-sm">
            <p className="font-display text-xl crt-glow">
              {new Date(`${d.date}T12:00:00Z`).toLocaleDateString(lang, {
                weekday: "long",
                timeZone: "UTC",
              })}
              {" · "}
              {Math.round(d.max)}°/{Math.round(d.min)}°
            </p>
            <p className="text-[color:var(--phosphor-dim)]">
              {d.label} · ▽ {d.pop}%
            </p>
            {d.hasHours && (
              <ul className="text-xs">
                {d.windows.map(([a, w]) => (
                  <li key={a}>
                    {t.weekendActivity[a]}: {w ? `${w.from}–${w.to}` : t.weekendNoWindow}
                  </li>
                ))}
              </ul>
            )}
          </div>
        ))}
      </div>
    </section>
  );
}
