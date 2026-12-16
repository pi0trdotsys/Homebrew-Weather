import { useEffect, useState } from "react";
import { APP_VERSION } from "@/lib/version";
import { play } from "@/lib/sound";

const KEY = "hbw:boot-seen";

/** What the boot screen prints, one line at a time. */
export const BOOT_LINES = [
  "HOMEBREW WEATHER BIOS v{v}",
  "memory check .......... ok",
  "phosphor warm-up ...... ok",
  "antenna ............... ok",
  "loading sky.sys",
];

/** Whether to show it: once for each version, and never to someone who asked for less motion. */
export function shouldBoot(seen: string | null, version: string, reducedMotion: boolean): boolean {
  return !reducedMotion && seen !== version;
}

export function BootSplash() {
  const [show, setShow] = useState(false);
  const [n, setN] = useState(0);

  useEffect(() => {
    let seen: string | null = null;
    try {
      seen = localStorage.getItem(KEY);
    } catch {
      // private mode: treat as seen, never nag
      return;
    }
    const reduced = window.matchMedia?.("(prefers-reduced-motion: reduce)").matches ?? false;
    if (!shouldBoot(seen, APP_VERSION, reduced)) return;
    try {
      localStorage.setItem(KEY, APP_VERSION);
    } catch {
      return;
    }
    setShow(true);
  }, []);

  useEffect(() => {
    if (!show) return;
    if (n >= BOOT_LINES.length) {
      const id = window.setTimeout(() => setShow(false), 350);
      return () => window.clearTimeout(id);
    }
    const id = window.setTimeout(() => {
      play("tick");
      setN((x) => x + 1);
    }, 260);
    return () => window.clearTimeout(id);
  }, [show, n]);

  if (!show) return null;
  return (
    <div
      role="presentation"
      onClick={() => setShow(false)}
      className="fixed inset-0 z-50 flex cursor-pointer items-start bg-black p-6 font-mono text-sm text-[color:var(--phosphor)]"
    >
      <div className="space-y-1">
        {BOOT_LINES.slice(0, n).map((l) => (
          <p key={l}>{l.replace("{v}", APP_VERSION)}</p>
        ))}
        <span className="blink">▓</span>
      </div>
    </div>
  );
}
