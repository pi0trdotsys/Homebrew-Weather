import { useState } from "react";
import { Preferences } from "@capacitor/preferences";
import { useI18n } from "@/lib/i18n";
import { buildBackup, parseBackup } from "@/lib/backup";
import { refreshWidgets } from "@/lib/native";
import { APP_VERSION } from "@/lib/version";

/** Settings and saved places as one block of text: copy it out, paste it in on a new phone. */
export function BackupPanel() {
  const { t } = useI18n();
  const [text, setText] = useState("");
  const [msg, setMsg] = useState("");

  const doExport = async () => {
    const { keys } = await Preferences.keys();
    const all: Record<string, string | null> = {};
    for (const k of keys) all[k] = (await Preferences.get({ key: k })).value;
    const out = JSON.stringify(buildBackup(all, APP_VERSION), null, 1);
    setText(out);
    try {
      await navigator.clipboard.writeText(out);
      setMsg(t.backupCopied);
    } catch {
      setMsg(t.backupSelect);
    }
  };

  const doImport = async () => {
    const p = parseBackup(text);
    if (!p.ok) {
      setMsg(t.backupBad[p.reason]);
      return;
    }
    for (const [key, value] of Object.entries(p.keys)) await Preferences.set({ key, value });
    refreshWidgets();
    setMsg(t.backupDone(Object.keys(p.keys).length));
    window.setTimeout(() => window.location.reload(), 800);
  };

  const btn =
    "border border-[color:var(--phosphor-dim)] px-2 py-0.5 text-[10px] uppercase tracking-widest hover:border-[color:var(--phosphor)]";
  return (
    <div>
      <div className="mb-2 uppercase tracking-widest text-[color:var(--phosphor-dim)]">
        {t.backupTitle}
      </div>
      <textarea
        value={text}
        onChange={(e) => setText(e.target.value)}
        rows={4}
        spellCheck={false}
        placeholder={t.backupPlaceholder}
        className="w-full border border-[color:var(--phosphor-dim)]/40 bg-transparent p-2 text-[10px] leading-4"
      />
      <div className="mt-2 flex flex-wrap items-center gap-2">
        <button type="button" className={btn} onClick={() => void doExport()}>
          {t.backupExport}
        </button>
        <button
          type="button"
          className={btn}
          onClick={() => void doImport()}
          disabled={!text.trim()}
        >
          {t.backupImport}
        </button>
        <span className="text-[10px] uppercase tracking-widest text-[color:var(--phosphor-dim)]">
          {msg}
        </span>
      </div>
      <p className="px-1 pt-2 text-[10px] uppercase tracking-widest text-[color:var(--phosphor-dim)]">
        {t.backupNote}
      </p>
    </div>
  );
}
