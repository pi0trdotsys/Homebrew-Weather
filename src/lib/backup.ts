// Export and import of settings and saved places, as one block of text to keep (notes, a message to yourself).
// There is no cloud copy on purpose, so this is the way settings survive a new phone.
//
// Pure: `buildBackup` and `parseBackup` work on plain objects; backup-io below talks to Preferences.

export const FORMAT = 1;
const MAX_VALUE = 200_000;
const EXTRA_KEYS = ["brew-wx:cities", "brew-wx:coords", "brew-wx:interval"] as const;

/** Whether a stored key belongs in a backup: every setting, the saved places, the current place and the refresh interval. */
export function isBackupKey(key: string): boolean {
  return key.startsWith("settings:") || (EXTRA_KEYS as readonly string[]).includes(key);
}

export type Backup = { format: number; app: string; keys: Record<string, string> };

export function buildBackup(all: Record<string, string | null>, app: string): Backup {
  const keys: Record<string, string> = {};
  for (const k of Object.keys(all).sort()) {
    const v = all[k];
    if (isBackupKey(k) && typeof v === "string") keys[k] = v;
  }
  return { format: FORMAT, app, keys };
}

export type Parsed =
  { ok: true; keys: Record<string, string> } | { ok: false; reason: "json" | "format" | "empty" };

/** Reads a pasted backup: anything that is not ours is refused, and keys outside the backup set are dropped, never written. */
export function parseBackup(text: string): Parsed {
  let o: unknown;
  try {
    o = JSON.parse(text);
  } catch {
    return { ok: false, reason: "json" };
  }
  if (typeof o !== "object" || o === null) return { ok: false, reason: "format" };
  const b = o as { format?: unknown; keys?: unknown };
  if (b.format !== FORMAT || typeof b.keys !== "object" || b.keys === null)
    return { ok: false, reason: "format" };
  const keys: Record<string, string> = {};
  for (const [k, v] of Object.entries(b.keys as Record<string, unknown>)) {
    if (isBackupKey(k) && typeof v === "string" && v.length <= MAX_VALUE) keys[k] = v;
  }
  return Object.keys(keys).length ? { ok: true, keys } : { ok: false, reason: "empty" };
}
