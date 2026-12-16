// "Is my widget going to stay fresh?" — judged from facts the native side reports (HbwPlugin.widgetHealth).
// Pure, so the verdicts are tested; the settings screen only draws them.

export type HealthFacts = {
  /** Widgets placed on the home screen. */
  count: number;
  /** Epoch ms the freshest cached forecast was written; 0 if none. */
  lastUpdateAt: number;
  notificationsGranted: boolean;
  /** Android leaves the app unrestricted in the background (battery optimisation off for it). */
  batteryUnrestricted: boolean;
  /** Lower-case maker name, "xiaomi", "samsung", … */
  manufacturer: string;
  /** Android's "pause app activity if unused" is on for the app (it stops background refreshes after weeks without opening it). */
  pausedWhenUnused: boolean;
};

export type Check = "widgets" | "fresh" | "battery" | "unused" | "notifications" | "autostart";
export type Status = "ok" | "warn" | "bad";
export type Finding = { check: Check; status: Status; value?: string };

/** The refresh runs every 30 minutes or so; this long without one is no longer "between refreshes". */
export const STALE_AFTER_MS = 3 * 60 * 60 * 1000;
export const VERY_STALE_AFTER_MS = 12 * 60 * 60 * 1000;

/** Makers whose own task killer ignores the standard battery switch and needs "autostart" on. */
export const AUTOSTART_MAKERS = [
  "xiaomi",
  "redmi",
  "poco",
  "oppo",
  "realme",
  "oneplus",
  "vivo",
  "huawei",
  "honor",
  "asus",
];

export function needsAutostart(manufacturer: string): boolean {
  return AUTOSTART_MAKERS.includes(manufacturer.trim().toLowerCase());
}

/** "12 min", "3 h", "2 d": how long ago, coarse. */
export function ago(ms: number): string {
  const min = Math.max(0, Math.round(ms / 60000));
  if (min < 60) return `${min} min`;
  const h = Math.round(min / 60);
  return h < 48 ? `${h} h` : `${Math.round(h / 24)} d`;
}

export function assess(f: HealthFacts, now: number): Finding[] {
  const out: Finding[] = [];
  out.push({ check: "widgets", status: f.count > 0 ? "ok" : "warn", value: String(f.count) });
  if (f.count > 0) {
    if (f.lastUpdateAt <= 0) {
      out.push({ check: "fresh", status: "bad" });
    } else {
      const age = Math.max(0, now - f.lastUpdateAt);
      out.push({
        check: "fresh",
        status: age >= VERY_STALE_AFTER_MS ? "bad" : age >= STALE_AFTER_MS ? "warn" : "ok",
        value: ago(age),
      });
    }
  }
  out.push({ check: "battery", status: f.batteryUnrestricted ? "ok" : "warn" });
  if (f.pausedWhenUnused) out.push({ check: "unused", status: "warn" });
  out.push({ check: "notifications", status: f.notificationsGranted ? "ok" : "warn" });
  if (needsAutostart(f.manufacturer)) out.push({ check: "autostart", status: "warn" });
  return out;
}

/** The worst status among the findings, for a one-word header. */
export function overall(findings: Finding[]): Status {
  if (findings.some((x) => x.status === "bad")) return "bad";
  if (findings.some((x) => x.status === "warn")) return "warn";
  return "ok";
}
