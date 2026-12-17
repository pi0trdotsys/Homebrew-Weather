import { describe, expect, test } from "bun:test";
import type { ReleaseNote } from "./changelog";
import { releasesSince, WHATS_NEW_MAX } from "./whats-new";

const rel = (v: string): ReleaseNote => ({
  version: v,
  date: "",
  items: [{ kind: "Features", text: v }],
});
const LOG = ["0.6.0-beta.35", "0.6.0-beta.34", "0.6.0-beta.33", "0.6.0-beta.32"].map(rel);

describe("what's new", () => {
  test("lists the releases above the last one seen, newest first", () => {
    expect(releasesSince(LOG, "0.6.0-beta.33").map((r) => r.version)).toEqual([
      "0.6.0-beta.35",
      "0.6.0-beta.34",
    ]);
  });

  test("nothing when up to date, on a first run, or for a version the log does not know", () => {
    expect(releasesSince(LOG, "0.6.0-beta.35")).toEqual([]);
    expect(releasesSince(LOG, null)).toEqual([]);
    expect(releasesSince(LOG, "0.1.0")).toEqual([]);
  });

  test("a long absence is capped", () => {
    const long = Array.from({ length: 20 }, (_, i) => rel(`0.6.0-beta.${40 - i}`));
    expect(releasesSince(long, "0.6.0-beta.21")).toHaveLength(WHATS_NEW_MAX);
  });
});
