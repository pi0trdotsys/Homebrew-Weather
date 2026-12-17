import { useState } from "react";
import { useI18n } from "@/lib/i18n";
import { fetchYear, type YearSummary } from "@/lib/year-summary";
import { renderYearCard, type YearCardFacts } from "@/lib/share-card";
import { ShareCardButton } from "@/components/ShareCardButton";

/** "The year in weather": a year of this place's daily weather from the archive, fetched only when asked, as a card to share. */
export function YearCard({
  lat,
  lon,
  name,
  today,
}: {
  lat: number;
  lon: number;
  name: string;
  today: string;
}) {
  const { t, lang } = useI18n();
  const [state, setState] = useState<"idle" | "loading" | "error">("idle");
  const [sum, setSum] = useState<YearSummary | null>(null);

  const load = async () => {
    setState("loading");
    try {
      setSum(await fetchYear(lat, lon, today));
      setState("idle");
    } catch {
      setState("error");
    }
  };

  const day = (iso: string) =>
    new Date(`${iso}T12:00:00Z`).toLocaleDateString(lang, {
      day: "numeric",
      month: "short",
      timeZone: "UTC",
    });
  const facts: YearCardFacts | null = sum
    ? {
        city: name,
        title: t.yearCardTitle,
        rows: [
          ...(sum.hottest
            ? [
                {
                  label: `${t.yearHottest} · ${day(sum.hottest.date)}`,
                  value: `${Math.round(sum.hottest.temp)}°`,
                  color: "#ff5a4a",
                },
              ]
            : []),
          ...(sum.coldest
            ? [
                {
                  label: `${t.yearColdest} · ${day(sum.coldest.date)}`,
                  value: `${Math.round(sum.coldest.temp)}°`,
                  color: "#7fd4ff",
                },
              ]
            : []),
          ...(sum.wettest
            ? [
                {
                  label: `${t.yearWettest} · ${day(sum.wettest.date)}`,
                  value: `${Math.round(sum.wettest.mm)} mm`,
                  color: "#5fa8ff",
                },
              ]
            : []),
          { label: t.yearFrostDays, value: String(sum.frostDays) },
          { label: t.yearHotDays, value: String(sum.hotDays) },
          { label: t.yearRainyDays, value: String(sum.rainyDays) },
          { label: t.yearTotalRain, value: `${sum.totalMm} mm` },
        ],
        footer: t.yearFooter(sum.days),
      }
    : null;

  return (
    <section className="terminal-box space-y-3 p-4" aria-label={t.yearTitle}>
      <h2 className="text-xs uppercase tracking-widest text-[color:var(--phosphor-dim)]">
        {t.yearTitle}
      </h2>
      {!facts && (
        <button
          type="button"
          onClick={load}
          disabled={state === "loading"}
          className="border border-[color:var(--phosphor-dim)]/40 px-3 py-2 text-xs uppercase tracking-widest hover:border-[color:var(--phosphor)] disabled:opacity-40"
        >
          {state === "loading" ? t.yearLoading : t.yearShow}
        </button>
      )}
      {state === "error" && <p className="text-xs text-[color:var(--crimson)]">{t.yearError}</p>}
      {!facts && (
        <p className="text-[10px] uppercase tracking-widest text-[color:var(--phosphor-dim)]">
          {t.yearNote}
        </p>
      )}
      {facts && (
        <>
          <dl className="grid grid-cols-[1fr_auto] gap-x-4 gap-y-1 text-sm">
            {facts.rows.map((r) => (
              <div key={r.label} className="contents">
                <dt className="text-[color:var(--phosphor-dim)]">{r.label}</dt>
                <dd className="text-right font-display text-lg crt-glow">{r.value}</dd>
              </div>
            ))}
          </dl>
          <p className="text-xs text-[color:var(--phosphor-dim)]">{facts.footer}</p>
          <ShareCardButton
            render={() => renderYearCard(facts)}
            title={name}
            filename="homebrew-weather-year.png"
          />
        </>
      )}
    </section>
  );
}
