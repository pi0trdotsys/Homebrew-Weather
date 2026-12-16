import { Preferences } from "@capacitor/preferences";

/**
 * Small terminal sounds: a tick, a click, an alert beep. Off unless chosen, quiet when on, made on the spot with the
 * browser's audio (no files). The setting is mirrored into localStorage so a sound can ask without waiting for storage.
 */
export const SOUND_KEY = "settings:sound";
const MIRROR = "brew-wx:sound";

export async function loadSound(): Promise<boolean> {
  const { value } = await Preferences.get({ key: SOUND_KEY });
  const on = value === "true";
  mirror(on);
  return on;
}

export async function saveSound(on: boolean): Promise<void> {
  await Preferences.set({ key: SOUND_KEY, value: String(on) });
  mirror(on);
}

function mirror(on: boolean) {
  try {
    localStorage.setItem(MIRROR, on ? "1" : "0");
  } catch {
    // ignore
  }
}

export function soundOn(): boolean {
  try {
    return localStorage.getItem(MIRROR) === "1";
  } catch {
    return false;
  }
}

/** A note: [freq] Hz for [ms], at [gain] (kept low), starting [delayMs] from now. */
export type Note = { freq: number; ms: number; gain?: number; delayMs?: number };

export const SOUNDS: Record<"tick" | "click" | "alert" | "rain", Note[]> = {
  tick: [{ freq: 1400, ms: 18, gain: 0.03 }],
  click: [{ freq: 900, ms: 30, gain: 0.05 }],
  // a few soft, rising drops
  rain: [
    { freq: 1500, ms: 40, gain: 0.03 },
    { freq: 1900, ms: 40, gain: 0.03, delayMs: 110 },
    { freq: 1700, ms: 50, gain: 0.03, delayMs: 260 },
  ],
  alert: [
    { freq: 880, ms: 110, gain: 0.07 },
    { freq: 660, ms: 160, gain: 0.07, delayMs: 140 },
  ],
};

let ctx: AudioContext | null = null;

export function play(name: keyof typeof SOUNDS): void {
  if (!soundOn() || typeof window === "undefined") return;
  try {
    const AC =
      window.AudioContext ??
      (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
    if (!AC) return;
    ctx ??= new AC();
    const now = ctx.currentTime;
    for (const n of SOUNDS[name]) {
      const osc = ctx.createOscillator();
      const g = ctx.createGain();
      const start = now + (n.delayMs ?? 0) / 1000;
      osc.type = "square";
      osc.frequency.value = n.freq;
      g.gain.setValueAtTime(n.gain ?? 0.05, start);
      g.gain.exponentialRampToValueAtTime(0.0001, start + n.ms / 1000);
      osc.connect(g).connect(ctx.destination);
      osc.start(start);
      osc.stop(start + n.ms / 1000 + 0.02);
    }
  } catch {
    // a sound is never worth an error
  }
}
