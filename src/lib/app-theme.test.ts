import { describe, expect, test } from "bun:test";
import { APP_THEMES, DEFAULT_APP_THEME, parseAppTheme } from "./app-theme";

describe("app theme", () => {
  test("a known name is kept, anything else is the default", () => {
    for (const t of APP_THEMES) expect(parseAppTheme(t)).toBe(t);
    expect(parseAppTheme("purple")).toBe(DEFAULT_APP_THEME);
    expect(parseAppTheme(null)).toBe(DEFAULT_APP_THEME);
    expect(parseAppTheme(undefined)).toBe(DEFAULT_APP_THEME);
  });
});
