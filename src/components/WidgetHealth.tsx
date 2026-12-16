import { useCallback, useEffect, useState } from "react";
import { useI18n } from "@/lib/i18n";
import { isNative, openSystemSettings, widgetHealth } from "@/lib/native";
import {
  assess,
  overall,
  type Check,
  type Finding,
  type HealthFacts,
  type Status,
} from "@/lib/widget-health";

const COLOR: Record<Status, string> = {
  ok: "var(--phosphor)",
  warn: "var(--amber)",
  bad: "var(--crimson, #ff5555)",
};
const MARK: Record<Status, string> = { ok: "[ok]", warn: "[!!]", bad: "[xx]" };

/** What each check's button opens: the battery list, or this app's own page. */
const ACTION: Partial<Record<Check, "battery" | "app">> = {
  battery: "battery",
  unused: "app",
  autostart: "app",
  notifications: "app",
};

/**
 * "Will my widget stay fresh?": the placed widgets, the age of the last refresh, and the three phone settings that most
 * often stop it quietly (battery optimisation, notifications, a maker's autostart switch), each with a button that opens
 * the right screen. Only inside the app: a browser has no widget.
 */
export function WidgetHealth() {
  const { t } = useI18n();
  const [facts, setFacts] = useState<HealthFacts | null>(null);
  const load = useCallback(() => {
    widgetHealth().then(setFacts);
  }, []);

  useEffect(() => {
    load();
    // coming back from a system screen is the moment the answers change
    const onVisible = () => document.visibilityState === "visible" && load();
    document.addEventListener("visibilitychange", onVisible);
    return () => document.removeEventListener("visibilitychange", onVisible);
  }, [load]);

  if (!isNative() || !facts) return null;
  const findings = assess(facts, Date.now());
  const worst = overall(findings);

  return (
    <div>
      <div className="mb-2 flex items-baseline justify-between uppercase tracking-widest">
        <span className="text-[color:var(--phosphor-dim)]">{t.healthTitle}</span>
        <span className="text-[10px]" style={{ color: COLOR[worst] }}>
          {t.healthOverall[worst]}
        </span>
      </div>
      <ul className="space-y-1">
        {findings.map((f) => (
          <Row key={f.check} f={f} />
        ))}
      </ul>
    </div>
  );
}

function Row({ f }: { f: Finding }) {
  const { t } = useI18n();
  const target = f.status === "ok" ? undefined : ACTION[f.check];
  return (
    <li className="flex items-center justify-between gap-3 border border-[color:var(--phosphor-dim)]/40 px-3 py-2 text-sm">
      <span>
        <span style={{ color: COLOR[f.status] }}>{MARK[f.status]}</span>{" "}
        {t.healthCheck[f.check](f.status, f.value)}
      </span>
      {target && (
        <button
          type="button"
          onClick={() => void openSystemSettings(target)}
          className="shrink-0 border border-[color:var(--phosphor-dim)] px-2 py-0.5 text-[10px] uppercase tracking-widest hover:border-[color:var(--phosphor)]"
        >
          {t.healthOpen}
        </button>
      )}
    </li>
  );
}
