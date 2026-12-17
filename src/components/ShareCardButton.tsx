import { useState } from "react";
import { useI18n } from "@/lib/i18n";
import { isNative, shareImage } from "@/lib/native";
import { blobToBase64, renderCard, type CardFacts } from "@/lib/share-card";

type Props =
  | { facts: CardFacts; render?: undefined; title?: undefined; filename?: undefined }
  | { facts?: undefined; render: () => Promise<Blob>; title: string; filename?: string };

/** "Share": draws the weather card and hands it to the system share sheet (the browser's own, or a download as a last resort). */
export function ShareCardButton(props: Props) {
  const title = props.facts ? props.facts.city : props.title;
  const filename = props.filename ?? "homebrew-weather.png";
  const { t } = useI18n();
  const [busy, setBusy] = useState(false);
  const [note, setNote] = useState<string | null>(null);

  const share = async () => {
    setBusy(true);
    setNote(null);
    try {
      const blob = await (props.facts ? renderCard(props.facts) : props.render());
      if (isNative()) {
        if (!(await shareImage(await blobToBase64(blob)))) setNote(t.shareFailed);
        return;
      }
      const file = new File([blob], filename, { type: "image/png" });
      if (navigator.canShare?.({ files: [file] })) {
        await navigator.share({ files: [file], title });
        return;
      }
      const url = URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = filename;
      a.click();
      URL.revokeObjectURL(url);
    } catch (e) {
      // a dismissed share sheet is not an error
      if ((e as Error).name !== "AbortError") setNote(t.shareFailed);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="flex items-center gap-3">
      <button
        type="button"
        onClick={share}
        disabled={busy}
        className="border border-[color:var(--phosphor-dim)]/40 px-3 py-2 text-xs uppercase tracking-widest hover:border-[color:var(--phosphor)] disabled:opacity-40"
      >
        {busy ? t.shareBusy : t.shareButton}
      </button>
      {note && <span className="text-xs text-[color:var(--crimson)]">{note}</span>}
    </div>
  );
}
