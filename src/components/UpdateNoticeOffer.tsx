import { useEffect, useState } from "react";

import { useI18n } from "@/lib/i18n";
import { ensureNotificationPermission, isNative, notificationsGranted } from "@/lib/native";
import { loadUpdateCheck } from "@/lib/settings";

const KEY = "brew-wx:update-notice-offer";

/** Set on the first opening: coming back to the dashboard within it is not a second one. */
let firstOpening = false;

/**
 * Says once, from the second opening on, that the app can notify about new versions, before Android asks for the
 * permission. Whatever the answer, it does not come back; ./settings has the switch and the button.
 */
export function UpdateNoticeOffer() {
  const { t } = useI18n();
  const [show, setShow] = useState(false);

  useEffect(() => {
    if (!isNative()) return;
    let alive = true;
    try {
      const stored = localStorage.getItem(KEY);
      if (stored === null) {
        localStorage.setItem(KEY, "opened");
        firstOpening = true;
      }
      if (firstOpening || stored === "answered") return;
    } catch {
      return; // storage unavailable: it could not remember the answer
    }
    void Promise.all([loadUpdateCheck(), notificationsGranted()]).then(([wanted, granted]) => {
      if (alive) setShow(wanted && !granted);
    });
    return () => {
      alive = false;
    };
  }, []);

  if (!show) return null;

  const answer = (allow: boolean) => {
    try {
      localStorage.setItem(KEY, "answered");
    } catch {
      // ignore: it will ask again next launch
    }
    setShow(false);
    if (allow) void ensureNotificationPermission();
  };

  return (
    <div className="terminal-box flex flex-wrap items-center gap-x-3 gap-y-2 px-3 py-2 text-xs">
      <span className="text-[color:var(--phosphor-dim)]">{"// "}</span>
      <span className="min-w-0 flex-1">{t.updateOffer}</span>
      <button
        type="button"
        onClick={() => answer(true)}
        className="border border-[color:var(--phosphor)] px-3 py-1.5 uppercase tracking-widest hover:bg-[color:var(--phosphor)] hover:text-black"
      >
        {t.updateNotifyAllow}
      </button>
      <button
        type="button"
        onClick={() => answer(false)}
        aria-label={t.updateDismiss}
        title={t.updateDismiss}
        className="px-1.5 text-[color:var(--phosphor-dim)] hover:text-[color:var(--crimson)]"
      >
        ×
      </button>
    </div>
  );
}
