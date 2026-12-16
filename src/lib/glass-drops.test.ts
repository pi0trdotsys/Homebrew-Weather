import { describe, expect, test } from "bun:test";
import { MAX_DROPS, newDrop, stepAll, stepDrop } from "./glass-drops";

const fixed = (v: number) => () => v;

describe("glass drops", () => {
  test("a new drop clings, then runs once it is heavy enough", () => {
    const d = newDrop(100, 100, fixed(0.5));
    expect(d.vy).toBe(0);
    for (let i = 0; i < 20 && d.vy === 0; i++) stepDrop(d, 0.5, 100, fixed(0.5));
    expect(d.vy).toBeGreaterThan(0);
  });

  test("a drop that runs off the bottom is gone", () => {
    const d = { x: 5, y: 99, r: 3, limit: 3, vy: 80, trailFrom: 90 };
    let alive = true;
    for (let i = 0; i < 10 && alive; i++) alive = stepDrop(d, 0.1, 100, fixed(0.99));
    expect(alive).toBe(false);
  });

  test("there are never more than the maximum", () => {
    let drops = [] as ReturnType<typeof stepAll>;
    for (let i = 0; i < 2000; i++) drops = stepAll(drops, 0.05, 300, 200, Math.random, 50);
    expect(drops.length).toBeLessThanOrEqual(MAX_DROPS);
  });
});
