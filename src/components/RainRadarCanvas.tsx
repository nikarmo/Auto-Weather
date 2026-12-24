import { useEffect, useRef, useState, useCallback } from 'react';
import { Play, Pause, Plus, Minus, Wind, Route, LocateFixed, Maximize2, Layers, Compass, ChevronLeft, ChevronRight } from 'lucide-react';
import type { ImgwRadarManifest, RainViewerManifest, UnitSystem, WeatherCityData, WeatherProvider } from '../types/weather';
import { formatDistance, formatRainRate, classifyRainIntensity } from '../data/weatherData';
import { drawLiveMapAndRadarTiles } from '../services/radarTiles';
import { tr, translateIntensity } from '../i18n/translations';

interface RainRadarCanvasProps {
  city: WeatherCityData;
  units: UnitSystem;
  isDark: boolean;
  provider: WeatherProvider;
  rainViewerManifest: RainViewerManifest | null;
  imgwManifest?: ImgwRadarManifest | null;
  openWeatherConfigured: boolean;
  compact?: boolean;
  headingDeg?: number;
  onExpand?: () => void;
}

interface ProbePoint {
  nx: number;
  ny: number;
}

const TIME_MIN = -30;
const TIME_MAX = 90;

/** Evaluates simulated rainfall intensity (mm/h) at normalized map coordinate (nx, ny) for a given offset in minutes */
function sampleRainAtPoint(
  city: WeatherCityData,
  nx: number,
  ny: number,
  offsetMinutes: number
): number {
  const hours = offsetMinutes / 60;
  let total = 0;

  for (const cell of city.radarCells) {
    const cx = cell.x + cell.vx * hours;
    const cy = cell.y + cell.vy * hours;
    const dx = nx - cx;
    const dy = ny - cy;
    const cos = Math.cos(-cell.rotation);
    const sin = Math.sin(-cell.rotation);
    const rx = (dx * cos - dy * sin) / cell.radiusX;
    const ry = (dx * sin + dy * cos) / cell.radiusY;
    const d2 = rx * rx + ry * ry;
    if (d2 < 1.35) {
      const falloff = Math.exp(-d2 * 2.1);
      total += cell.intensity * falloff * 11.5;
    }
  }

  return Number(Math.min(18, total).toFixed(1));
}

export function RainRadarCanvas({
  city,
  units,
  isDark,
  provider,
  rainViewerManifest,
  imgwManifest = null,
  openWeatherConfigured,
  compact = false,
  headingDeg = 35,
  onExpand,
}: RainRadarCanvasProps) {
  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const containerRef = useRef<HTMLDivElement | null>(null);

  const [offsetMinutes, setOffsetMinutes] = useState<number>(0);
  const [isPlaying, setIsPlaying] = useState<boolean>(true);
  const [zoom, setZoom] = useState<number>(1);
  const [showWind, setShowWind] = useState<boolean>(true);
  const [showRoads, setShowRoads] = useState<boolean>(true);
  const [showHeadingCone, setShowHeadingCone] = useState<boolean>(true);
  const [showImgwGrsVideo, setShowImgwGrsVideo] = useState<boolean>(false);
  const [probe, setProbe] = useState<ProbePoint | null>(null);
  const [tileTick, setTileTick] = useState<number>(0);

  // Reset probe and offset gently on city switch
  useEffect(() => {
    setOffsetMinutes(0);
    setProbe(null);
  }, [city.id]);

  useEffect(() => {
    if (provider !== 'imgw') {
      setShowImgwGrsVideo(false);
    }
  }, [provider]);

  // Smooth animation loop respecting prefers-reduced-motion
  useEffect(() => {
    if (!isPlaying) return;
    const reduced = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
    if (reduced) return;

    let rafId = 0;
    let lastTs = performance.now();

    const tick = (now: number) => {
      const dt = (now - lastTs) / 1000;
      lastTs = now;
      setOffsetMinutes((prev) => {
        const next = prev + dt * 16; // ~7.5 seconds for full -30..+90 sweep
        return next > TIME_MAX ? TIME_MIN : next;
      });
      rafId = requestAnimationFrame(tick);
    };

    rafId = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(rafId);
  }, [isPlaying]);

  const drawRadar = useCallback(() => {
    const canvas = canvasRef.current;
    const container = containerRef.current;
    if (!canvas || !container) return;

    const rect = container.getBoundingClientRect();
    if (rect.width === 0 || rect.height === 0) return;

    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    const width = Math.floor(rect.width);
    const height = Math.floor(rect.height);

    if (canvas.width !== width * dpr || canvas.height !== height * dpr) {
      canvas.width = width * dpr;
      canvas.height = height * dpr;
    }

    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    ctx.save();
    ctx.scale(dpr, dpr);

    const cx = width / 2;
    const cy = height / 2;
    const scale = (Math.min(width, height) / 2) * zoom;

    const toScreen = (nx: number, ny: number): [number, number] => [
      cx + nx * scale,
      cy + ny * scale,
    ];

    // 1. Base automotive map canvas + Real CartoDB & Live RainViewer / OWM tiles
    ctx.fillStyle = isDark ? '#0D131E' : '#EAF0F7';
    ctx.fillRect(0, 0, width, height);

    const tileResult = drawLiveMapAndRadarTiles(
      ctx,
      width,
      height,
      city.coordinates.lat,
      city.coordinates.lng,
      zoom,
      isDark,
      provider,
      rainViewerManifest,
      offsetMinutes,
      openWeatherConfigured,
      () => setTileTick((t) => (t + 1) % 10000),
      imgwManifest
    );

    // Subtle coordinate grid & vector fallback when offline or basemap still loading
    if (!tileResult.drewBasemap) {
      ctx.strokeStyle = isDark ? 'rgba(148, 163, 184, 0.06)' : 'rgba(15, 23, 42, 0.05)';
      ctx.lineWidth = 1;
      const gridStep = Math.max(36, scale * 0.35);
      for (let x = cx % gridStep; x < width; x += gridStep) {
        ctx.beginPath();
        ctx.moveTo(x, 0);
        ctx.lineTo(x, height);
        ctx.stroke();
      }
      for (let y = cy % gridStep; y < height; y += gridStep) {
        ctx.beginPath();
        ctx.moveTo(0, y);
        ctx.lineTo(width, y);
        ctx.stroke();
      }

      if (city.waterPolygon && city.waterPolygon.length > 2) {
        ctx.beginPath();
        city.waterPolygon.forEach(([wx, wy], i) => {
          const [sx, sy] = toScreen(wx, wy);
          if (i === 0) ctx.moveTo(sx, sy);
          else ctx.lineTo(sx, sy);
        });
        ctx.closePath();
        ctx.fillStyle = isDark ? '#122033' : '#D3E3F5';
        ctx.fill();
        ctx.strokeStyle = isDark ? 'rgba(96, 165, 250, 0.16)' : 'rgba(37, 99, 235, 0.18)';
        ctx.lineWidth = 1.2;
        ctx.stroke();
      }

      if (showRoads) {
        for (const road of city.mapRoads) {
          if (road.points.length < 2) continue;
          ctx.beginPath();
          road.points.forEach(([rx, ry], i) => {
            const [sx, sy] = toScreen(rx, ry);
            if (i === 0) ctx.moveTo(sx, sy);
            else ctx.lineTo(sx, sy);
          });
          ctx.strokeStyle = road.isPrimary
            ? isDark
              ? 'rgba(148, 163, 184, 0.34)'
              : 'rgba(71, 85, 105, 0.38)'
            : isDark
            ? 'rgba(148, 163, 184, 0.17)'
            : 'rgba(100, 116, 139, 0.22)';
          ctx.lineWidth = road.isPrimary ? 3 : 1.6;
          ctx.lineCap = 'round';
          ctx.lineJoin = 'round';
          ctx.stroke();

          if (road.label && !compact) {
            const mid = road.points[Math.floor(road.points.length / 2)];
            const [lx, ly] = toScreen(mid[0], mid[1]);
            ctx.font = '600 11px "Plus Jakarta Sans", sans-serif';
            ctx.fillStyle = isDark ? 'rgba(226, 232, 240, 0.72)' : 'rgba(30, 41, 59, 0.75)';
            ctx.fillText(road.label, lx + 8, ly - 6);
          }
        }
      }
    }

    // 4. Concentric Range Rings
    const ringRadii = [0.38, 0.76];
    ringRadii.forEach((r, idx) => {
      const pxR = r * scale;
      ctx.beginPath();
      ctx.arc(cx, cy, pxR, 0, Math.PI * 2);
      ctx.strokeStyle = isDark ? 'rgba(148, 163, 184, 0.24)' : 'rgba(51, 65, 85, 0.22)';
      ctx.setLineDash([4, 6]);
      ctx.lineWidth = 1;
      ctx.stroke();
      ctx.setLineDash([]);

      if (!compact) {
        const kmDist = (idx + 1) * (18 / zoom);
        ctx.font = '500 10px "JetBrains Mono", monospace';
        ctx.fillStyle = isDark ? 'rgba(226, 232, 240, 0.75)' : 'rgba(30, 41, 59, 0.75)';
        ctx.fillText(formatDistance(kmDist, units), cx + 6, cy - pxR + 12);
      }
    });

    // 5. Fallback Animated Doppler Rain Cells (drawn only when live radar tiles aren't loaded)
    if (!tileResult.drewRadar) {
      const hours = offsetMinutes / 60;
      for (const cell of city.radarCells) {
        const cellX = cell.x + cell.vx * hours;
        const cellY = cell.y + cell.vy * hours;
        const [sx, sy] = toScreen(cellX, cellY);
        const rx = cell.radiusX * scale;
        const ry = cell.radiusY * scale;

        ctx.save();
        ctx.translate(sx, sy);
        ctx.rotate(cell.rotation);
        ctx.scale(1, ry / rx);
        const grad = ctx.createRadialGradient(0, 0, rx * 0.05, 0, 0, rx);

        if (cell.intensity >= 0.85) {
          grad.addColorStop(0, 'rgba(249, 115, 22, 0.78)');
          grad.addColorStop(0.26, 'rgba(250, 204, 21, 0.68)');
          grad.addColorStop(0.55, 'rgba(37, 99, 235, 0.58)');
          grad.addColorStop(0.82, 'rgba(56, 189, 248, 0.34)');
          grad.addColorStop(1, 'rgba(56, 189, 248, 0)');
        } else if (cell.intensity >= 0.6) {
          grad.addColorStop(0, 'rgba(37, 99, 235, 0.72)');
          grad.addColorStop(0.45, 'rgba(59, 130, 246, 0.52)');
          grad.addColorStop(0.78, 'rgba(56, 189, 248, 0.30)');
          grad.addColorStop(1, 'rgba(56, 189, 248, 0)');
        } else {
          grad.addColorStop(0, 'rgba(56, 189, 248, 0.54)');
          grad.addColorStop(0.58, 'rgba(56, 189, 248, 0.28)');
          grad.addColorStop(1, 'rgba(56, 189, 248, 0)');
        }

        ctx.fillStyle = grad;
        ctx.beginPath();
        ctx.arc(0, 0, rx, 0, Math.PI * 2);
        ctx.fill();
        ctx.restore();
      }
    }

    // 6. Optional Wind Vectors
    if (showWind && !compact) {
      const windRad = ((city.current.windDeg - 90) * Math.PI) / 180;
      const dx = Math.cos(windRad) * 14;
      const dy = Math.sin(windRad) * 14;
      const offsets = [-0.62, -0.22, 0.22, 0.62];

      ctx.strokeStyle = isDark ? 'rgba(226, 232, 240, 0.30)' : 'rgba(30, 41, 59, 0.26)';
      ctx.lineWidth = 1.5;
      ctx.lineCap = 'round';

      for (const gx of offsets) {
        for (const gy of offsets) {
          if (Math.hypot(gx, gy) < 0.28) continue;
          const [ax, ay] = toScreen(gx, gy);
          ctx.beginPath();
          ctx.moveTo(ax - dx * 0.5, ay - dy * 0.5);
          ctx.lineTo(ax + dx * 0.5, ay + dy * 0.5);
          ctx.stroke();

          // Arrowhead
          const headAngle = Math.atan2(dy, dx);
          const tipX = ax + dx * 0.5;
          const tipY = ay + dy * 0.5;
          ctx.beginPath();
          ctx.moveTo(tipX, tipY);
          ctx.lineTo(
            tipX - Math.cos(headAngle - 0.55) * 5,
            tipY - Math.sin(headAngle - 0.55) * 5
          );
          ctx.moveTo(tipX, tipY);
          ctx.lineTo(
            tipX - Math.cos(headAngle + 0.55) * 5,
            tipY - Math.sin(headAngle + 0.55) * 5
          );
          ctx.stroke();
        }
      }
    }

    // 7. Driver GPS Heading Marker & Directional Driving Cone at (0, 0)
    const activeBearingRad = showHeadingCone ? (headingDeg * Math.PI) / 180 : 0;
    ctx.save();
    ctx.translate(cx, cy);
    ctx.rotate(activeBearingRad);

    if (showHeadingCone) {
      const coneLen = Math.min(scale * 0.62, 110);
      const coneGrad = ctx.createRadialGradient(0, 0, 6, 0, -coneLen * 0.5, coneLen);
      coneGrad.addColorStop(0, 'rgba(56, 189, 248, 0.36)');
      coneGrad.addColorStop(0.65, 'rgba(59, 130, 246, 0.16)');
      coneGrad.addColorStop(1, 'rgba(59, 130, 246, 0)');
      ctx.fillStyle = coneGrad;
      ctx.beginPath();
      ctx.moveTo(0, 0);
      ctx.arc(0, 0, coneLen, -Math.PI * 0.68, -Math.PI * 0.32);
      ctx.closePath();
      ctx.fill();
    }

    // Navigation chevron disc
    ctx.beginPath();
    ctx.arc(0, 0, 13, 0, Math.PI * 2);
    ctx.fillStyle = isDark ? '#0B0E14' : '#FFFFFF';
    ctx.fill();
    ctx.lineWidth = 2.5;
    ctx.strokeStyle = '#3B82F6';
    ctx.stroke();

    // Inner blue arrow pointing along heading
    ctx.beginPath();
    ctx.moveTo(0, -6.5);
    ctx.lineTo(5, 5);
    ctx.lineTo(0, 2.5);
    ctx.lineTo(-5, 5);
    ctx.closePath();
    ctx.fillStyle = '#3B82F6';
    ctx.fill();
    ctx.restore();

    // City name below the marker, which hides the basemap's own label
    ctx.font = '600 13px "Plus Jakarta Sans", sans-serif';
    ctx.textAlign = 'center';
    ctx.textBaseline = 'top';
    ctx.lineJoin = 'round';
    ctx.lineWidth = 4;
    ctx.strokeStyle = isDark ? 'rgba(11, 14, 20, 0.85)' : 'rgba(255, 255, 255, 0.9)';
    ctx.strokeText(city.name, cx, cy + 19, width - 24);
    ctx.fillStyle = isDark ? '#FFFFFF' : '#0F172A';
    ctx.fillText(city.name, cx, cy + 19, width - 24);

    // 8. User Tap Inspection Probe
    if (probe && !compact) {
      const [px, py] = toScreen(probe.nx, probe.ny);
      ctx.beginPath();
      ctx.arc(px, py, 10, 0, Math.PI * 2);
      ctx.strokeStyle = '#F59E0B';
      ctx.lineWidth = 2;
      ctx.stroke();

      ctx.beginPath();
      ctx.arc(px, py, 3, 0, Math.PI * 2);
      ctx.fillStyle = '#F59E0B';
      ctx.fill();
    }

    ctx.restore();
  }, [
    city,
    isDark,
    offsetMinutes,
    zoom,
    showWind,
    showRoads,
    showHeadingCone,
    headingDeg,
    compact,
    probe,
    units,
    provider,
    rainViewerManifest,
    imgwManifest,
    openWeatherConfigured,
    tileTick,
  ]);

  const drawRadarRef = useRef(drawRadar);
  drawRadarRef.current = drawRadar;

  useEffect(() => {
    drawRadar();
  }, [drawRadar]);

  useEffect(() => {
    const container = containerRef.current;
    if (!container) return;
    let rafId = 0;
    const ro = new ResizeObserver(() => {
      cancelAnimationFrame(rafId);
      rafId = requestAnimationFrame(() => {
        drawRadarRef.current();
      });
    });
    ro.observe(container);
    return () => {
      cancelAnimationFrame(rafId);
      ro.disconnect();
    };
  }, []);

  const handleCanvasClick = (e: React.MouseEvent<HTMLCanvasElement>) => {
    if (compact) {
      onExpand?.();
      return;
    }
    const canvas = canvasRef.current;
    if (!canvas) return;
    const rect = canvas.getBoundingClientRect();
    const clickX = e.clientX - rect.left;
    const clickY = e.clientY - rect.top;
    const cx = rect.width / 2;
    const cy = rect.height / 2;
    const scale = (Math.min(rect.width, rect.height) / 2) * zoom;
    const nx = (clickX - cx) / scale;
    const ny = (clickY - cy) / scale;
    setProbe({ nx, ny });
  };

  const roundedOffset = Math.round(offsetMinutes);
  const offsetText =
    roundedOffset === 0
      ? tr('Now', 'Teraz')
      : roundedOffset > 0
      ? `+${roundedOffset} min`
      : `${roundedOffset} min`;

  const vehicleRate = sampleRainAtPoint(city, 0, 0, roundedOffset);
  const probeRate = probe ? sampleRainAtPoint(city, probe.nx, probe.ny, roundedOffset) : null;
  const compassDirs = ['N', 'NE', 'E', 'SE', 'S', 'SW', 'W', 'NW'] as const;
  const compassLabel = compassDirs[Math.round((((headingDeg % 360) + 360) % 360) / 45) % 8];
  const nextRainPt = city.nowcast60m.find((pt) => pt.mmPerHour >= 0.3);
  const aheadStatus =
    vehicleRate >= 0.3 || city.current.rainRateMmH >= 0.3
      ? tr('Rain ahead', 'Opady na trasie')
      : nextRainPt
      ? tr(`Rain in ~${nextRainPt.minuteOffset}m`, `Deszcz za ~${nextRainPt.minuteOffset}m`)
      : tr('Dry ahead', 'Sucho przed Tobą');

  const stepFrame = (deltaMin: number) => {
    setIsPlaying(false);
    setOffsetMinutes((prev) => {
      const next = Math.round(prev + deltaMin);
      if (next < TIME_MIN) return TIME_MAX;
      if (next > TIME_MAX) return TIME_MIN;
      return next;
    });
  };

  const grsFrames = imgwManifest?.grsFrames ?? [];
  const hasImgwGrs = provider === 'imgw' && grsFrames.length > 0;
  const activeGrsFrame = (() => {
    if (!hasImgwGrs) return null;
    const progress = Math.max(0, Math.min(1, (offsetMinutes - TIME_MIN) / (TIME_MAX - TIME_MIN)));
    const idx = Math.min(grsFrames.length - 1, Math.floor(progress * grsFrames.length));
    return grsFrames[idx] ?? grsFrames[grsFrames.length - 1];
  })();

  const grsScaleClass =
    zoom >= 1.7
      ? 'scale-150'
      : zoom >= 1.35
      ? 'scale-125'
      : zoom >= 1.15
      ? 'scale-110'
      : 'scale-100';

  return (
    <div
      className={`bg-white dark:bg-[#151A23] rounded-[28px] border border-slate-200/80 dark:border-white/[0.06] overflow-hidden flex flex-col ${
        compact ? 'h-full min-h-[280px]' : 'h-full min-h-[540px]'
      }`}
    >
      {/* Top Bar */}
      <div className="px-6 py-4 flex flex-wrap items-center justify-between gap-x-4 gap-y-2 border-b border-slate-100 dark:border-white/[0.06]">
        <div className="contents sm:block sm:min-w-0 sm:flex-1">
          <h3
            className={`min-w-0 ${compact ? 'flex-1' : 'w-full'} font-display text-lg font-semibold text-slate-900 dark:text-white truncate`}
          >
            <span className="sm:hidden">Radar</span>
            <span className="hidden sm:inline">{tr('Rain Radar', 'Radar opadów')}</span> · {city.name}
          </h3>
          <div className={`${compact ? 'order-last' : ''} w-full sm:mt-0.5 flex flex-wrap items-center gap-x-2 gap-y-0.5 text-xs text-slate-500 dark:text-slate-400 tabular-nums`}>
            <span className="font-mono font-medium text-blue-600 dark:text-sky-400">
              {showImgwGrsVideo && activeGrsFrame ? activeGrsFrame.label : offsetText}
            </span>
            <span aria-hidden="true">·</span>
            <span>
              {provider === 'imgw'
                ? showImgwGrsVideo
                  ? tr('IMGW-PIB · RainGRS 10m', 'IMGW-PIB · RainGRS 10m')
                  : tr('IMGW-PIB · INCA / RainGRS', 'IMGW-PIB · INCA / RainGRS')
                : provider === 'open-meteo' || provider === 'google-weather'
                ? tr('RainViewer Live Radar', 'Radar na żywo RainViewer')
                : openWeatherConfigured
                ? tr('OpenWeatherMap Radar', 'Radar OpenWeatherMap')
                : tr('Radar Layer', 'Warstwa radaru')}
            </span>
            <span aria-hidden="true">·</span>
            <span>{tr('At vehicle:', 'Przy aucie:')} {formatRainRate(vehicleRate, units)}</span>
            {showHeadingCone && (
              <>
                <span aria-hidden="true">·</span>
                <span className="font-medium text-sky-600 dark:text-sky-400">
                  {tr('Heading', 'Kurs')} {compassLabel} · {aheadStatus}
                </span>
              </>
            )}
          </div>
        </div>

        <div className={`flex flex-wrap items-center gap-2 ${compact ? 'shrink-0' : ''}`}>
          {compact && onExpand ? (
            <button
              type="button"
              onClick={onExpand}
              className="min-h-[44px] px-3.5 py-2 rounded-[14px] bg-slate-100 dark:bg-white/[0.07] hover:bg-blue-50 dark:hover:bg-blue-500/20 text-slate-800 dark:text-slate-100 text-xs font-medium inline-flex items-center gap-1.5 transition-colors whitespace-nowrap shrink-0 cursor-pointer"
            >
              <Maximize2 className="w-3.5 h-3.5" />
              <span>{tr('Full Map', 'Pełna mapa')}</span>
            </button>
          ) : (
            <>
              <button
                type="button"
                onClick={() => setShowHeadingCone((v) => !v)}
                aria-pressed={showHeadingCone}
                className={`min-h-[44px] px-3.5 py-2 rounded-[14px] text-xs font-medium inline-flex items-center gap-1.5 transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                  showHeadingCone
                    ? 'bg-blue-600 text-white'
                    : 'bg-slate-100 dark:bg-white/[0.07] text-slate-700 dark:text-slate-300'
                }`}
              >
                <Compass className="w-4 h-4" />
                <span>{tr('Heading', 'Kurs')}</span>
              </button>
              {hasImgwGrs && (
                <button
                  type="button"
                  onClick={() => setShowImgwGrsVideo((v) => !v)}
                  aria-pressed={showImgwGrsVideo}
                  className={`min-h-[44px] px-3.5 py-2 rounded-[14px] text-xs font-medium inline-flex items-center gap-1.5 transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                    showImgwGrsVideo
                      ? 'bg-blue-600 text-white'
                      : 'bg-slate-100 dark:bg-white/[0.07] text-slate-700 dark:text-slate-300'
                  }`}
                >
                  <Layers className="w-4 h-4" />
                  <span>RainGRS 10m</span>
                </button>
              )}
              <button
                type="button"
                onClick={() => setShowRoads((v) => !v)}
                aria-pressed={showRoads}
                className={`min-h-[44px] px-3.5 py-2 rounded-[14px] text-xs font-medium inline-flex items-center gap-1.5 transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                  showRoads
                    ? 'bg-blue-600 text-white'
                    : 'bg-slate-100 dark:bg-white/[0.07] text-slate-700 dark:text-slate-300'
                }`}
              >
                <Route className="w-4 h-4" />
                <span>{tr('Routes', 'Trasy')}</span>
              </button>
              <button
                type="button"
                onClick={() => setShowWind((v) => !v)}
                aria-pressed={showWind}
                className={`min-h-[44px] px-3.5 py-2 rounded-[14px] text-xs font-medium inline-flex items-center gap-1.5 transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                  showWind
                    ? 'bg-blue-600 text-white'
                    : 'bg-slate-100 dark:bg-white/[0.07] text-slate-700 dark:text-slate-300'
                }`}
              >
                <Wind className="w-4 h-4" />
                <span>{tr('Wind', 'Wiatr')}</span>
              </button>
            </>
          )}
        </div>
      </div>

      {/* Interactive Radar Viewport */}
      <div ref={containerRef} className="relative flex-1 min-h-[210px] w-full overflow-hidden select-none">
        <canvas
          ref={canvasRef}
          onClick={handleCanvasClick}
          className={`absolute inset-0 w-full h-full block ${compact ? 'cursor-pointer' : 'cursor-crosshair'} ${
            showImgwGrsVideo && activeGrsFrame ? 'opacity-0 pointer-events-none' : 'opacity-100'
          }`}
        />

        {showImgwGrsVideo && activeGrsFrame && (
          <div className="absolute inset-0 bg-[#0B111C] flex items-center justify-center overflow-hidden">
            <img
              src={`/api/radar/imgw-grs/${encodeURIComponent(activeGrsFrame.key)}`}
              alt={`IMGW-PIB RainGRS 10m ${activeGrsFrame.label}`}
              className={`max-h-full max-w-full object-contain transition-transform duration-200 ${grsScaleClass}`}
            />
            <div className="absolute left-4 top-4 px-3 py-1.5 rounded-[12px] bg-[#0F1520]/85 backdrop-blur-md border border-white/10 text-xs font-medium text-slate-100 tabular-nums">
              IMGW-PIB · RainGRS 10m · {activeGrsFrame.label}
            </div>
          </div>
        )}

        {/* Floating Zoom Controls (Full mode only) */}
        {!compact && (
          <div className="absolute right-4 top-4 flex flex-col gap-2">
            <button
              type="button"
              onClick={() => setZoom((z) => Math.min(2, Number((z + 0.35).toFixed(2))))}
              aria-label="Zoom in radar"
              className="w-12 h-12 rounded-[16px] bg-white/90 dark:bg-[#151A23]/90 backdrop-blur-md border border-slate-200 dark:border-white/10 flex items-center justify-center text-slate-800 dark:text-white hover:bg-white dark:hover:bg-[#1F2735] transition-colors cursor-pointer"
            >
              <Plus className="w-5 h-5" />
            </button>
            <button
              type="button"
              onClick={() => setZoom((z) => Math.max(0.85, Number((z - 0.35).toFixed(2))))}
              aria-label="Zoom out radar"
              className="w-12 h-12 rounded-[16px] bg-white/90 dark:bg-[#151A23]/90 backdrop-blur-md border border-slate-200 dark:border-white/10 flex items-center justify-center text-slate-800 dark:text-white hover:bg-white dark:hover:bg-[#1F2735] transition-colors cursor-pointer"
            >
              <Minus className="w-5 h-5" />
            </button>
            <button
              type="button"
              onClick={() => {
                setZoom(1);
                setProbe(null);
              }}
              aria-label="Recenter on vehicle"
              className="w-12 h-12 rounded-[16px] bg-white/90 dark:bg-[#151A23]/90 backdrop-blur-md border border-slate-200 dark:border-white/10 flex items-center justify-center text-blue-600 dark:text-sky-400 hover:bg-white dark:hover:bg-[#1F2735] transition-colors cursor-pointer"
            >
              <LocateFixed className="w-5 h-5" />
            </button>
          </div>
        )}

        {/* Probe Readout Overlay (when user taps map in full mode) */}
        {!compact && probe && probeRate !== null && (
          <div className="absolute left-4 top-4 px-4 py-3 rounded-[18px] bg-white/92 dark:bg-[#151A23]/92 backdrop-blur-md border border-slate-200 dark:border-white/10">
            <div className="text-xs text-slate-500 dark:text-slate-400">
              {tr('Selected Point', 'Wybrany punkt')} · {offsetText}
            </div>
            <div className="mt-0.5 flex items-baseline gap-2">
              <span className="font-display text-lg font-semibold text-slate-900 dark:text-white tabular-nums">
                {formatRainRate(probeRate, units)}
              </span>
              <span className="text-xs font-medium text-amber-600 dark:text-amber-400">
                {translateIntensity(classifyRainIntensity(probeRate))}
              </span>
            </div>
          </div>
        )}

        {/* Intensity Scale Legend */}
        <div className="absolute left-4 bottom-3 px-3 py-1.5 rounded-[12px] bg-white/88 dark:bg-[#0D131E]/85 backdrop-blur-md border border-slate-200/70 dark:border-white/[0.08] flex items-center gap-3 text-[11px] font-medium text-slate-700 dark:text-slate-200">
          <span>{tr('Light', 'Lekki')}</span>
          <div
            className="w-24 h-2 rounded-full"
            style={{
              background:
                'linear-gradient(90deg, rgba(56,189,248,0.85) 0%, rgba(37,99,235,0.95) 45%, rgba(250,204,21,0.95) 78%, rgba(249,115,22,1) 100%)',
            }}
          />
          <span>{tr('Heavy', 'Silny')}</span>
        </div>
      </div>

      {/* Bottom Timeline Scrubber & Playback Bar */}
      <div className="px-5 py-3.5 border-t border-slate-100 dark:border-white/[0.06] flex flex-wrap items-center gap-3">
        <div className="flex items-center gap-1.5 shrink-0">
          <button
            type="button"
            onClick={() => stepFrame(-10)}
            aria-label={tr('Previous radar frame (-10m)', 'Poprzednia klatka radaru (-10m)')}
            title="-10 min"
            className="w-10 h-10 rounded-[14px] bg-slate-100 dark:bg-white/[0.07] hover:bg-slate-200 dark:hover:bg-white/[0.14] text-slate-700 dark:text-slate-200 flex items-center justify-center transition-colors cursor-pointer"
          >
            <ChevronLeft className="w-4 h-4" />
          </button>
          <button
            type="button"
            onClick={() => setIsPlaying((p) => !p)}
            aria-label={isPlaying ? tr('Pause radar animation', 'Wstrzymaj animację radaru') : tr('Play radar animation', 'Odtwórz animację radaru')}
            className="w-12 h-12 rounded-[16px] bg-blue-600 hover:bg-blue-500 text-white flex items-center justify-center transition-colors shrink-0 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-500 cursor-pointer"
          >
            {isPlaying ? <Pause className="w-5 h-5" /> : <Play className="w-5 h-5 ml-0.5" />}
          </button>
          <button
            type="button"
            onClick={() => stepFrame(10)}
            aria-label={tr('Next radar frame (+10m)', 'Następna klatka radaru (+10m)')}
            title="+10 min"
            className="w-10 h-10 rounded-[14px] bg-slate-100 dark:bg-white/[0.07] hover:bg-slate-200 dark:hover:bg-white/[0.14] text-slate-700 dark:text-slate-200 flex items-center justify-center transition-colors cursor-pointer"
          >
            <ChevronRight className="w-4 h-4" />
          </button>
        </div>

        <div className="flex-1 min-w-[180px] flex flex-col gap-1.5">
          <input
            type="range"
            min={TIME_MIN}
            max={TIME_MAX}
            step={1}
            value={roundedOffset}
            onChange={(e) => {
              setIsPlaying(false);
              setOffsetMinutes(Number(e.target.value));
            }}
            aria-label={tr('Radar forecast timeline in minutes', 'Oś czasu prognozy radaru w minutach')}
            className="w-full h-2 accent-blue-600 dark:accent-sky-400 cursor-pointer"
          />
          <div className="flex items-center justify-between text-[11px] font-mono text-slate-500 dark:text-slate-400 tabular-nums">
            <span>-30m</span>
            <span>{tr('Now', 'Teraz')}</span>
            <span>+30m</span>
            <span>+60m</span>
            <span>+90m</span>
          </div>
        </div>

        {!compact && (
          <div className="flex items-center gap-1.5 shrink-0">
            {[0, 30, 60].map((mark) => (
              <button
                key={mark}
                type="button"
                onClick={() => {
                  setIsPlaying(false);
                  setOffsetMinutes(mark);
                }}
                className={`min-h-[40px] px-3 py-1.5 rounded-[12px] text-xs font-mono font-medium transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                  Math.abs(roundedOffset - mark) <= 3
                    ? 'bg-blue-600 text-white'
                    : 'bg-slate-100 dark:bg-white/[0.07] text-slate-700 dark:text-slate-200 hover:bg-slate-200 dark:hover:bg-white/[0.12]'
                }`}
              >
                {mark === 0 ? tr('Now', 'Teraz') : `+${mark}m`}
              </button>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
