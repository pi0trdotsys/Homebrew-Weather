/**
 * Where the rain is heading, from two radar frames: the web twin of the widget's RadarNowcast. The picture is cut into
 * GRID x GRID cells, one shift for the whole picture is found that best carries the rain of the older frame onto the newer,
 * and that shift is carried forward to see whether, and when, the rain reaches the middle (the place). Crude on purpose:
 * rain neither grows nor fades. Pure, so it is tested without a browser.
 */
export const GRID = 32;
/** The most the rain may move between the two frames, in cells, in each direction. */
export const MAX_SHIFT = 4;
/** Rain in fewer cells than this in the older frame is too little to tell how it moves. */
export const MIN_CELLS = 6;
/** "Near the place": the cells within this many of the middle. */
export const NEAR = 1;
/** How far ahead to look, in minutes. */
export const LOOKAHEAD_MIN = 120;

const MID = GRID / 2;

export type Cells = Uint8Array;
export type Shift = { dx: number; dy: number };

/** Cuts RGBA [data] of a [size] x [size] picture into GRID x GRID cells; a cell is rain when enough of its pixels are drawn. */
export function cellsOf(data: Uint8ClampedArray, size: number, minPixels = 4): Cells {
  const out = new Uint8Array(GRID * GRID);
  const step = Math.floor(size / GRID);
  for (let cy = 0; cy < GRID; cy++) {
    for (let cx = 0; cx < GRID; cx++) {
      let n = 0;
      for (let y = cy * step; y < (cy + 1) * step; y++) {
        for (let x = cx * step; x < (cx + 1) * step; x++) {
          if (data[(y * size + x) * 4 + 3] > 20) n++;
        }
      }
      if (n >= minPixels) out[cy * GRID + cx] = 1;
    }
  }
  return out;
}

/** The shift in cells over the gap between the frames that best carries [older] onto [newer]; null when it is unknowable or still. */
export function shiftBetween(older: Cells, newer: Cells): Shift | null {
  let count = 0;
  for (const v of older) if (v) count++;
  if (count < MIN_CELLS) return null;
  let best: Shift | null = null;
  let bestScore = -1;
  for (let dy = -MAX_SHIFT; dy <= MAX_SHIFT; dy++) {
    for (let dx = -MAX_SHIFT; dx <= MAX_SHIFT; dx++) {
      let score = 0;
      for (let y = 0; y < GRID; y++) {
        for (let x = 0; x < GRID; x++) {
          if (!older[y * GRID + x]) continue;
          const nx = x + dx;
          const ny = y + dy;
          if (nx >= 0 && nx < GRID && ny >= 0 && ny < GRID && newer[ny * GRID + nx]) score++;
        }
      }
      // on a tie the smaller move wins: when in doubt, call it still
      const smaller = best && Math.abs(dx) + Math.abs(dy) < Math.abs(best.dx) + Math.abs(best.dy);
      if (score > bestScore || (score === bestScore && smaller)) {
        bestScore = score;
        best = { dx, dy };
      }
    }
  }
  if (!best || bestScore < MIN_CELLS / 2 || (best.dx === 0 && best.dy === 0)) return null;
  return best;
}

/** The rain's speed in km/h and the bearing it moves towards (0 north, 90 east), from a shift per [gapMin] minutes of [cellKm] cells. */
export function motion(
  shift: Shift,
  cellKm: number,
  gapMin: number,
): { kmh: number; toward: number } {
  const km = Math.hypot(shift.dx, shift.dy) * cellKm;
  const kmh = gapMin > 0 ? (km / gapMin) * 60 : 0;
  // y grows downwards (south), so north is -dy
  const toward = (Math.atan2(shift.dx, -shift.dy) * 180) / Math.PI;
  return { kmh, toward: (toward + 360) % 360 };
}

/** Minutes until the rain of [newer], moving by [shift] per [gapMin], is within NEAR cells of the middle; null if it is not within the look-ahead or already there. */
export function minutesUntil(newer: Cells, shift: Shift, gapMin: number): number | null {
  if (newer[MID * GRID + MID]) return null;
  for (let t = Math.max(5, gapMin / 4); t <= LOOKAHEAD_MIN; t += Math.max(5, gapMin / 4)) {
    const k = t / gapMin;
    const mx = Math.round(shift.dx * k);
    const my = Math.round(shift.dy * k);
    for (let y = 0; y < GRID; y++) {
      for (let x = 0; x < GRID; x++) {
        if (!newer[y * GRID + x]) continue;
        if (Math.abs(x + mx - MID) <= NEAR && Math.abs(y + my - MID) <= NEAR) return Math.round(t);
      }
    }
  }
  return null;
}

/** An arrow character for a bearing (0 north, 90 east): 8 steps. */
export function arrowFor(bearing: number): string {
  const arrows = ["↑", "↗", "→", "↘", "↓", "↙", "←", "↖"];
  return arrows[Math.round(bearing / 45) % 8];
}

/** The eight compass points in the order of a bearing's 45-degree steps, N first. */
export function compassIndex(bearing: number): number {
  return Math.round(bearing / 45) % 8;
}

/** Kilometres one world pixel covers at [lat] and zoom [z] (a 256 px tile at zoom z covers the world's width over 2^z). */
export function kmPerWorldPixel(lat: number, z: number): number {
  return (40075 * Math.cos((lat * Math.PI) / 180)) / (256 * 2 ** z);
}
