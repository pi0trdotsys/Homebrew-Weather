import { describe, expect, test } from "bun:test";
import { buildBackup, isBackupKey, parseBackup } from "./backup";

describe("backup", () => {
  test("settings, places, current place and interval are in; caches and dismissals are out", () => {
    expect(isBackupKey("settings:lang")).toBe(true);
    expect(isBackupKey("brew-wx:cities")).toBe(true);
    expect(isBackupKey("brew-wx:coords")).toBe(true);
    expect(isBackupKey("brew-wx:cache:abc")).toBe(false);
    expect(isBackupKey("brew-wx:pin-dismissed")).toBe(false);
    expect(isBackupKey("something:else")).toBe(false);
  });

  test("build keeps only what belongs, sorted, and round-trips", () => {
    const b = buildBackup(
      {
        "settings:tone": "rude",
        "brew-wx:cache:x": "big",
        "brew-wx:cities": "[1]",
        "settings:gone": null,
      },
      "0.6.0",
    );
    expect(Object.keys(b.keys)).toEqual(["brew-wx:cities", "settings:tone"]);
    const p = parseBackup(JSON.stringify(b));
    expect(p).toEqual({ ok: true, keys: b.keys });
  });

  test("garbage, other formats and empty backups are refused", () => {
    expect(parseBackup("not json")).toEqual({ ok: false, reason: "json" });
    expect(parseBackup("[]")).toEqual({ ok: false, reason: "format" });
    expect(parseBackup(JSON.stringify({ format: 2, keys: {} }))).toEqual({
      ok: false,
      reason: "format",
    });
    expect(parseBackup(JSON.stringify({ format: 1, keys: { "settings:a": 5 } }))).toEqual({
      ok: false,
      reason: "empty",
    });
  });

  test("a hand-edited backup cannot write keys outside the set", () => {
    const p = parseBackup(
      JSON.stringify({
        format: 1,
        keys: { "settings:lang": "pl", "brew-wx:cache:x": "evil", other: "x" },
      }),
    );
    expect(p).toEqual({ ok: true, keys: { "settings:lang": "pl" } });
  });
});
