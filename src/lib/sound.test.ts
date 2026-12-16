import { describe, expect, test } from "bun:test";
import { SOUNDS, soundOn } from "./sound";

describe("sound", () => {
  test("silent without a stored choice (no window, no storage)", () => {
    expect(soundOn()).toBe(false);
  });
  test("every sound is quiet and short", () => {
    for (const notes of Object.values(SOUNDS)) {
      for (const n of notes) {
        expect(n.gain ?? 0.05).toBeLessThanOrEqual(0.1);
        expect(n.ms).toBeLessThanOrEqual(250);
      }
    }
  });
});
