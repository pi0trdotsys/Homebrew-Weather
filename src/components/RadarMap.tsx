import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import {
  DEFAULT_ZOOM,
  MAX_ZOOM,
  MIN_ZOOM,
  TILE,
  VIEW_SPAN,
  baseTileUrl,
  radarLook,
  clampZoom,
  frameLabel,
  nowIndex,
  pointToLatLon,
  parseIndex,
  radarTileUrl,
  viewTiles,
  INDEX_URL,
  type RadarIndex,
} from "@/lib/radar";
import {
  GRID,
  arrowFor,
  cellsOf,
  compassIndex,
  kmPerWorldPixel,
  minutesUntil,
  motion,
  shiftBetween,
} from "@/lib/radar-motion";
import { useI18n } from "@/lib/i18n";

/** What is drawn: the view is VIEW_SPAN world pixels square, drawn at half size so it reads as pixels. */
const SCALE = 0.5;
const SIZE = VIEW_SPAN * SCALE;
const FRAME_MS = 650;
const REST_MS = 1800;

// The legend's swatches: the colours the service draws light, moderate and heavy rain in.
const LEGEND = ["#cfc087", "#6cd1eb", "#2f8fe0", "#ffd000", "#ff5a78"];

/** A tile at whole canvas pixels, one pixel wider than it is, so no seam shows where two meet. */
function drawTile(ctx: CanvasRenderingContext2D, img: HTMLImageElement, dx: number, dy: number) {
  const x = Math.round(dx * SCALE);
  const y = Math.round(dy * SCALE);
  ctx.drawImage(
    img,
    x,
    y,
    Math.round((dx + TILE) * SCALE) - x + 1,
    Math.round((dy + TILE) * SCALE) - y + 1,
  );
}

type Tiles = Map<string, HTMLImageElement | "missing">;

function loadImage(url: string, cache: Tiles): Promise<HTMLImageElement | "missing"> {
  const hit = cache.get(url);
  if (hit) return Promise.resolve(hit);
  return new Promise((resolve) => {
    const img = new Image();
    img.crossOrigin = "anonymous";
    img.onload = () => {
      cache.set(url, img);
      resolve(img);
    };
    img.onerror = () => {
      cache.set(url, "missing");
      resolve("missing");
    };
    img.src = url;
  });
}

export function RadarMap({
  lat,
  lon,
  name,
  onPick,
}: {
  lat: number;
  lon: number;
  name: string;
  /** A tap on the map picked a spot: offered as the place to look at. */
  onPick?: (lat: number, lon: number) => void;
}) {
  const { t } = useI18n();
  const [index, setIndex] = useState<RadarIndex | null>(null);
  const [failed, setFailed] = useState(false);
  const [zoom, setZoom] = useState(DEFAULT_ZOOM);
  const [frame, setFrame] = useState(0);
  const [playing, setPlaying] = useState(true);
  const [ready, setReady] = useState(false);
  // The dim "night" look: saved once chosen, else by the clock (see radarLook).
  const [look, setLook] = useState<"night" | "day">("day");
  useEffect(() => {
    let chosen: string | null = null;
    try {
      chosen = localStorage.getItem("hbw:radar-look");
    } catch {
      // private mode: the clock decides
    }
    setLook(radarLook(chosen, new Date().getHours()));
  }, []);
  const night = look === "night";
  // Where the rain is heading, worked out from the two latest past frames (see radar-motion).
  const [move, setMove] = useState<
    null | "none" | { arrow: string; dir: number; kmh: number; eta: number | null }
  >(null);
  const [picked, setPicked] = useState<{ lat: number; lon: number; fx: number; fy: number } | null>(
    null,
  );
  const baseRef = useRef<HTMLCanvasElement>(null);
  const radarRef = useRef<HTMLCanvasElement>(null);
  const tiles = useRef<Tiles>(new Map());
  const nowSec = useMemo(() => Math.floor(Date.now() / 1000), []);

  // The list of frames, once.
  useEffect(() => {
    let alive = true;
    fetch(INDEX_URL)
      .then((r) => (r.ok ? r.json() : Promise.reject(new Error(String(r.status)))))
      .then((json) => {
        const parsed = parseIndex(json);
        if (!alive) return;
        if (!parsed) return setFailed(true);
        setIndex(parsed);
        setFrame(nowIndex(parsed.frames, nowSec));
      })
      .catch(() => alive && setFailed(true));
    return () => {
      alive = false;
    };
  }, [nowSec]);

  const view = useMemo(() => viewTiles(lat, lon, zoom), [lat, lon, zoom]);
  // The canvases exist only once the index has come (until then there is a line of text), so the base map waits for it.
  const hasIndex = index !== null;

  // The base map: redrawn when the zoom changes.
  useEffect(() => {
    const canvas = baseRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    if (!ctx) return;
    let alive = true;
    ctx.imageSmoothingEnabled = false;
    ctx.fillStyle = "#040904";
    ctx.fillRect(0, 0, SIZE, SIZE);
    Promise.all(
      view.map((v) =>
        loadImage(baseTileUrl(zoom, v.x, v.y), tiles.current).then((img) => [v, img] as const),
      ),
    ).then((loaded) => {
      if (!alive) return;
      ctx.fillStyle = "#040904";
      ctx.fillRect(0, 0, SIZE, SIZE);
      for (const [v, img] of loaded) {
        if (img !== "missing") drawTile(ctx, img, v.dx, v.dy);
      }
    });
    return () => {
      alive = false;
    };
  }, [view, zoom, hasIndex]);

  const drawFrame = useCallback(
    async (i: number) => {
      const canvas = radarRef.current;
      const f = index?.frames[i];
      if (!canvas || !index || !f) return;
      const ctx = canvas.getContext("2d");
      if (!ctx) return;
      ctx.imageSmoothingEnabled = false;
      const loaded = await Promise.all(
        view.map((v) =>
          loadImage(radarTileUrl(index.host, f, zoom, v.x, v.y), tiles.current).then(
            (img) => [v, img] as const,
          ),
        ),
      );
      ctx.clearRect(0, 0, SIZE, SIZE);
      for (const [v, img] of loaded) {
        if (img !== "missing") drawTile(ctx, img, v.dx, v.dy);
      }
      // the place: a small square with four ticks, drawn last
      const c = SIZE / 2;
      ctx.fillStyle = "#ffffff";
      ctx.fillRect(c - 2, c - 2, 4, 4);
      ctx.fillStyle = "#55ffff";
      for (const [x, y, w, h] of [
        [c - 1, c - 9, 2, 5],
        [c - 1, c + 4, 2, 5],
        [c - 9, c - 1, 5, 2],
        [c + 4, c - 1, 5, 2],
      ]) {
        ctx.fillRect(x, y, w, h);
      }
    },
    [index, view, zoom],
  );

  // Warm the cache for every frame at this zoom, so the loop does not stutter; the picture shows as soon as
  // the first frame is there.
  useEffect(() => {
    if (!index) return;
    let alive = true;
    setReady(false);
    drawFrame(frame).then(() => alive && setReady(true));
    for (const f of index.frames) {
      for (const v of view)
        void loadImage(radarTileUrl(index.host, f, zoom, v.x, v.y), tiles.current);
    }
    return () => {
      alive = false;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [index, view, zoom]);

  useEffect(() => {
    if (index && ready) void drawFrame(frame);
  }, [frame, index, ready, drawFrame]);

  // The motion of the rain: the two newest past frames, cut into cells, one shift for the whole picture.
  useEffect(() => {
    if (!index || !ready) return;
    const i = nowIndex(index.frames, nowSec);
    if (i < 1) return;
    let alive = true;
    const cellsOfFrame = async (k: number) => {
      const f = index.frames[k];
      const loaded = await Promise.all(
        view.map((v) =>
          loadImage(radarTileUrl(index.host, f, zoom, v.x, v.y), tiles.current).then(
            (img) => [v, img] as const,
          ),
        ),
      );
      const c = document.createElement("canvas");
      c.width = SIZE;
      c.height = SIZE;
      const ctx = c.getContext("2d", { willReadFrequently: true });
      if (!ctx) throw new Error("no canvas");
      for (const [v, img] of loaded) if (img !== "missing") drawTile(ctx, img, v.dx, v.dy);
      return cellsOf(ctx.getImageData(0, 0, SIZE, SIZE).data, SIZE);
    };
    Promise.all([cellsOfFrame(i - 1), cellsOfFrame(i)])
      .then(([older, newer]) => {
        if (!alive) return;
        const gap = (index.frames[i].time - index.frames[i - 1].time) / 60;
        const sh = shiftBetween(older, newer);
        if (!sh || gap <= 0) return setMove("none");
        const cellKm = kmPerWorldPixel(lat, zoom) * (VIEW_SPAN / GRID);
        const m = motion(sh, cellKm, gap);
        setMove({
          arrow: arrowFor(m.toward),
          dir: compassIndex(m.toward),
          kmh: m.kmh,
          eta: minutesUntil(newer, sh, gap),
        });
      })
      .catch(() => alive && setMove(null));
    return () => {
      alive = false;
    };
  }, [index, ready, view, zoom, lat, nowSec]);

  // The loop: a beat per frame, a longer rest on the newest.
  useEffect(() => {
    if (!playing || !index || !ready) return;
    const last = index.frames.length - 1;
    const id = window.setTimeout(
      () => setFrame((f) => (f >= last ? 0 : f + 1)),
      frame === last ? REST_MS : FRAME_MS,
    );
    return () => window.clearTimeout(id);
  }, [playing, index, ready, frame]);

  if (failed) return <p className="text-sm text-[color:var(--amber)]">{t.radarError}</p>;
  if (!index) return <p className="text-sm text-[color:var(--phosphor-dim)]">{t.radarLoading}</p>;

  const current = index.frames[frame];
  const label = current ? frameLabel(current.time, nowSec) : "";
  const btn =
    "border border-[color:var(--phosphor-dim)]/60 px-3 py-1 text-xs uppercase tracking-widest hover:border-[color:var(--phosphor)] disabled:opacity-40";
  const canvasStyle = { imageRendering: "pixelated" as const, width: "100%", height: "100%" };

  return (
    <div className="space-y-3">
      <div
        className="terminal-box relative mx-auto aspect-square w-full max-w-[640px] cursor-crosshair overflow-hidden"
        onClick={(e) => {
          if (!onPick) return;
          const r = e.currentTarget.getBoundingClientRect();
          const fx = (e.clientX - r.left) / r.width;
          const fy = (e.clientY - r.top) / r.height;
          setPicked({ ...pointToLatLon(lat, lon, zoom, fx, fy), fx, fy });
        }}
      >
        {/* the map, tinted to the phosphor; the radar over it in its own colours */}
        <canvas
          ref={baseRef}
          width={SIZE}
          height={SIZE}
          style={{
            ...canvasStyle,
            position: "absolute",
            inset: 0,
            filter: `invert(1) grayscale(1) sepia(1) hue-rotate(62deg) saturate(2.4) brightness(${night ? 0.28 : 0.55}) contrast(1.1)`,
          }}
          aria-hidden
        />
        <canvas
          ref={radarRef}
          width={SIZE}
          height={SIZE}
          style={{ ...canvasStyle, position: "absolute", inset: 0, opacity: night ? 0.72 : 1 }}
          role="img"
          aria-label={`${name}: radar ${label}`}
        />
        <div className="pointer-events-none absolute left-2 top-2 bg-black/70 px-2 py-0.5 text-xs uppercase tracking-widest text-[color:var(--phosphor)]">
          {name}
        </div>
        <div className="pointer-events-none absolute right-2 top-2 bg-black/70 px-2 py-0.5 text-sm tracking-widest text-[color:var(--amber)]">
          {label}
        </div>
        {picked && (
          <span
            className="pointer-events-none absolute h-3 w-3 -translate-x-1/2 -translate-y-1/2 border-2 border-[color:var(--amber)]"
            style={{ left: `${picked.fx * 100}%`, top: `${picked.fy * 100}%` }}
          />
        )}
        {!ready && (
          <div className="absolute inset-0 grid place-items-center text-xs uppercase tracking-widest text-[color:var(--phosphor-dim)]">
            {t.radarLoading}
          </div>
        )}
      </div>

      <div className="mx-auto flex max-w-[640px] flex-wrap items-center gap-2">
        <button
          type="button"
          className={btn}
          aria-pressed={night}
          onClick={() => {
            const next = night ? "day" : "night";
            setLook(next);
            try {
              localStorage.setItem("hbw:radar-look", next);
            } catch {
              // ignore
            }
          }}
        >
          {night ? t.radarDay : t.radarNight}
        </button>
        <button type="button" className={btn} onClick={() => setPlaying((p) => !p)}>
          {playing ? t.radarPause : t.radarPlay}
        </button>
        <input
          type="range"
          min={0}
          max={index.frames.length - 1}
          value={frame}
          onChange={(e) => {
            setPlaying(false);
            setFrame(Number(e.target.value));
          }}
          className="min-w-24 flex-1 accent-[color:var(--phosphor)]"
          aria-label="radar frame"
        />
        <button
          type="button"
          className={btn}
          disabled={zoom <= MIN_ZOOM}
          onClick={() => setZoom((z) => clampZoom(z - 1))}
        >
          {t.radarZoomOut}
        </button>
        <button
          type="button"
          className={btn}
          disabled={zoom >= MAX_ZOOM}
          onClick={() => setZoom((z) => clampZoom(z + 1))}
        >
          {t.radarZoomIn}
        </button>
      </div>

      {onPick && (
        <div className="mx-auto flex max-w-[640px] items-center gap-3 text-xs">
          {picked ? (
            <>
              <span className="text-[color:var(--phosphor-dim)]">
                {picked.lat.toFixed(2)}°, {picked.lon.toFixed(2)}°
              </span>
              <button type="button" className={btn} onClick={() => onPick(picked.lat, picked.lon)}>
                {t.radarUsePoint}
              </button>
            </>
          ) : (
            <span className="text-[color:var(--phosphor-dim)]">{t.radarTapHint}</span>
          )}
        </div>
      )}

      {move && (
        <p className="mx-auto max-w-[640px] text-sm text-[color:var(--phosphor)]">
          {move === "none"
            ? t.radarMotionStill
            : t.radarMotion(move.arrow, t.compassTo[move.dir], Math.round(move.kmh), move.eta)}
        </p>
      )}
      <div className="mx-auto flex max-w-[640px] items-center gap-2 text-[10px] uppercase tracking-widest text-[color:var(--phosphor-dim)]">
        <span>{t.radarLegend}</span>
        {LEGEND.map((c) => (
          <span key={c} style={{ background: c }} className="inline-block h-2 w-6" />
        ))}
        <span>{t.radarLegendHeavy}</span>
      </div>
    </div>
  );
}
