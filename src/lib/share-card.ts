/**
 * A weather card to send to a friend: the place, the number, the sky, drawn like the screen it comes from. Pure canvas, no
 * network, so it renders offline and carries nothing but what is on it.
 */
export type CardFacts = {
  city: string;
  temp: number;
  label: string;
  high: number;
  low: number;
  feels: number;
  when: string;
};

export const CARD_W = 1080;
export const CARD_H = 1350;

export function tempColor(t: number): string {
  if (t <= 0) return "#7fd4ff";
  if (t <= 10) return "#5fe0c8";
  if (t <= 20) return "#7dff7d";
  if (t <= 28) return "#ffb000";
  return "#ff5a4a";
}

export function drawCard(ctx: CanvasRenderingContext2D, f: CardFacts): void {
  ctx.fillStyle = "#050a05";
  ctx.fillRect(0, 0, CARD_W, CARD_H);
  // scanlines
  ctx.fillStyle = "rgba(0,0,0,0.25)";
  for (let y = 0; y < CARD_H; y += 6) ctx.fillRect(0, y, CARD_W, 2);
  ctx.strokeStyle = "#2f6b3a";
  ctx.lineWidth = 6;
  ctx.strokeRect(40, 40, CARD_W - 80, CARD_H - 80);

  ctx.textBaseline = "alphabetic";
  ctx.fillStyle = "#7dff7d";
  ctx.font = "56px VT323, ui-monospace, monospace";
  ctx.fillText(`┌─ ${f.city.toUpperCase()} ─┐`, 90, 160);

  const big = `${Math.round(f.temp)}°`;
  ctx.font = "bold 420px VT323, ui-monospace, monospace";
  ctx.fillStyle = tempColor(f.temp);
  ctx.shadowColor = tempColor(f.temp);
  ctx.shadowBlur = 40;
  ctx.fillText(big, 90, 620);
  ctx.shadowBlur = 0;

  ctx.fillStyle = "#7dff7d";
  ctx.font = "88px VT323, ui-monospace, monospace";
  ctx.fillText(f.label, 90, 760);

  ctx.fillStyle = "#4a9a58";
  ctx.font = "64px VT323, ui-monospace, monospace";
  ctx.fillText(`▲ ${Math.round(f.high)}°   ▼ ${Math.round(f.low)}°`, 90, 880);
  ctx.fillText(`~ ${Math.round(f.feels)}°`, 90, 960);

  ctx.font = "44px VT323, ui-monospace, monospace";
  ctx.fillText(f.when, 90, CARD_H - 150);
  ctx.fillStyle = "#2f6b3a";
  ctx.fillText("HOMEBREW WEATHER", 90, CARD_H - 90);
}

/** The lines of the year card, already worded (the card does not know a language). */
export type YearCardFacts = {
  city: string;
  title: string;
  /** Big figure lines: label on the left, value on the right. */
  rows: { label: string; value: string; color?: string }[];
  /** Up to two short lines under the figures. */
  footer: string[];
};

/** Sets a VT323 font of at most [px] that makes [text] fit [maxW], never smaller than [minPx]. */
function fitFont(
  ctx: CanvasRenderingContext2D,
  text: string,
  maxW: number,
  px: number,
  bold = false,
  minPx = 26,
) {
  let size = px;
  for (;;) {
    ctx.font = `${bold ? "bold " : ""}${size}px VT323, ui-monospace, monospace`;
    if (size <= minPx || ctx.measureText(text).width <= maxW) return;
    size -= 2;
  }
}

export function drawYearCard(ctx: CanvasRenderingContext2D, f: YearCardFacts): void {
  ctx.fillStyle = "#050a05";
  ctx.fillRect(0, 0, CARD_W, CARD_H);
  ctx.fillStyle = "rgba(0,0,0,0.25)";
  for (let y = 0; y < CARD_H; y += 6) ctx.fillRect(0, y, CARD_W, 2);
  ctx.strokeStyle = "#2f6b3a";
  ctx.lineWidth = 6;
  ctx.strokeRect(40, 40, CARD_W - 80, CARD_H - 80);
  ctx.textBaseline = "alphabetic";
  ctx.fillStyle = "#7dff7d";
  ctx.font = "56px VT323, ui-monospace, monospace";
  ctx.fillText(`┌─ ${f.city.toUpperCase()} ─┐`, 90, 160);
  ctx.font = "bold 120px VT323, ui-monospace, monospace";
  ctx.shadowColor = "#7dff7d";
  ctx.shadowBlur = 30;
  ctx.fillText(f.title, 90, 310);
  ctx.shadowBlur = 0;
  let y = 440;
  for (const r of f.rows) {
    ctx.font = "bold 76px VT323, ui-monospace, monospace";
    const valueW = ctx.measureText(r.value).width;
    ctx.fillStyle = "#4a9a58";
    fitFont(ctx, r.label, CARD_W - 180 - valueW - 30, 52);
    ctx.fillText(r.label, 90, y);
    ctx.font = "bold 76px VT323, ui-monospace, monospace";
    ctx.fillStyle = r.color ?? "#7dff7d";
    ctx.textAlign = "right";
    ctx.fillText(r.value, CARD_W - 90, y + 6);
    ctx.textAlign = "left";
    y += 106;
  }
  ctx.fillStyle = "#4a9a58";
  f.footer.slice(0, 2).forEach((line, i) => {
    fitFont(ctx, line, CARD_W - 180, 44);
    ctx.fillText(line, 90, CARD_H - 170 + i * 46);
  });
  ctx.fillStyle = "#2f6b3a";
  ctx.fillText("HOMEBREW WEATHER", 90, CARD_H - 70);
}

async function toBlob(draw: (ctx: CanvasRenderingContext2D) => void): Promise<Blob> {
  const canvas = document.createElement("canvas");
  canvas.width = CARD_W;
  canvas.height = CARD_H;
  const ctx = canvas.getContext("2d");
  if (!ctx) throw new Error("no canvas");
  try {
    await document.fonts?.load("56px VT323");
  } catch {
    // the fallback face is fine
  }
  draw(ctx);
  return new Promise((resolve, reject) =>
    canvas.toBlob((b) => (b ? resolve(b) : reject(new Error("no blob"))), "image/png"),
  );
}

export function renderCard(f: CardFacts): Promise<Blob> {
  return toBlob((ctx) => drawCard(ctx, f));
}

export function renderYearCard(f: YearCardFacts): Promise<Blob> {
  return toBlob((ctx) => drawYearCard(ctx, f));
}

export async function blobToBase64(blob: Blob): Promise<string> {
  const bytes = new Uint8Array(await blob.arrayBuffer());
  let bin = "";
  for (let i = 0; i < bytes.length; i += 0x8000)
    bin += String.fromCharCode(...bytes.subarray(i, i + 0x8000));
  return btoa(bin);
}
