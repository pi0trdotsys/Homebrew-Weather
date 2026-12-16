/**
 * Raindrops on the glass: each one appears, swells for a while, then slides down in jerks and leaves a thin trail,
 * like water on a window. Pure stepping so it can be tested; the canvas component only draws.
 */
export type Drop = {
  x: number;
  y: number;
  /** Radius in px; a drop starts small and grows until it is heavy enough to run. */
  r: number;
  /** Radius at which it lets go. */
  limit: number;
  /** Pixels per second once running, 0 while it clings. */
  vy: number;
  /** Where its trail starts, px. */
  trailFrom: number;
};

export const MAX_DROPS = 14;

export function newDrop(w: number, h: number, rnd: () => number): Drop {
  const limit = 2 + rnd() * 2.2;
  return { x: rnd() * w, y: rnd() * h * 0.7, r: 0.8, limit, vy: 0, trailFrom: 0 };
}

/** Advances [d] by [dt] seconds; false when it has run off the bottom. */
export function stepDrop(d: Drop, dt: number, h: number, rnd: () => number): boolean {
  if (d.vy === 0) {
    d.r += dt * 0.5;
    if (d.r >= d.limit) {
      d.vy = 40 + rnd() * 50;
      d.trailFrom = d.y;
    }
    return true;
  }
  // running: a jerk now and then, slowing as it thins
  d.y += d.vy * dt;
  d.r = Math.max(1, d.r - dt * 0.35);
  if (rnd() < dt * 1.2) d.vy = Math.max(0, d.vy * (0.3 + rnd() * 0.4));
  if (d.vy === 0 || d.vy < 6) {
    // stuck again: a small drop that may start to run once it has grown
    d.vy = 0;
    d.limit = d.r + 0.8 + rnd() * 1.4;
  }
  return d.y - d.r < h;
}

/** The drops after [dt]: finished ones replaced while it is still raining, keeping at most [MAX_DROPS]. */
export function stepAll(
  drops: Drop[],
  dt: number,
  w: number,
  h: number,
  rnd: () => number,
  spawnPerSec = 2.2,
): Drop[] {
  const alive = drops.filter((d) => stepDrop(d, dt, h, rnd));
  if (alive.length < MAX_DROPS && rnd() < spawnPerSec * dt) alive.push(newDrop(w, h, rnd));
  return alive;
}
