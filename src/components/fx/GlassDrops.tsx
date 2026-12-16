import { useEffect, useRef } from "react";
import { stepAll, type Drop } from "@/lib/glass-drops";
import { useMotionOk } from "./useMotionOk";

/**
 * Raindrops sliding down the pane while it rains. Sits behind the content like [Precipitation]: a canvas filling its
 * (relatively positioned, isolated) parent, ~30 fps, paused while the page is hidden, not drawn under reduced motion.
 */
export function GlassDrops({ active }: { active: boolean }) {
  const motionOk = useMotionOk();
  const ref = useRef<HTMLCanvasElement>(null);

  useEffect(() => {
    const canvas = ref.current;
    const host = canvas?.parentElement;
    const ctx = canvas?.getContext("2d");
    if (!active || !motionOk || !canvas || !host || !ctx) return;
    let drops: Drop[] = [];
    let raf = 0;
    let last = performance.now();
    const fit = () => {
      const dpr = window.devicePixelRatio || 1;
      canvas.width = Math.max(1, Math.round(host.clientWidth * dpr));
      canvas.height = Math.max(1, Math.round(host.clientHeight * dpr));
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    };
    fit();
    const tick = (now: number) => {
      raf = requestAnimationFrame(tick);
      const dt = Math.min(0.1, (now - last) / 1000);
      if (dt < 1 / 30 || document.hidden) return;
      last = now;
      const w = host.clientWidth;
      const h = host.clientHeight;
      drops = stepAll(drops, dt, w, h, Math.random);
      ctx.clearRect(0, 0, w, h);
      for (const d of drops) {
        if (d.vy > 0 && d.trailFrom < d.y) {
          ctx.fillStyle = "rgba(85,255,255,0.10)";
          ctx.fillRect(Math.round(d.x), d.trailFrom, 1, d.y - d.trailFrom);
        }
        ctx.fillStyle = "rgba(190,255,255,0.45)";
        const s = Math.max(2, Math.round(d.r * 1.6));
        ctx.fillRect(Math.round(d.x - s / 2), Math.round(d.y - s / 2), s, s);
        ctx.fillStyle = "rgba(255,255,255,0.7)";
        ctx.fillRect(Math.round(d.x - s / 2), Math.round(d.y - s / 2), 1, 1);
      }
    };
    raf = requestAnimationFrame(tick);
    window.addEventListener("resize", fit);
    return () => {
      cancelAnimationFrame(raf);
      window.removeEventListener("resize", fit);
    };
  }, [active, motionOk]);

  if (!active) return null;
  return (
    <canvas
      ref={ref}
      aria-hidden
      className="pointer-events-none absolute inset-0 -z-10 h-full w-full"
    />
  );
}
