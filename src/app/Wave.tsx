"use client";
import { useEffect, useRef } from "react";
export default function Wave({ live }: { live: boolean }) {
  const ref = useRef<HTMLCanvasElement>(null);
  useEffect(() => {
    const c = ref.current!,
      g = c.getContext("2d")!;
    let frame = 0,
      last = -100,
      w = 0,
      h = 0;
    const quiet = matchMedia("(prefers-reduced-motion: reduce)").matches;
    function draw(now: number) {
      if (!quiet) frame = requestAnimationFrame(draw);
      if (now - last < 55) return;
      last = now;
      const t = now * 0.00042,
        a = live ? 1.35 : 1;
      g.clearRect(0, 0, w, h);
      let seed = 8471;
      const random = () => {
        seed = (seed * 16807) % 2147483647;
        return seed / 2147483647;
      };
      for (let side of [-1, 1]) {
        g.save();
        g.translate(w / 2, h / 2);
        g.scale(side, 1);
        const width = w * 0.5;
        const point = (x: number, k: number) => {
          const u = x / width;
          const s = Math.sin(
            u * 9.1 - 0.72 + side * 0.28 + k * 1.95 + Math.sin(t) * 0.21,
          );
          return (
            a *
            (s * (14 + 30 * u) +
              Math.sin(u * 14 + side * 1.4 + k * 2 + t * 0.65) * 11 +
              Math.cos(u * 5 + side * 0.6) * k * 24) *
            Math.min(1, u * 4)
          );
        };
        const grad = g.createLinearGradient(0, 0, width, 0);
        grad.addColorStop(0, "#ffda87");
        grad.addColorStop(0.47, "#ffe2a0");
        grad.addColorStop(0.76, "#f5b956");
        grad.addColorStop(1, "#c48e4844");
        g.strokeStyle = grad;
        g.fillStyle = grad;
        for (let i = 0; i < 50; i++) {
          const k = (i - 24) / 26;
          g.globalAlpha = 0.09 + 0.13 * (1 - Math.abs(k));
          g.lineWidth = 0.65;
          g.beginPath();
          for (let x = 0; x <= width + 3; x += 3) g.lineTo(x, point(x, k));
          g.stroke();
        }
        for (let i = 0; i < 3; i++) {
          g.globalAlpha = [0.83, 0.37, 0.45][i];
          g.lineWidth = i === 0 ? 1.45 : 0.9;
          g.shadowColor = "#ffb533";
          g.shadowBlur = 9;
          g.beginPath();
          for (let x = 0; x < width + 2; x += 2)
            g.lineTo(x, point(x, [-0.18, 0.6, -0.84][i]));
          g.stroke();
        }
        g.shadowBlur = 0;
        for (let i = 0; i < 3100; i++) {
          const x = random() * width,
            k = random() * 2 - 1;
          const y =
            point(x, k) + (random() - 0.5) * Math.pow(random(), 3) * 148;
          const r = random() ** 4 * 1.6 + 0.5;
          g.globalAlpha =
            (0.2 + random() * 0.68) * (0.8 + 0.2 * Math.sin(i + t * 5));
          g.fillRect(x, y, r, r);
        }
        g.restore();
      }
    }
    const ro = new ResizeObserver(() => {
      const d = Math.min(devicePixelRatio, 2);
      w = c.clientWidth;
      h = c.clientHeight;
      c.width = w * d;
      c.height = h * d;
      g.setTransform(d, 0, 0, d, 0, 0);
      cancelAnimationFrame(frame);
      last = -100;
      draw(0);
    });
    ro.observe(c);
    return () => {
      ro.disconnect();
      cancelAnimationFrame(frame);
    };
  }, [live]);
  return <canvas ref={ref} aria-hidden="true" />;
}
