import { useEffect, useMemo, useState } from "react";
import changelogMd from "../../CHANGELOG.md?raw";
import { parseChangelog, printout } from "@/lib/changelog";
import { APP_VERSION } from "@/lib/version";
import { releasesSince } from "@/lib/whats-new";
import { useI18n } from "@/lib/i18n";

const KEY = "hbw:whatsnew-seen";

/**
 * After an update: the lines of the changelog since the version the person last saw, as a short terminal printout they
 * dismiss. A fresh install only records the version (nothing to compare with) and says nothing.
 */
export function WhatsNew() {
  const { t } = useI18n();
  const [seen, setSeen] = useState<string | null | undefined>(undefined);

  useEffect(() => {
    try {
      const stored = localStorage.getItem(KEY);
      if (stored === null) localStorage.setItem(KEY, APP_VERSION); // first run: nothing to report
      setSeen(stored);
    } catch {
      setSeen(null); // private mode: never nag
    }
  }, []);

  const lines = useMemo(() => {
    if (!seen || seen === APP_VERSION) return [];
    return printout(releasesSince(parseChangelog(changelogMd), seen), 5);
  }, [seen]);

  if (lines.length === 0) return null;
  const dismiss = () => {
    try {
      localStorage.setItem(KEY, APP_VERSION);
    } catch {
      // ignore
    }
    setSeen(APP_VERSION);
  };
  return (
    <section className="terminal-box p-4 text-xs" aria-label={t.whatsNewTitle}>
      <p className="mb-2 text-[color:var(--phosphor-dim)]">$ git log --oneline {seen}..HEAD</p>
      <pre className="whitespace-pre-wrap break-words font-mono leading-relaxed">
        {lines.join("\n")}
      </pre>
      <button
        type="button"
        onClick={dismiss}
        className="mt-3 border border-[color:var(--phosphor-dim)]/40 px-3 py-1 uppercase tracking-widest hover:border-[color:var(--phosphor)]"
      >
        {t.whatsNewDismiss}
      </button>
    </section>
  );
}
