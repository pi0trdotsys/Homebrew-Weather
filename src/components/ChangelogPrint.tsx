import { useEffect, useMemo, useState } from "react";
import changelogMd from "../../CHANGELOG.md?raw";
import { parseChangelog, printout } from "@/lib/changelog";
import { prefersMotion } from "@/components/fx/useMotionOk";
import { play } from "@/lib/sound";
import { useI18n } from "@/lib/i18n";

/** The version history as a terminal printout: `git log` typed out line by line (all at once under reduced motion). */
export function ChangelogPrint() {
  const { t } = useI18n();
  const [all, setAll] = useState(false);
  const lines = useMemo(() => printout(parseChangelog(changelogMd), all ? 1000 : 4), [all]);
  const [shown, setShown] = useState(0);

  useEffect(() => {
    if (!prefersMotion()) {
      setShown(lines.length);
      return;
    }
    if (shown >= lines.length) return;
    const id = window.setTimeout(() => {
      if (shown % 3 === 0) play("tick");
      setShown((n) => n + 1);
    }, 55);
    return () => window.clearTimeout(id);
  }, [shown, lines.length]);

  if (lines.length === 0) return null;
  return (
    <section className="terminal-box mt-6 p-5 text-xs" aria-label={t.changelogTitle}>
      <p className="mb-2 text-[color:var(--phosphor-dim)]">$ git log --oneline --decorate</p>
      <pre className="whitespace-pre-wrap break-words font-mono leading-relaxed">
        {lines.slice(0, shown).join("\n")}
        {shown < lines.length && <span className="blink">▓</span>}
      </pre>
      <button
        type="button"
        onClick={() => {
          setShown(0);
          setAll((v) => !v);
        }}
        className="mt-3 border border-[color:var(--phosphor-dim)]/40 px-3 py-1 uppercase tracking-widest hover:border-[color:var(--phosphor)]"
      >
        {all ? t.changelogLess : t.changelogMore}
      </button>
    </section>
  );
}
