import { useEffect, useRef, useState } from "react";

import { Toggle } from "@/components/Toggle";
import { useI18n, type Lang } from "@/lib/i18n";
import {
  checkForUpdate,
  installUpdate,
  isNative,
  onUpdateEvents,
  type UpdateInfo,
} from "@/lib/native";
import { loadUpdateCheck, saveUpdateCheck } from "@/lib/settings";

const BUTTON =
  "border border-[color:var(--phosphor)] px-3 py-1.5 text-xs uppercase tracking-widest hover:bg-[color:var(--phosphor)] hover:text-black disabled:opacity-50";
const NOTE = "px-1 text-[10px] uppercase tracking-widest text-[color:var(--phosphor-dim)]";

/** "28 Nov, 14:20": when the last successful check was, in the app's language. */
const checkedAt = (ms: number, lang: Lang) =>
  new Date(ms).toLocaleString(lang === "pl" ? "pl-PL" : "en-GB", {
    day: "numeric",
    month: "short",
    hour: "2-digit",
    minute: "2-digit",
  });

const megabytes = (bytes?: number) =>
  bytes && bytes > 0 ? `${(bytes / (1024 * 1024)).toFixed(1)} MB` : "";

/**
 * ./settings, "updates": what is installed, whether a newer version is out, and a button that downloads
 * and installs it from inside the app (Android still asks for the final confirmation). Only in the
 * Android app: a browser has nothing to update.
 */
export function UpdatePanel() {
  const { t, lang } = useI18n();
  const [enabled, setEnabled] = useState<boolean | null>(null);
  const [info, setInfo] = useState<UpdateInfo | null>(null);
  const [checking, setChecking] = useState(false);
  const [progress, setProgress] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const total = useRef(0);

  useEffect(() => {
    if (!isNative()) return;
    void loadUpdateCheck().then(setEnabled);
    void checkForUpdate(false).then(setInfo);
    let stop = () => {};
    let alive = true;
    void onUpdateEvents({
      status: ({ status, detail }) => {
        if (!alive) return;
        if (status === "downloading") setProgress(t.updateDownloading("0%"));
        else if (status === "verifying") setProgress(t.updateVerifying);
        else if (status === "installing") setProgress(t.updateInstalling);
        else if (status === "needs-confirmation") setProgress(t.updateConfirm);
        else if (status === "done") setProgress(t.updateDone);
        else {
          setProgress(null);
          setNotice(t.updateFailed(detail ?? "?"));
          setBusy(false);
        }
      },
      progress: (done, all) => {
        if (!alive) return;
        total.current = all;
        if (all > 0) setProgress(t.updateDownloading(`${Math.round((done / all) * 100)}%`));
      },
    }).then((off) => {
      if (alive) stop = off;
      else off();
    });
    return () => {
      alive = false;
      stop();
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  if (!isNative()) return null;

  const changeEnabled = (on: boolean) => {
    setEnabled(on);
    void saveUpdateCheck(on);
  };

  const checkNow = async () => {
    setChecking(true);
    setNotice(null);
    setInfo(await checkForUpdate(true));
    setChecking(false);
  };

  const install = async () => {
    setBusy(true);
    setNotice(null);
    const result = await installUpdate();
    if (result === "needs-permission") {
      setNotice(t.updateNeedsPermission);
      setBusy(false);
    } else if (result !== "started") {
      setBusy(false);
    }
  };

  const available = info?.state === "available";
  return (
    <div>
      <div className="mb-2 uppercase tracking-widest text-[color:var(--phosphor-dim)]">
        {t.updateSection}
      </div>
      <div className="space-y-2">
        <p className="px-1 text-sm">
          {info?.current ? t.updateCurrent(info.current) : t.updateChecking}
        </p>
        {info?.state === "current" && <p className={NOTE}>{t.updateUpToDate}</p>}
        {info && info.lastCheckedAt > 0 && (
          <p className={NOTE}>{t.updateChecked(checkedAt(info.lastCheckedAt, lang))}</p>
        )}
        {available && (
          <p className="px-1 text-sm text-[color:var(--amber)]">
            {t.updateAvailable(info.latest ?? "", megabytes(info.sizeBytes))}
          </p>
        )}
        {available && info.notes && (
          <p className={NOTE + " whitespace-pre-line"} style={{ textTransform: "none" }}>
            {info.notes}
          </p>
        )}
        {info?.state === "error" && <p className={NOTE}>{t.updateError(info.message ?? "?")}</p>}
        {info?.state === "disabled" && <p className={NOTE}>{t.updateOffNote}</p>}
        {progress && (
          <p role="status" className="px-1 text-xs text-[color:var(--amber)]">
            {progress}
          </p>
        )}
        {notice && (
          <p role="status" className="px-1 text-xs text-[color:var(--amber)]">
            {notice}
          </p>
        )}
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            className={BUTTON}
            onClick={() => void checkNow()}
            disabled={checking || busy}
          >
            {checking ? t.updateChecking : t.updateCheckNow}
          </button>
          {available && (
            <button type="button" className={BUTTON} onClick={() => void install()} disabled={busy}>
              {t.updateInstall}
            </button>
          )}
        </div>
        <Toggle label={t.updateToggle} checked={enabled !== false} onChange={changeEnabled} />
        <p className={NOTE}>{t.updateNote}</p>
      </div>
    </div>
  );
}
