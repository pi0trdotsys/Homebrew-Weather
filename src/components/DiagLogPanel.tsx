import { useCallback, useEffect, useState } from "react";
import { useI18n } from "@/lib/i18n";
import { clearDiagLog, diagLog, isNative } from "@/lib/native";

/**
 * What went wrong lately, kept on this phone only: the widget's sources are best-effort, so a failure otherwise shows nowhere.
 * Copy it to share it; nothing is sent from here. Only inside the app.
 */
export function DiagLogPanel() {
  const { t } = useI18n();
  const [text, setText] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);
  const load = useCallback(() => {
    void diagLog().then(setText);
  }, []);
  useEffect(load, [load]);

  if (!isNative() || text === null) return null;
  const lines = text.split("\n").filter(Boolean);

  const copy = () => {
    void navigator.clipboard?.writeText(text).then(() => {
      setCopied(true);
      window.setTimeout(() => setCopied(false), 1500);
    });
  };

  return (
    <div>
      <div className="mb-2 uppercase tracking-widest text-[color:var(--phosphor-dim)]">
        {t.diagTitle}
      </div>
      {lines.length === 0 ? (
        <p className="px-1 text-[10px] uppercase tracking-widest text-[color:var(--phosphor-dim)]">
          {t.diagEmpty}
        </p>
      ) : (
        <>
          <pre className="max-h-48 overflow-auto border border-[color:var(--phosphor-dim)]/40 p-2 text-[10px] leading-4">
            {lines.join("\n")}
          </pre>
          <div className="mt-2 flex gap-2">
            <button
              type="button"
              onClick={copy}
              className="border border-[color:var(--phosphor-dim)] px-2 py-0.5 text-[10px] uppercase tracking-widest hover:border-[color:var(--phosphor)]"
            >
              {copied ? t.diagCopied : t.diagCopy}
            </button>
            <button
              type="button"
              onClick={() => void clearDiagLog().then(load)}
              className="border border-[color:var(--phosphor-dim)] px-2 py-0.5 text-[10px] uppercase tracking-widest hover:border-[color:var(--phosphor)]"
            >
              {t.diagClear}
            </button>
          </div>
        </>
      )}
      <p className="px-1 pt-2 text-[10px] uppercase tracking-widest text-[color:var(--phosphor-dim)]">
        {t.diagNote}
      </p>
    </div>
  );
}
