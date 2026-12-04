import { useEffect, useRef, useState } from 'react';
import {
  ArrowLeft,
  Calendar,
  MapPin,
  Thermometer,
  Navigation,
  Music,
  Phone,
  Mic,
  LayoutGrid,
  Columns2,
  Maximize2,
} from 'lucide-react';
import type { UnitSystem, WeatherCityData, WeatherCondition } from '../types/weather';
import {
  formatDistance,
  formatRainAmount,
  formatRainRate,
  formatSpeed,
  formatTemp,
  formatTempValue,
} from '../data/weatherData';

interface AndroidAutoPreviewViewProps {
  cities: WeatherCityData[];
  activeCity: WeatherCityData;
  units: UnitSystem;
  onSelectCity: (cityId: string) => void;
  onToggleUnits: () => void;
}

type AAScreen = 'canvas' | 'forecast' | 'locations';
type AACanvasMode = 'oneui' | 'radar';
type AALayoutMode = 'fullscreen' | 'coolwalk-split';

function drawRoundRect(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  w: number,
  h: number,
  r: number
) {
  const rad = Math.min(r, w / 2, h / 2);
  ctx.beginPath();
  ctx.moveTo(x + rad, y);
  ctx.arcTo(x + w, y, x + w, y + h, rad);
  ctx.arcTo(x + w, y + h, x, y + h, rad);
  ctx.arcTo(x, y + h, x, y, rad);
  ctx.arcTo(x, y, x + w, y, rad);
  ctx.closePath();
}

function drawWeatherGlyph(
  ctx: CanvasRenderingContext2D,
  cx: number,
  cy: number,
  size: number,
  condition: WeatherCondition
) {
  const r = size * 0.5;

  if (condition === 'clear' || condition === 'partly-cloudy') {
    const sunX = condition === 'clear' ? cx : cx + r * 0.34;
    const sunY = condition === 'clear' ? cy : cy - r * 0.28;
    const sunR = condition === 'clear' ? r * 0.55 : r * 0.36;
    const sunGrad = ctx.createLinearGradient(sunX - sunR, sunY - sunR, sunX + sunR, sunY + sunR);
    sunGrad.addColorStop(0, '#FFE169');
    sunGrad.addColorStop(1, '#F59E0B');
    ctx.fillStyle = sunGrad;
    ctx.beginPath();
    ctx.arc(sunX, sunY, sunR, 0, Math.PI * 2);
    ctx.fill();
    if (condition === 'clear') return;
  }

  const isDarkCloud = condition === 'thunderstorm' || condition === 'heavy-rain';
  const cloudGrad = ctx.createLinearGradient(cx, cy - r * 0.5, cx, cy + r * 0.35);
  cloudGrad.addColorStop(0, isDarkCloud ? '#CBD5E1' : '#FFFFFF');
  cloudGrad.addColorStop(1, isDarkCloud ? '#64748B' : '#CBD5E1');
  ctx.fillStyle = cloudGrad;

  ctx.beginPath();
  ctx.arc(cx - r * 0.32, cy + r * 0.02, r * 0.32, 0, Math.PI * 2);
  ctx.arc(cx + r * 0.04, cy - r * 0.14, r * 0.42, 0, Math.PI * 2);
  ctx.arc(cx + r * 0.4, cy + r * 0.04, r * 0.3, 0, Math.PI * 2);
  ctx.fill();
  drawRoundRect(ctx, cx - r * 0.6, cy - r * 0.02, r * 1.26, r * 0.36, r * 0.2);
  ctx.fill();

  if (
    condition === 'drizzle' ||
    condition === 'rain' ||
    condition === 'heavy-rain' ||
    condition === 'thunderstorm'
  ) {
    ctx.strokeStyle = '#38BDF8';
    ctx.lineWidth = Math.max(2, size * 0.068);
    ctx.lineCap = 'round';
    [-0.34, 0, 0.34].forEach((ox, idx) => {
      if (condition === 'thunderstorm' && idx === 1) return;
      const dx = cx + ox * r;
      const dy = cy + r * 0.46;
      ctx.beginPath();
      ctx.moveTo(dx, dy);
      ctx.lineTo(dx - r * 0.14, dy + r * 0.34);
      ctx.stroke();
    });
  }

  if (condition === 'thunderstorm') {
    ctx.fillStyle = '#FBBF24';
    ctx.beginPath();
    ctx.moveTo(cx + r * 0.06, cy + r * 0.26);
    ctx.lineTo(cx - r * 0.16, cy + r * 0.6);
    ctx.lineTo(cx + r * 0.02, cy + r * 0.6);
    ctx.lineTo(cx - r * 0.1, cy + r * 0.92);
    ctx.lineTo(cx + r * 0.22, cy + r * 0.5);
    ctx.lineTo(cx + r * 0.04, cy + r * 0.5);
    ctx.closePath();
    ctx.fill();
  }
}

export function AndroidAutoPreviewView({
  cities,
  activeCity,
  units,
  onSelectCity,
  onToggleUnits,
}: AndroidAutoPreviewViewProps) {
  const [aaScreen, setAaScreen] = useState<AAScreen>('canvas');
  const [canvasMode, setCanvasMode] = useState<AACanvasMode>('oneui');
  const [layoutMode, setLayoutMode] = useState<AALayoutMode>('coolwalk-split');

  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const containerRef = useRef<HTMLDivElement | null>(null);
  const tickRef = useRef<number>(0);

  // Live animation loop mirroring OneUiCarSurfaceRenderer.kt
  useEffect(() => {
    if (aaScreen !== 'canvas') return;

    let rafId = 0;
    let lastTs = performance.now();

    const render = (now: number) => {
      const dt = (now - lastTs) / 1000;
      lastTs = now;
      tickRef.current = (tickRef.current + dt * 0.7) % 1000;

      const canvas = canvasRef.current;
      const container = containerRef.current;
      if (canvas && container) {
        const rect = container.getBoundingClientRect();
        if (rect.width > 40 && rect.height > 40) {
          const dpr = Math.min(window.devicePixelRatio || 1, 2);
          const w = Math.floor(rect.width);
          const h = Math.floor(rect.height);
          if (canvas.width !== w * dpr || canvas.height !== h * dpr) {
            canvas.width = w * dpr;
            canvas.height = h * dpr;
          }
          const ctx = canvas.getContext('2d');
          if (ctx) {
            ctx.save();
            ctx.scale(dpr, dpr);
            if (canvasMode === 'oneui') {
              drawOneUiBento(ctx, w, h, activeCity, units, tickRef.current);
            } else {
              drawRadarCanvas(ctx, w, h, activeCity, units, tickRef.current);
            }
            ctx.restore();
          }
        }
      }
      rafId = requestAnimationFrame(render);
    };

    rafId = requestAnimationFrame(render);
    return () => cancelAnimationFrame(rafId);
  }, [aaScreen, canvasMode, activeCity, units, layoutMode]);

  const templateStatus =
    aaScreen === 'canvas'
      ? canvasMode === 'oneui'
        ? 'NavigationTemplate · Full-Screen One UI Bento Canvas'
        : 'NavigationTemplate · Live Doppler Radar Canvas'
      : aaScreen === 'forecast'
      ? 'ListTemplate · 7-Day Rain Outlook'
      : 'ListTemplate · Routes & Cities';

  return (
    <div className="flex flex-col gap-5">
      {/* Top Simulator Controls Bar */}
      <section className="bg-white dark:bg-[#151A23] rounded-[24px] px-5 py-4 border border-slate-200/80 dark:border-white/[0.06] flex flex-wrap items-center justify-between gap-4">
        <div>
          <h2 className="font-display text-xl font-semibold text-slate-900 dark:text-white">
            Android Auto Car Screen Preview
          </h2>
          <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5">
            Live simulation of the native APK&apos;s <span className="font-mono">{templateStatus}</span>
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <div className="flex items-center gap-1 p-1 rounded-[14px] bg-slate-100 dark:bg-white/[0.06]">
            <button
              type="button"
              onClick={() => setLayoutMode('coolwalk-split')}
              className={`min-h-[38px] px-3 py-1.5 rounded-[10px] text-xs font-semibold inline-flex items-center gap-1.5 transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                layoutMode === 'coolwalk-split'
                  ? 'bg-blue-600 text-white'
                  : 'text-slate-600 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white'
              }`}
            >
              <Columns2 className="w-3.5 h-3.5" />
              <span>Coolwalk Split</span>
            </button>
            <button
              type="button"
              onClick={() => setLayoutMode('fullscreen')}
              className={`min-h-[38px] px-3 py-1.5 rounded-[10px] text-xs font-semibold inline-flex items-center gap-1.5 transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                layoutMode === 'fullscreen'
                  ? 'bg-blue-600 text-white'
                  : 'text-slate-600 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white'
              }`}
            >
              <Maximize2 className="w-3.5 h-3.5" />
              <span>Full Car Screen</span>
            </button>
          </div>
        </div>
      </section>

      {/* Realistic Android Auto Widescreen Head-Unit Simulator Frame */}
      <div className="w-full rounded-[32px] bg-[#04060A] p-3 sm:p-4 border border-slate-800/90 shadow-2xl">
        <div className="w-full h-[520px] sm:h-[560px] rounded-[24px] bg-[#080B10] overflow-hidden flex">
          {/* Authentic Android Auto Left Taskbar Dock */}
          <div className="w-[62px] shrink-0 bg-[#07090E] border-r border-white/[0.06] py-4 flex flex-col items-center justify-between select-none">
            <div className="flex flex-col items-center gap-1">
              <span className="font-display text-xs font-semibold text-white/90 tabular-nums">
                11:37
              </span>
              <span className="text-[10px] text-slate-400">5G</span>
            </div>

            <div className="flex flex-col items-center gap-3">
              <div className="w-10 h-10 rounded-full bg-sky-500/20 text-sky-400 flex items-center justify-center">
                <Navigation className="w-4 h-4" />
              </div>
              <div className="w-10 h-10 rounded-full bg-emerald-500/20 text-emerald-400 flex items-center justify-center">
                <Music className="w-4 h-4" />
              </div>
              <div className="w-10 h-10 rounded-full bg-green-500/20 text-green-400 flex items-center justify-center">
                <Phone className="w-4 h-4" />
              </div>
              {/* Active One UI Weather App Icon */}
              <button
                type="button"
                onClick={() => setAaScreen('canvas')}
                title="One UI Weather"
                className="w-11 h-11 rounded-[14px] bg-gradient-to-br from-[#1E63B8] to-[#0E2448] ring-2 ring-sky-400 flex items-center justify-center shadow-md cursor-pointer"
              >
                <img
                  src="./icon.svg"
                  alt="One UI Weather"
                  className="w-8 h-8 rounded-lg"
                />
              </button>
            </div>

            <div className="flex flex-col items-center gap-3 text-slate-400">
              <Mic className="w-4 h-4" />
              <LayoutGrid className="w-4 h-4" />
            </div>
          </div>

          {/* Primary Android Auto App Viewport + Optional Coolwalk Map Side Card */}
          <div className="flex-1 min-w-0 p-2.5 flex gap-2.5 bg-[#05070B]">
            {/* Main One UI Weather Android Auto Surface Window */}
            <div
              ref={containerRef}
              className="relative flex-1 min-w-0 h-full rounded-[22px] overflow-hidden bg-[#090C11] border border-white/[0.07]"
            >
              {aaScreen === 'canvas' ? (
                <>
                  <canvas ref={canvasRef} className="w-full h-full block" />

                  {/* Simulated Android Auto Floating 4-Button NavigationTemplate ActionStrip */}
                  <div className="absolute right-3.5 top-3.5 z-20 flex items-center gap-1.5 px-2 py-1.5 rounded-[18px] bg-[#1A202C]/92 backdrop-blur-md border border-white/15 shadow-lg">
                    <button
                      type="button"
                      onClick={() =>
                        setCanvasMode((m) => (m === 'oneui' ? 'radar' : 'oneui'))
                      }
                      className="min-h-[38px] px-3.5 rounded-[13px] bg-white/10 hover:bg-white/20 text-white text-xs font-semibold transition-colors whitespace-nowrap cursor-pointer"
                    >
                      {canvasMode === 'oneui' ? 'Radar' : 'One UI'}
                    </button>
                    <button
                      type="button"
                      onClick={() => setAaScreen('forecast')}
                      title="7-Day Rain Outlook"
                      aria-label="Open 7-Day Rain Outlook"
                      className="w-9 h-9 rounded-[12px] hover:bg-white/15 text-white flex items-center justify-center transition-colors cursor-pointer"
                    >
                      <Calendar className="w-4 h-4" />
                    </button>
                    <button
                      type="button"
                      onClick={() => setAaScreen('locations')}
                      title="Switch City"
                      aria-label="Open Saved Cities"
                      className="w-9 h-9 rounded-[12px] hover:bg-white/15 text-white flex items-center justify-center transition-colors cursor-pointer"
                    >
                      <MapPin className="w-4 h-4" />
                    </button>
                    <button
                      type="button"
                      onClick={onToggleUnits}
                      title="Toggle °C / °F"
                      aria-label="Toggle Temperature Units"
                      className="w-9 h-9 rounded-[12px] hover:bg-white/15 text-white flex items-center justify-center transition-colors cursor-pointer"
                    >
                      <Thermometer className="w-4 h-4" />
                    </button>
                  </div>
                </>
              ) : aaScreen === 'forecast' ? (
                /* Simulated Android Auto ListTemplate: 7-Day Rain Outlook */
                <div className="h-full flex flex-col bg-[#12161F] text-white">
                  <div className="px-5 py-3.5 border-b border-white/[0.08] flex items-center gap-3">
                    <button
                      type="button"
                      onClick={() => setAaScreen('canvas')}
                      className="w-10 h-10 rounded-full hover:bg-white/10 flex items-center justify-center cursor-pointer"
                      aria-label="Back to One UI Weather"
                    >
                      <ArrowLeft className="w-5 h-5" />
                    </button>
                    <span className="font-display text-lg font-semibold">
                      {activeCity.name} · 7-Day Rain Outlook
                    </span>
                  </div>
                  <div className="flex-1 overflow-y-auto divide-y divide-white/[0.06] px-4">
                    {activeCity.daily.slice(0, 6).map((d) => (
                      <div key={d.day} className="py-3.5 px-2 flex items-center justify-between gap-4">
                        <div>
                          <div className="text-sm font-semibold text-white">
                            {d.day} ({d.date}) · {formatTempValue(d.highC, units)}° / {formatTempValue(d.lowC, units)}° · {d.rainChance}% rain
                          </div>
                          <div className="text-xs text-slate-400 mt-0.5">
                            {d.conditionLabel} · {formatRainAmount(d.rainTotalMm, units)} · {d.rainWindow}
                          </div>
                        </div>
                      </div>
                    ))}
                  </div>
                </div>
              ) : (
                /* Simulated Android Auto ListTemplate: Routes & Cities */
                <div className="h-full flex flex-col bg-[#12161F] text-white">
                  <div className="px-5 py-3.5 border-b border-white/[0.08] flex items-center gap-3">
                    <button
                      type="button"
                      onClick={() => setAaScreen('canvas')}
                      className="w-10 h-10 rounded-full hover:bg-white/10 flex items-center justify-center cursor-pointer"
                      aria-label="Back to One UI Weather"
                    >
                      <ArrowLeft className="w-5 h-5" />
                    </button>
                    <span className="font-display text-lg font-semibold">
                      Routes &amp; Cities
                    </span>
                  </div>
                  <div className="flex-1 overflow-y-auto divide-y divide-white/[0.06] px-4">
                    {cities.slice(0, 6).map((c) => {
                      const active = c.id === activeCity.id;
                      return (
                        <button
                          key={c.id}
                          type="button"
                          onClick={() => {
                            onSelectCity(c.id);
                            setAaScreen('canvas');
                          }}
                          className="w-full py-3.5 px-2 text-left hover:bg-white/[0.05] rounded-xl transition-colors cursor-pointer"
                        >
                          <div className="text-sm font-semibold text-white">
                            {c.name} {active ? '(Active)' : ''} · {formatTemp(c.current.tempC, units)}
                          </div>
                          <div className="text-xs text-slate-400 mt-0.5">
                            {c.current.rainSummaryHeadline} · Road {c.current.roadCondition}
                          </div>
                        </button>
                      );
                    })}
                  </div>
                </div>
              )}
            </div>

            {/* Simulated Coolwalk Companion Map Tile on the Right (matches user's car screenshot) */}
            {layoutMode === 'coolwalk-split' && (
              <div className="hidden md:flex w-[27%] shrink-0 h-full rounded-[22px] bg-[#161B24] border border-white/[0.07] relative overflow-hidden flex-col justify-between p-4 select-none">
                <svg
                  className="absolute inset-0 w-full h-full opacity-35"
                  viewBox="0 0 240 480"
                  fill="none"
                  aria-hidden="true"
                >
                  <path d="M40 0 L88 180 L135 480" stroke="#94A3B8" strokeWidth="10" />
                  <path d="M0 160 L240 130" stroke="#64748B" strokeWidth="6" />
                  <path d="M0 320 L240 355" stroke="#64748B" strokeWidth="5" />
                  <path d="M88 180 L240 130" stroke="#EF4444" strokeWidth="8" strokeLinecap="round" />
                </svg>
                <div className="relative z-10 flex items-center justify-between">
                  <span className="text-xs font-semibold text-slate-200">
                    Coolwalk Map Card
                  </span>
                  <span className="font-mono text-xs text-slate-400">
                    {activeCity.routeCorridor.split('·')[0].trim()}
                  </span>
                </div>
                <div className="relative z-10 flex items-end justify-between">
                  <div className="text-xs text-slate-300">
                    <div className="font-display text-lg font-semibold text-white tabular-nums">
                      0 km/h
                    </div>
                    <div className="text-[11px] text-slate-400">Parked preview</div>
                  </div>
                  <div className="w-10 h-10 rounded-full bg-white text-slate-900 font-display text-sm font-bold flex items-center justify-center ring-2 ring-red-500">
                    50
                  </div>
                </div>
              </div>
            )}
          </div>
        </div>
      </div>

      {/* Quick Hint Line */}
      <p className="text-xs text-slate-500 dark:text-slate-400 px-1">
        Tip: Use the floating ActionStrip at the top-right of the simulated car display to switch between the 4-tile One UI Dashboard, Live Doppler Radar, 7-Day Outlook, Cities, and °C/°F—mirroring the exact Android Auto APK behavior.
      </p>
    </div>
  );
}

/** Mirrors OneUiCarSurfaceRenderer.drawOneUiBentoDashboard 1:1 on HTML5 Canvas */
function drawOneUiBento(
  ctx: CanvasRenderingContext2D,
  w: number,
  h: number,
  city: WeatherCityData,
  units: UnitSystem,
  tick: number
) {
  ctx.fillStyle = '#090C11';
  ctx.fillRect(0, 0, w, h);

  // Reserve top-right clearance for the floating ActionStrip overlay
  const topInset = 58;
  const pad = 12;
  const gap = 10;

  const left = pad;
  const right = w - pad;
  const top = topInset;
  const bottom = h - pad;
  const totalW = Math.max(160, right - left);
  const totalH = Math.max(160, bottom - top);
  const corner = Math.min(22, Math.min(totalW, totalH) * 0.08);

  const isWide = totalW >= totalH * 1.05;

  if (isWide) {
    const leftColW = (totalW - gap) * 0.46;
    const topRowH = (totalH - gap) * 0.51;

    drawHero(ctx, left, top, leftColW, topRowH, corner, city, units, tick);
    drawNowcast(ctx, left + leftColW + gap, top, totalW - leftColW - gap, topRowH, corner, city, units);
    drawDrivingGrid(ctx, left, top + topRowH + gap, leftColW, totalH - topRowH - gap, corner, gap * 0.8, city, units);
    drawHourly(ctx, left + leftColW + gap, top + topRowH + gap, totalW - leftColW - gap, totalH - topRowH - gap, corner, city, units);
  } else {
    const h1 = (totalH - gap * 2) * 0.37;
    const h2 = (totalH - gap * 2) * 0.33;
    drawHero(ctx, left, top, totalW, h1, corner, city, units, tick);
    drawNowcast(ctx, left, top + h1 + gap, totalW, h2, corner, city, units);
    drawDrivingGrid(ctx, left, top + h1 + h2 + gap * 2, totalW, totalH - h1 - h2 - gap * 2, corner, gap * 0.75, city, units);
  }
}

function drawSurfaceCard(ctx: CanvasRenderingContext2D, x: number, y: number, w: number, h: number, r: number) {
  drawRoundRect(ctx, x, y, w, h, r);
  ctx.fillStyle = '#151A23';
  ctx.fill();
  ctx.strokeStyle = 'rgba(255,255,255,0.09)';
  ctx.lineWidth = 1;
  ctx.stroke();
}

function drawHero(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  w: number,
  h: number,
  r: number,
  city: WeatherCityData,
  units: UnitSystem,
  tick: number
) {
  const { current } = city;
  const stops: Record<WeatherCondition, [string, string, string]> = {
    thunderstorm: ['#17233D', '#1E3156', '#0F172A'],
    'heavy-rain': ['#162B4D', '#1E3A66', '#101E35'],
    rain: ['#1C4070', '#22518A', '#152E52'],
    drizzle: ['#27496E', '#2F5A87', '#1C3552'],
    clear: ['#1E63B8', '#2B7BD6', '#184A8C'],
    'partly-cloudy': ['#1E63B8', '#2B7BD6', '#184A8C'],
    cloudy: ['#2E435C', '#3A5270', '#203045'],
    fog: ['#2E435C', '#3A5270', '#203045'],
  };
  const [c0, c1, c2] = stops[current.condition];
  const grad = ctx.createLinearGradient(x, y, x + w, y + h);
  grad.addColorStop(0, c0);
  grad.addColorStop(0.55, c1);
  grad.addColorStop(1, c2);

  drawRoundRect(ctx, x, y, w, h, r);
  ctx.fillStyle = grad;
  ctx.fill();

  const isRainy =
    current.condition === 'rain' ||
    current.condition === 'heavy-rain' ||
    current.condition === 'drizzle' ||
    current.condition === 'thunderstorm';
  if (isRainy) {
    ctx.save();
    drawRoundRect(ctx, x, y, w, h, r);
    ctx.clip();
    ctx.strokeStyle = 'rgba(186, 230, 253, 0.32)';
    ctx.lineWidth = 1.5;
    ctx.lineCap = 'round';
    const count = current.condition === 'heavy-rain' || current.condition === 'thunderstorm' ? 10 : 6;
    for (let i = 0; i < count; i++) {
      const sx = x + ((i + 0.5) / count) * w;
      const speed = 1.1 + (i % 3) * 0.35;
      const progress = ((tick * speed + i * 0.37) % 1.25) - 0.15;
      const sy = y + progress * h;
      ctx.beginPath();
      ctx.moveTo(sx, sy);
      ctx.lineTo(sx - 4.5, sy + 18);
      ctx.stroke();
    }
    ctx.restore();
  }

  const p = Math.min(16, h * 0.11);
  const titleSize = Math.max(14, Math.min(21, h * 0.115));
  const subSize = Math.max(10, Math.min(13, h * 0.068));
  const tempSize = Math.max(34, Math.min(62, h * 0.35));

  ctx.fillStyle = '#FFFFFF';
  ctx.font = `600 ${titleSize}px "Outfit", sans-serif`;
  ctx.textAlign = 'left';
  ctx.fillText(city.name, x + p, y + p + titleSize * 0.85);

  ctx.fillStyle = '#7DD3FC';
  ctx.font = `600 ${subSize}px "JetBrains Mono", monospace`;
  ctx.textAlign = 'right';
  ctx.fillText(formatRainRate(current.rainRateMmH, units), x + w - p, y + p + titleSize * 0.85);

  ctx.fillStyle = 'rgba(219, 234, 254, 0.85)';
  ctx.font = `400 ${subSize}px "Plus Jakarta Sans", sans-serif`;
  ctx.textAlign = 'left';
  ctx.fillText(city.routeCorridor, x + p, y + p + titleSize + subSize * 1.35);

  ctx.fillStyle = '#FFFFFF';
  ctx.font = `500 ${tempSize}px "Outfit", sans-serif`;
  ctx.fillText(formatTemp(current.tempC, units), x + p, y + h - p - subSize * 1.45);

  ctx.fillStyle = 'rgba(219, 234, 254, 0.9)';
  ctx.font = `500 ${subSize}px "Plus Jakarta Sans", sans-serif`;
  ctx.fillText(
    `${current.conditionLabel} · Feels ${formatTemp(current.feelsLikeC, units)} · H ${formatTemp(current.highC, units)} / L ${formatTemp(current.lowC, units)}`,
    x + p,
    y + h - p * 0.72
  );

  const iconSize = Math.min(h * 0.44, w * 0.28);
  drawWeatherGlyph(ctx, x + w - p - iconSize * 0.52, y + h * 0.52, iconSize, current.condition);
}

function drawNowcast(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  w: number,
  h: number,
  r: number,
  city: WeatherCityData,
  units: UnitSystem
) {
  drawSurfaceCard(ctx, x, y, w, h, r);

  const p = Math.min(15, h * 0.1);
  const left = x + p;
  const right = x + w - p;
  const titleSize = Math.max(13, Math.min(19, h * 0.105));
  const metaSize = Math.max(10, Math.min(12.5, h * 0.068));

  ctx.fillStyle = '#FFFFFF';
  ctx.font = `600 ${titleSize}px "Outfit", sans-serif`;
  ctx.textAlign = 'left';
  ctx.fillText(city.current.rainSummaryHeadline, left, y + p + titleSize * 0.85);

  const peak = Math.max(...city.nowcast60m.map((pt) => pt.mmPerHour));
  ctx.fillStyle = '#38BDF8';
  ctx.font = `600 ${metaSize}px "JetBrains Mono", monospace`;
  ctx.textAlign = 'right';
  ctx.fillText(`Peak ${formatRainRate(peak, units)}`, right, y + p + titleSize * 0.85);

  ctx.fillStyle = '#94A3B8';
  ctx.font = `400 ${metaSize}px "Plus Jakarta Sans", sans-serif`;
  ctx.textAlign = 'left';
  ctx.fillText('60-min rain intensity · 5-min intervals', left, y + p + titleSize + metaSize * 1.25);

  const chartTop = y + p + titleSize + metaSize * 2.1;
  const chartBottom = y + h - p - metaSize * 1.4;
  const chartH = Math.max(24, chartBottom - chartTop);

  ctx.strokeStyle = 'rgba(148,163,184,0.16)';
  ctx.setLineDash([4, 4]);
  ctx.beginPath();
  ctx.moveTo(left, chartTop + chartH * 0.2);
  ctx.lineTo(right, chartTop + chartH * 0.2);
  ctx.moveTo(left, chartTop + chartH * 0.6);
  ctx.lineTo(right, chartTop + chartH * 0.6);
  ctx.stroke();
  ctx.setLineDash([]);

  const pts = city.nowcast60m;
  const maxRate = Math.max(8, peak);
  const gap = 5;
  const bw = (right - left - gap * (pts.length - 1)) / pts.length;

  pts.forEach((pt, idx) => {
    const frac = pt.mmPerHour < 0.1 ? 0.1 : Math.min(1, Math.max(0.18, pt.mmPerHour / maxRate));
    const bh = chartH * frac;
    const bx = left + idx * (bw + gap);
    ctx.fillStyle =
      pt.mmPerHour >= 6.5
        ? '#FBBF24'
        : pt.mmPerHour >= 2.2
        ? '#3B82F6'
        : pt.mmPerHour >= 0.15
        ? '#38BDF8'
        : '#2A3446';
    drawRoundRect(ctx, bx, chartBottom - bh, bw, bh, Math.min(5, bw * 0.45));
    ctx.fill();
  });

  const axisY = y + h - p * 0.65;
  const labels = ['Now', '+15m', '+30m', '+45m', '+60m'];
  ctx.fillStyle = '#94A3B8';
  ctx.font = `500 ${metaSize}px "JetBrains Mono", monospace`;
  labels.forEach((lbl, idx) => {
    ctx.textAlign = idx === 0 ? 'left' : idx === labels.length - 1 ? 'right' : 'center';
    const lx = left + (right - left) * (idx / (labels.length - 1));
    ctx.fillText(lbl, lx, axisY);
  });
}

function drawDrivingGrid(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  w: number,
  h: number,
  r: number,
  gap: number,
  city: WeatherCityData,
  units: UnitSystem
) {
  const { current } = city;
  const tileW = (w - gap) / 2;
  const tileH = (h - gap) / 2;
  const sr = Math.min(r * 0.85, Math.min(tileW, tileH) * 0.25);

  const roadColor =
    current.roadCondition === 'Standing Water'
      ? '#F59E0B'
      : current.roadCondition === 'Wet'
      ? '#38BDF8'
      : current.roadCondition === 'Damp'
      ? '#60A5FA'
      : '#34D399';
  const visStatus =
    current.visibilityKm < 5 ? 'Reduced' : current.visibilityKm < 9 ? 'Moderate' : 'Clear';

  const tiles = [
    { label: 'Road Surface', value: current.roadCondition, detail: `Wipers: ${current.wiperRecommendation}`, valueColor: roadColor },
    { label: 'Visibility', value: formatDistance(current.visibilityKm, units), detail: visStatus, valueColor: '#FFFFFF' },
    { label: 'Wind', value: formatSpeed(current.windKmh, units), detail: `${current.windDirection} · Gusts ${formatSpeed(current.windGustKmh, units)}`, valueColor: '#FFFFFF' },
    { label: 'Humidity', value: `${current.humidity}%`, detail: `Dew pt ${formatTemp(current.dewPointC, units)}`, valueColor: '#FFFFFF' },
  ];

  tiles.forEach((tile, idx) => {
    const col = idx % 2;
    const row = Math.floor(idx / 2);
    const tx = x + col * (tileW + gap);
    const ty = y + row * (tileH + gap);
    drawSurfaceCard(ctx, tx, ty, tileW, tileH, sr);

    const p = Math.min(12, tileH * 0.14);
    const lblSize = Math.max(10, Math.min(12, tileH * 0.13));
    const valSize = Math.max(14, Math.min(22, tileH * 0.24));
    const detSize = Math.max(9.5, Math.min(12, tileH * 0.13));

    ctx.textAlign = 'left';
    ctx.fillStyle = '#94A3B8';
    ctx.font = `600 ${lblSize}px "Plus Jakarta Sans", sans-serif`;
    ctx.fillText(tile.label, tx + p, ty + p + lblSize * 0.85);

    ctx.fillStyle = tile.valueColor;
    ctx.font = `600 ${valSize}px "Outfit", sans-serif`;
    ctx.fillText(tile.value, tx + p, ty + tileH * 0.57 + valSize * 0.15);

    ctx.fillStyle = '#CBD5E1';
    ctx.font = `400 ${detSize}px "Plus Jakarta Sans", sans-serif`;
    ctx.fillText(tile.detail, tx + p, ty + tileH - p * 0.72);
  });
}

function drawHourly(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  w: number,
  h: number,
  r: number,
  city: WeatherCityData,
  units: UnitSystem
) {
  drawSurfaceCard(ctx, x, y, w, h, r);

  const p = Math.min(15, h * 0.1);
  const left = x + p;
  const right = x + w - p;
  const titleSize = Math.max(13, Math.min(18, h * 0.105));
  const metaSize = Math.max(10, Math.min(12, h * 0.068));

  ctx.fillStyle = '#FFFFFF';
  ctx.font = `600 ${titleSize}px "Outfit", sans-serif`;
  ctx.textAlign = 'left';
  ctx.fillText('Next 5 Hours', left, y + p + titleSize * 0.85);

  ctx.fillStyle = '#94A3B8';
  ctx.font = `400 ${metaSize}px "Plus Jakarta Sans", sans-serif`;
  ctx.textAlign = 'right';
  ctx.fillText('Temp · Rain %', right, y + p + titleSize * 0.85);

  const slots = city.hourly.slice(0, 5);
  const slotGap = 7;
  const slotW = (right - left - slotGap * (slots.length - 1)) / slots.length;
  const slotTop = y + p + titleSize + 10;
  const slotBottom = y + h - p - metaSize * 1.75;
  const slotH = Math.max(48, slotBottom - slotTop);

  slots.forEach((slot, idx) => {
    const sx = left + idx * (slotW + slotGap);
    drawRoundRect(ctx, sx, slotTop, slotW, slotH, 14);
    ctx.fillStyle = '#1D2432';
    ctx.fill();

    const cx = sx + slotW / 2;
    ctx.textAlign = 'center';
    ctx.fillStyle = '#94A3B8';
    ctx.font = `500 ${Math.min(11.5, slotH * 0.12)}px "JetBrains Mono", monospace`;
    ctx.fillText(slot.time, cx, slotTop + 16);

    const gSize = Math.min(slotH * 0.3, slotW * 0.54);
    drawWeatherGlyph(ctx, cx, slotTop + slotH * 0.44, gSize, slot.condition);

    ctx.fillStyle = '#FFFFFF';
    ctx.font = `600 ${Math.min(16, slotH * 0.18)}px "Outfit", sans-serif`;
    ctx.fillText(formatTemp(slot.tempC, units), cx, slotBottom - 20);

    ctx.fillStyle = '#38BDF8';
    ctx.font = `600 ${Math.min(11.5, slotH * 0.12)}px "JetBrains Mono", monospace`;
    ctx.fillText(`${slot.rainChance}%`, cx, slotBottom - 6);
  });

  ctx.textAlign = 'left';
  ctx.fillStyle = '#FCD34D';
  ctx.font = `600 ${metaSize}px "Plus Jakarta Sans", sans-serif`;
  const adv = city.current.drivingAdvisory;
  const clipped = adv.length > 62 ? `${adv.slice(0, 61)}…` : adv;
  ctx.fillText(clipped, left, y + h - p * 0.65);
}

function drawRadarCanvas(
  ctx: CanvasRenderingContext2D,
  w: number,
  h: number,
  city: WeatherCityData,
  units: UnitSystem,
  tick: number
) {
  ctx.fillStyle = '#0C121D';
  ctx.fillRect(0, 0, w, h);

  const cx = w / 2;
  const cy = h / 2;
  const radius = Math.min(w, h) * 0.44;

  ctx.strokeStyle = 'rgba(148,163,184,0.08)';
  ctx.lineWidth = 1;
  for (let gx = 0; gx < w; gx += 42) {
    ctx.beginPath();
    ctx.moveTo(gx, 0);
    ctx.lineTo(gx, h);
    ctx.stroke();
  }
  for (let gy = 0; gy < h; gy += 42) {
    ctx.beginPath();
    ctx.moveTo(0, gy);
    ctx.lineTo(w, gy);
    ctx.stroke();
  }

  ctx.strokeStyle = 'rgba(148,163,184,0.34)';
  ctx.lineWidth = 3;
  ctx.beginPath();
  ctx.moveTo(cx - radius * 0.15, 0);
  ctx.lineTo(cx + radius * 0.18, h);
  ctx.moveTo(0, cy + radius * 0.12);
  ctx.lineTo(w, cy - radius * 0.18);
  ctx.stroke();

  ctx.strokeStyle = 'rgba(148,163,184,0.22)';
  ctx.lineWidth = 1.2;
  ctx.setLineDash([5, 6]);
  ctx.beginPath();
  ctx.arc(cx, cy, radius * 0.42, 0, Math.PI * 2);
  ctx.stroke();
  ctx.beginPath();
  ctx.arc(cx, cy, radius * 0.84, 0, Math.PI * 2);
  ctx.stroke();
  ctx.setLineDash([]);

  const cycle = (tick * 0.22) % 1;
  const offsetMin = Math.round(-30 + cycle * 120);
  const drift = (offsetMin / 60) * radius * 0.65;
  const peak = Math.max(...city.nowcast60m.map((p) => p.mmPerHour));

  if (peak > 0.15) {
    const cells: Array<[number, number, number]> = [
      [-0.32, 0.25, peak >= 6.5 ? 1.0 : 0.72],
      [-0.62, 0.52, 0.65],
      [0.28, -0.35, 0.45],
    ];
    for (const [ox, oy, intensity] of cells) {
      const sx = cx + ox * radius + drift * 0.9;
      const sy = cy + oy * radius - drift * 0.55;
      const cr = radius * (0.42 + intensity * 0.18);
      const grad = ctx.createRadialGradient(sx, sy, cr * 0.05, sx, sy, cr);
      if (intensity >= 0.85) {
        grad.addColorStop(0, 'rgba(249,115,22,0.8)');
        grad.addColorStop(0.28, 'rgba(250,204,21,0.68)');
        grad.addColorStop(0.55, 'rgba(37,99,235,0.58)');
        grad.addColorStop(0.82, 'rgba(56,189,248,0.32)');
        grad.addColorStop(1, 'rgba(56,189,248,0)');
      } else {
        grad.addColorStop(0, 'rgba(37,99,235,0.72)');
        grad.addColorStop(0.5, 'rgba(59,130,246,0.5)');
        grad.addColorStop(0.8, 'rgba(56,189,248,0.28)');
        grad.addColorStop(1, 'rgba(56,189,248,0)');
      }
      ctx.fillStyle = grad;
      ctx.beginPath();
      ctx.arc(sx, sy, cr, 0, Math.PI * 2);
      ctx.fill();
    }
  }

  // Vehicle Chevron
  ctx.beginPath();
  ctx.arc(cx, cy, 13, 0, Math.PI * 2);
  ctx.fillStyle = '#0B0E14';
  ctx.fill();
  ctx.lineWidth = 2.6;
  ctx.strokeStyle = '#3B82F6';
  ctx.stroke();

  ctx.beginPath();
  ctx.moveTo(cx, cy - 6.5);
  ctx.lineTo(cx + 5, cy + 5);
  ctx.lineTo(cx, cy + 2.5);
  ctx.lineTo(cx - 5, cy + 5);
  ctx.closePath();
  ctx.fillStyle = '#3B82F6';
  ctx.fill();

  // Floating One UI Radar HUD
  const hudH = 48;
  drawRoundRect(ctx, 14, h - 14 - hudH, w - 28, hudH, 16);
  ctx.fillStyle = 'rgba(21, 26, 35, 0.9)';
  ctx.fill();
  ctx.strokeStyle = 'rgba(255,255,255,0.12)';
  ctx.lineWidth = 1;
  ctx.stroke();

  const offsetText =
    offsetMin >= -2 && offsetMin <= 2
      ? 'Now'
      : offsetMin > 0
      ? `+${offsetMin} min`
      : `${offsetMin} min`;

  ctx.textAlign = 'left';
  ctx.fillStyle = '#FFFFFF';
  ctx.font = '600 13px "Outfit", sans-serif';
  ctx.fillText(
    `Rain Radar · ${city.name} (${city.current.rainSummaryHeadline})`,
    28,
    h - 14 - hudH / 2 + 4.5
  );

  ctx.textAlign = 'right';
  ctx.fillStyle = '#38BDF8';
  ctx.font = '600 12.5px "JetBrains Mono", monospace';
  ctx.fillText(
    `${offsetText} · ${formatRainRate(city.current.rainRateMmH, units)}`,
    w - 28,
    h - 14 - hudH / 2 + 4.5
  );
}
