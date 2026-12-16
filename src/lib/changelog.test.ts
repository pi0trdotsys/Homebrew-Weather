import { describe, expect, test } from "bun:test";
import { kindTag, parseChangelog, printout } from "./changelog";

const SAMPLE = `# Changelog

## [0.6.0-beta.33](https://github.com/o/r/compare/v0.6.0-beta.32...v0.6.0-beta.33) (2026-12-16)


### Features

* ostrzeżenie o upale ([716929c](https://github.com/o/r/commit/716929c0a0e92fa2af033e15bea19bdf5ef0f4c8))

### Bug Fixes

* test układów ([7f3b027](https://github.com/o/r/commit/7f3b027))

## [0.6.0-beta.32](https://github.com/o/r/compare/a...b) (2026-12-15)

### Features

* tryb podróży ([af0499d](https://github.com/o/r/commit/af0499d))
`;

describe("changelog", () => {
  test("reads versions, dates and items without links", () => {
    const r = parseChangelog(SAMPLE);
    expect(r.map((x) => x.version)).toEqual(["0.6.0-beta.33", "0.6.0-beta.32"]);
    expect(r[0].date).toBe("2026-12-16");
    expect(r[0].items).toEqual([
      { kind: "Features", text: "ostrzeżenie o upale" },
      { kind: "Bug Fixes", text: "test układów" },
    ]);
  });

  test("the printout looks like a commit log", () => {
    const lines = printout(parseChangelog(SAMPLE));
    expect(lines[0]).toBe("* 0.6.0-beta.33  (2026-12-16)");
    expect(lines[1]).toBe("    feat: ostrzeżenie o upale");
    expect(lines[2]).toBe("    fix: test układów");
    expect(printout(parseChangelog(SAMPLE), 1)).toHaveLength(3);
  });

  test("tags and an empty file", () => {
    expect(kindTag("Features")).toBe("feat");
    expect(kindTag("Bug Fixes")).toBe("fix");
    expect(kindTag("")).toBe("misc");
    expect(parseChangelog("")).toEqual([]);
  });
});
