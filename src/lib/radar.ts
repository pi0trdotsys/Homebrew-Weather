// Rain radar: which map tiles cover a place, and which radar frames exist.
//
// Radar frames come from RainViewer (https://www.rainviewer.com/api.html): a JSON index of the last two hours
// of frames, every ten minutes, and 256 px tiles in the usual web-map scheme. The map under them is
// OpenStreetMap's standard tiles, darkened and tinted by the page. Both are asked for tiles only: the request
// carries the tile numbers (roughly where you are looking), never a name, an id or exact coordinates.
//
// OpenStreetMap's tile servers are for light use (https://operations.osmfoundation.org/policies/tiles/): a
// handful of tiles when this page is opened, nothing in the background. If that ever stops being acceptable,
// the base map is the only thing to swap: the radar draws fine on a plain dark ground.

export const TILE = 256;
export const MIN_ZOOM = 5;
export const MAX_ZOOM = 8;
export const DEFAULT_ZOOM = 7;

/** The view is this many world pixels (at the zoom's own scale) on a side, drawn into a canvas half that size. */
export const VIEW_SPAN = 512;

export const INDEX_URL = "https://api.rainviewer.com/public/weather-maps.json";

/** Position of a point in the whole world's pixel grid at [z]. */
export function worldPixel(lat: number, lon: number, z: number): { x: number; y: number } {
  const n = TILE * 2 ** z;
  const s = Math.sin((Math.max(-85.0511, Math.min(85.0511, lat)) * Math.PI) / 180);
  return {
    x: ((lon + 180) / 360) * n,
    y: (0.5 - Math.log((1 + s) / (1 - s)) / (4 * Math.PI)) * n,
  };
}

/** The inverse of [worldPixel]: the place under a point of the world's pixel grid. */
export function latLonAt(x: number, y: number, z: number): { lat: number; lon: number } {
  const n = TILE * 2 ** z;
  const lon = (x / n) * 360 - 180;
  const lat = (Math.atan(Math.sinh(Math.PI * (1 - (2 * y) / n))) * 180) / Math.PI;
  return { lat, lon };
}

/**
 * The place under a tap on the radar view: [fx], [fy] are 0..1 across the picture, which is [span] world pixels square and
 * centred on ([lat], [lon]) at zoom [z].
 */
export function pointToLatLon(
  lat: number,
  lon: number,
  z: number,
  fx: number,
  fy: number,
  span = VIEW_SPAN,
): { lat: number; lon: number } {
  const c = worldPixel(lat, lon, z);
  return latLonAt(c.x + (fx - 0.5) * span, c.y + (fy - 0.5) * span, z);
}

export type ViewTile = {
  /** Tile column and row, wrapped round the date line, at the zoom asked for. */
  x: number;
  y: number;
  /** Where the tile's top-left corner lands in the view, in world pixels (can be negative). */
  dx: number;
  dy: number;
};

/** The tiles that cover a [span]-pixel square view centred on the place. */
export function viewTiles(lat: number, lon: number, z: number, span = VIEW_SPAN): ViewTile[] {
  const c = worldPixel(lat, lon, z);
  const left = c.x - span / 2;
  const top = c.y - span / 2;
  const count = 2 ** z;
  const out: ViewTile[] = [];
  for (let ty = Math.floor(top / TILE); ty <= Math.floor((top + span - 1) / TILE); ty++) {
    if (ty < 0 || ty >= count) continue;
    for (let tx = Math.floor(left / TILE); tx <= Math.floor((left + span - 1) / TILE); tx++) {
      out.push({
        x: ((tx % count) + count) % count,
        y: ty,
        dx: tx * TILE - left,
        dy: ty * TILE - top,
      });
    }
  }
  return out;
}

export type Frame = { time: number; path: string };
export type RadarIndex = { host: string; frames: Frame[] };

const HOST_RE = /^https:\/\/[a-z0-9.-]+\.rainviewer\.com$/;
const PATH_RE = /^\/v2\/radar\/[A-Za-z0-9_-]+$/;

/**
 * The frames out of RainViewer's index, oldest first: the past ones and, when the service has any, its short
 * forecast. Anything that does not look like what it should (a host that is not RainViewer's, a path with odd
 * characters) is refused, since both end up in image URLs.
 */
export function parseIndex(json: unknown): RadarIndex | null {
  if (typeof json !== "object" || json === null) return null;
  const o = json as { host?: unknown; radar?: { past?: unknown; nowcast?: unknown } };
  if (typeof o.host !== "string" || !HOST_RE.test(o.host)) return null;
  const take = (v: unknown): Frame[] =>
    Array.isArray(v)
      ? v.flatMap((f) => {
          const fr = f as { time?: unknown; path?: unknown };
          return typeof fr.time === "number" && typeof fr.path === "string" && PATH_RE.test(fr.path)
            ? [{ time: fr.time, path: fr.path }]
            : [];
        })
      : [];
  const frames = [...take(o.radar?.past), ...take(o.radar?.nowcast)].sort(
    (a, b) => a.time - b.time,
  );
  return frames.length ? { host: o.host, frames } : null;
}

export function radarTileUrl(host: string, frame: Frame, z: number, x: number, y: number): string {
  // 2 = the "universal" colours, 1_1 = smoothed, with snow shown. The free service fixes the colours anyway.
  return `${host}${frame.path}/${TILE}/${z}/${x}/${y}/2/1_1.png`;
}

export function baseTileUrl(z: number, x: number, y: number): string {
  return `https://tile.openstreetmap.org/${z}/${x}/${y}.png`;
}

/** "now", "-40 min" or "+10 min" for a frame against the current time (both in seconds). */
export function frameLabel(frameTime: number, nowSec: number): string {
  const min = Math.round((frameTime - nowSec) / 60);
  if (Math.abs(min) < 5) return "now";
  return `${min > 0 ? "+" : "-"}${Math.abs(min)} min`;
}

/** Index of the frame closest to [nowSec], the one the animation rests on. */
export function nowIndex(frames: Frame[], nowSec: number): number {
  let best = 0;
  frames.forEach((f, i) => {
    if (Math.abs(f.time - nowSec) < Math.abs(frames[best].time - nowSec)) best = i;
  });
  return best;
}

export function clampZoom(z: number): number {
  return Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, Math.round(z)));
}

/** The map starts in its dim "night" look from this hour on... */
export const NIGHT_FROM = 21;
/** ...until this one in the morning. */
export const NIGHT_UNTIL = 6;

/** Whether [hour] (0-23) is in the night window; used to pick the radar's look when nobody has chosen one. */
export function isNightHour(hour: number): boolean {
  return hour >= NIGHT_FROM || hour < NIGHT_UNTIL;
}

/** The radar's look: [chosen] is what was saved ("night" / "day"), null when nobody chose, then the clock decides. */
export function radarLook(chosen: string | null, hour: number): "night" | "day" {
  if (chosen === "night" || chosen === "day") return chosen;
  return isNightHour(hour) ? "night" : "day";
}
