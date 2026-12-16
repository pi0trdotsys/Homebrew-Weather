/** One release from CHANGELOG.md (release-please's format), with the links taken out. */
export type ReleaseNote = {
  version: string;
  date: string;
  /** "Features", "Bug Fixes", ... mapped to what each line is. */
  items: { kind: string; text: string }[];
};

const stripLinks = (s: string) =>
  s
    .replace(/\s*\(\[[0-9a-f]{7,}\]\([^)]*\)\)\s*$/, "") // the trailing "([abc1234](url))"
    .replace(/\[([^\]]+)\]\([^)]*\)/g, "$1")
    .trim();

/** Parses release-please's CHANGELOG.md, newest first as written. Lines it does not understand are skipped. */
export function parseChangelog(md: string): ReleaseNote[] {
  const out: ReleaseNote[] = [];
  let cur: ReleaseNote | null = null;
  let kind = "";
  for (const raw of md.split("\n")) {
    const line = raw.trimEnd();
    const head = /^##\s+\[?([^\]\s]+)\]?(?:\([^)]*\))?\s*(?:\((\d{4}-\d{2}-\d{2})\))?/.exec(line);
    if (head && line.startsWith("## ")) {
      cur = { version: head[1], date: head[2] ?? "", items: [] };
      out.push(cur);
      kind = "";
      continue;
    }
    if (line.startsWith("### ")) {
      kind = line.slice(4).trim();
      continue;
    }
    if (cur && line.startsWith("* ")) cur.items.push({ kind, text: stripLinks(line.slice(2)) });
  }
  return out;
}

/** The terminal line for an item: "feat" / "fix" / the heading in lower case. */
export function kindTag(kind: string): string {
  const k = kind.toLowerCase();
  if (k.startsWith("feature")) return "feat";
  if (k.startsWith("bug")) return "fix";
  return k || "misc";
}

/** All lines of the printout for [releases], as plain strings, newest first: a commit-log look. */
export function printout(releases: ReleaseNote[], limit = 5): string[] {
  const lines: string[] = [];
  for (const r of releases.slice(0, limit)) {
    lines.push(`* ${r.version}${r.date ? `  (${r.date})` : ""}`);
    for (const it of r.items) lines.push(`    ${kindTag(it.kind)}: ${it.text}`);
  }
  return lines;
}
