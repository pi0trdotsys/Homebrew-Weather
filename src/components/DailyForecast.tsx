import type { WeatherResponse } from "@/lib/weather-api";
import { wmoToKind, wmoLabelIn } from "@/lib/wmo";
import {
  EVENING_HOUR,
  DAY_LIST_MIN_MM,
  currentHour,
  describeDayRainWindow,
  findDayRainWindow,
  findTodayRainWindow,
  remainingTodayPop,
} from "@/lib/rain-window";
import { formatMm, useI18n } from "@/lib/i18n";
import { PixelIcon } from "./PixelIcon";

/** Colour of a day's rain window — a storm stands out from rain, like on the widget. */
export const RAIN_COLOR = {
  rain: "text-[color:var(--cyan)]",
  snow: "text-[color:var(--phosphor)]",
  thunder: "text-[color:var(--amber)]",
} as const;

/**
 * Seven days, one row each. A day with likely rain says when, on its own row
 * ("rain 08:00–19:00"), in place of the condition label — the same rule as the
 * widget's grid, so tomorrow's rain is never announced up in the hero as if it
 * were today's. Today is the exception: the hero owns today's rain, and
 * today's figure counts only the hours still ahead. In the evening today's row
 * fades, because by then its max and min are both history.
 *
 * The sentence is never cut. It used to have a grid column of its own, and on a
 * phone that column was 15 px wide next to the amount and the temperatures, or
 * nothing at all with a large system font: "d…", with the weekday's column
 * standing empty beside it. Now it follows the icon as plain text does: next to
 * it when there is room before the figures (they float right), otherwise on a
 * line of its own from the left edge, wrapping there if it has to. The figures
 * are as tall as the first line, so an amount that finds no room beside the
 * temperatures lands under them, at the right edge.
 *
 * Each row opens that day's hours (DayDetail) — the same thing tapping a day
 * on the widget does.
 */
export function DailyForecast({
  data,
  focusDay,
  onFocusDay,
}: {
  data: WeatherResponse;
  focusDay: string | null;
  onFocusDay: (day: string | null) => void;
}) {
  const { lang, t } = useI18n();
  const heroHasRain = findTodayRainWindow(data) !== null;
  const evening = currentHour(data) >= EVENING_HOUR;

  return (
    <div className="terminal-box p-4">
      <div className="mb-3 text-xs uppercase tracking-widest text-[color:var(--phosphor-dim)]">
        $ weather --forecast 7
      </div>
      <div className="space-y-1">
        {data.daily.time.map((iso, i) => {
          const d = new Date(`${iso}T12:00`);
          const today = i === 0;
          const kind = wmoToKind(data.daily.weather_code[i]);
          const max = Math.round(data.daily.temperature_2m_max[i]);
          const min = Math.round(data.daily.temperature_2m_min[i]);
          const dailyPop = data.daily.precipitation_probability_max[i] ?? 0;
          const pop = today ? (remainingTodayPop(data) ?? dailyPop) : dailyPop;
          // The day's amount only once it's worth reading (>= 1 mm); drizzle
          // days keep the plain percentage.
          const sum = data.daily.precipitation_sum?.[i];
          const mmText = sum != null && sum >= DAY_LIST_MIN_MM ? formatMm(sum, lang) : "";
          const rain = today ? null : findDayRainWindow(data, iso);
          // A day with a rain window already says it's likely; the percentage
          // would only squeeze the window text. Show the amount alone there.
          const showPop = !rain && !(today && heroHasRain);
          const label = today ? t.today : i === 1 ? t.tomorrow : t.dow[d.getDay()];
          const focused = focusDay === iso;
          return (
            <button
              type="button"
              key={iso}
              onClick={() => onFocusDay(focused ? null : iso)}
              aria-pressed={focused}
              className={
                "block w-full border-b border-[color:var(--phosphor-dim)]/30 py-1 text-left text-sm last:border-0 hover:bg-[color:var(--phosphor)]/5 " +
                (today && evening ? "opacity-50 " : "") +
                (focused ? "bg-[color:var(--phosphor)]/10" : "")
              }
            >
              <span className="inline-block min-w-[4.75rem] pr-2 align-middle text-[color:var(--phosphor-dim)]">
                {label}
              </span>
              <span className="inline-block pr-2 align-middle">
                <PixelIcon kind={kind} size={24} />
              </span>
              <span className="float-right pl-3 font-mono leading-5 tabular-nums">
                <span className="text-[color:var(--amber)]">{max}°</span>
                <span className="text-[color:var(--phosphor-dim)]"> / </span>
                <span>{min}°</span>
              </span>
              {(showPop || mmText) && (
                <span className="float-right pl-3 text-xs leading-5 text-[color:var(--cyan)]">
                  {showPop ? `${pop}%` : ""}
                  {mmText && `${showPop ? " " : ""}${mmText}`}
                </span>
              )}
              <span
                className={
                  "inline-block max-w-full align-middle text-xs " +
                  (rain ? RAIN_COLOR[rain.kind] : "text-[color:var(--phosphor-dim)]")
                }
              >
                {rain
                  ? describeDayRainWindow(rain, t)
                  : wmoLabelIn(data.daily.weather_code[i], lang)}
              </span>
            </button>
          );
        })}
      </div>
    </div>
  );
}
