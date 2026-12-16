import { useEffect, useState } from "react";
import { createFileRoute, Link } from "@tanstack/react-router";
import { RadarMap } from "@/components/RadarMap";
import { useI18n } from "@/lib/i18n";
import { loadCoords, type Coords } from "@/lib/settings";

export const Route = createFileRoute("/radar")({
  head: () => ({
    meta: [
      { title: "radar — Homebrew Weather" },
      { name: "description", content: "The last two hours of rain radar around your place." },
    ],
  }),
  component: Radar,
});

function Radar() {
  const { t } = useI18n();
  const [coords, setCoords] = useState<Coords | null | undefined>(undefined);

  useEffect(() => {
    let alive = true;
    loadCoords().then(
      (c) => alive && setCoords(c && Number.isFinite(c.lat) && Number.isFinite(c.lon) ? c : null),
    );
    return () => {
      alive = false;
    };
  }, []);

  return (
    <div className="mx-auto max-w-3xl px-4 py-8 sm:px-6">
      <Link
        to="/"
        className="text-xs uppercase tracking-widest text-[color:var(--phosphor-dim)] hover:text-[color:var(--phosphor)]"
      >
        ← cd ~/
      </Link>
      <h1 className="mt-4 font-display text-4xl crt-glow">{t.radarTitle}</h1>
      <div className="mt-6">
        {coords === undefined ? null : coords === null ? (
          <p className="text-sm text-[color:var(--phosphor-dim)]">{t.radarNoPlace}</p>
        ) : (
          <RadarMap lat={coords.lat} lon={coords.lon} name={coords.name} />
        )}
      </div>
      <p className="mt-6 text-[10px] uppercase tracking-widest text-[color:var(--phosphor-dim)]">
        {t.radarNote}
      </p>
    </div>
  );
}
