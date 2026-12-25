import { describe, expect, test } from "bun:test";
import { readFileSync } from "node:fs";
import { join } from "node:path";

const ROOT = join(import.meta.dir, "../..");

describe("the page and the system bars", () => {
  // The Android app starts from its own HTML file, then the root route adds the same tag again. Capacitor reads the last
  // one: with "viewport-fit=cover" it draws the page under the clock and the navigation bar.
  for (const file of ["capacitor-entry.html", "src/routes/__root.tsx"]) {
    test(`${file} does not ask to be drawn under them`, () => {
      const viewport = readFileSync(join(ROOT, file), "utf8").match(
        /content(?:=|: )"(width=[^"]*)"/,
      );
      expect(viewport?.[1]).toBe("width=device-width, initial-scale=1");
    });
  }
});
