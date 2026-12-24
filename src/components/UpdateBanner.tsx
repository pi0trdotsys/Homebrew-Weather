import { Link } from "@tanstack/react-router";
import { useEffect, useState } from "react";

import { useI18n } from "@/lib/i18n";
import { checkForUpdate, isNative, updateSeen } from "@/lib/native";

const DISMISSED_KEY = "brew-wx:update-dismissed";

/**
 * A one-line note on the dashboard when a newer version of the app is out, leading to ./settings where
 * the update itself is. Only in the Android app, and only when the (rate-limited, quiet) check found
 * something; dismissing it is remembered for that version, and a newer one brings it back.
 */
export function UpdateBanner() {
  const { t } = useI18n();
  const [latest, setLatest] = useState<{ version: string; tag: string } | null>(null);

  useEffect(() => {
    if (!isNative()) return;
    let alive = true;
    void checkForUpdate(false).then((info) => {
      if (!alive || info?.state !== "available" || !info.latest || !info.tag) return;
      let dismissed: string | null = null;
      try {
        dismissed = localStorage.getItem(DISMISSED_KEY);
      } catch {
        // storage unavailable: show it
      }
      if (dismissed !== info.tag) setLatest({ version: info.latest, tag: info.tag });
    });
    return () => {
      alive = false;
    };
  }, []);

  if (!latest) return null;

  const dismiss = () => {
    try {
      localStorage.setItem(DISMISSED_KEY, latest.tag);
    } catch {
      // ignore: it will show again next launch
    }
    updateSeen();
    setLatest(null);
  };

  return (
    <div className="terminal-box flex flex-wrap items-center gap-x-3 gap-y-2 px-3 py-2 text-xs">
      <span className="text-[color:var(--phosphor-dim)]">{"// "}</span>
      <span className="min-w-0 flex-1">{t.updateBanner(latest.version)}</span>
      <Link
        to="/settings"
        className="border border-[color:var(--phosphor)] px-3 py-1.5 uppercase tracking-widest hover:bg-[color:var(--phosphor)] hover:text-black"
      >
        {t.updateBannerLink}
      </Link>
      <button
        type="button"
        onClick={dismiss}
        aria-label={t.updateDismiss}
        title={t.updateDismiss}
        className="px-1.5 text-[color:var(--phosphor-dim)] hover:text-[color:var(--crimson)]"
      >
        ×
      </button>
    </div>
  );
}
