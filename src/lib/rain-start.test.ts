import { describe, expect, test } from "bun:test";
import { rainStarted } from "./rain-start";

describe("rain started", () => {
  test("only a dry-to-wet change counts", () => {
    expect(rainStarted(false, true)).toBe(true);
    expect(rainStarted(true, true)).toBe(false);
    expect(rainStarted(true, false)).toBe(false);
    expect(rainStarted(false, false)).toBe(false);
  });
  test("the first look at the page is not a start", () => {
    expect(rainStarted(null, true)).toBe(false);
  });
});
