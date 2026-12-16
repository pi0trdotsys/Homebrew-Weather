import { describe, expect, test } from "bun:test";
import { shouldBoot } from "./BootSplash";

describe("boot splash", () => {
  test("shows once per version", () => {
    expect(shouldBoot(null, "1.0", false)).toBe(true);
    expect(shouldBoot("1.0", "1.0", false)).toBe(false);
    expect(shouldBoot("1.0", "1.1", false)).toBe(true);
  });
  test("never with reduced motion", () => {
    expect(shouldBoot(null, "1.0", true)).toBe(false);
  });
});
