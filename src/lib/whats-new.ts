import type { ReleaseNote } from "./changelog";

/** The most versions one "what's new" card lists, however long the app was left alone. */
export const WHATS_NEW_MAX = 5;

/**
 * What changed since [seen], the version the person last looked at: the releases above it in the changelog (newest first),
 * at most [WHATS_NEW_MAX]. Nothing for a first run ([seen] null) or a version the changelog does not know: there is no
 * "since" to report, and a wall of the whole history would only be noise.
 */
export function releasesSince(releases: ReleaseNote[], seen: string | null): ReleaseNote[] {
  if (!seen) return [];
  const at = releases.findIndex((r) => r.version === seen);
  if (at <= 0) return [];
  return releases.slice(0, Math.min(at, WHATS_NEW_MAX));
}
