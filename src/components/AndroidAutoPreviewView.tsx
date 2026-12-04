import { useEffect, useRef, useState, type MouseEvent } from 'react';
import {
  ArrowLeft,
  Calendar,
  MapPin,
  Droplets,
  Thermometer,
  ChevronLeft,
  ChevronRight,
  Navigation,
  Music,
  Phone,
  Mic,
  LayoutGrid,
  Columns2,
  Maximize2,
  Sun,
  Moon,
} from 'lucide-react';
import type {
  DailyForecastItem,
  DayRainSlot,
  DayTempSlot,
  RainViewerManifest,
  UnitSystem,
  WeatherCityData,
  WeatherCondition,
  WeatherProvider,
} from '../types/weather';
import {
  formatDistance,
  formatRainAmount,
  formatRainRate,
  formatSpeed,
  formatTemp,
  formatTempValue,
} from '../data/weatherData';
import { drawLiveMapAndRadarTiles } from '../services/radarTiles';

interface AndroidAutoPreviewViewProps {
  cities: WeatherCityData[];
  activeCity: WeatherCityData;
  units: UnitSystem;
  isDark: boolean;
  provider: WeatherProvider;
  rainViewerManifest: RainViewerManifest | null;
  openWeatherConfigured: boolean;
  onSelectCity: (cityId: string) => void;
  onToggleUnits: () => void;
  onToggleTheme: () => void;
  onSelectProvider: (provider: WeatherProvider) => void;
}

type AAScreen = 'canvas' | 'locations';
type AACanvasMode = 'oneui' | 'day-rain' | 'day-temp' | 'outlook' | 'radar';
type AALayoutMode = 'fullscreen' | 'coolwalk-split';

interface CarUiPalette {
  isDark: boolean;
  bg: string;
  cardBg: string;
  cardStroke: string;
  slotBg: string;
  textPrimary: string;
  textSecondary: string;
  textDetail: string;
  divider: string;
  guideLine: string;
  rainAccent: string;
  rainMuted: string;
  warmAccent: string;
  feelsAccent: string;
  advisoryText: string;
  dryBar: string;
  trackBg: string;
  radarBg: string;
  radarGrid: string;
  radarRoadPrimary: string;
  radarRing: string;
  hudBg: string;
  hudStroke: string;
  vehicleDiscBg: string;
  dryStatus: string;
  warnStatus: string;
}

function resolveCarPalette(isDark: boolean): CarUiPalette {
  if (isDark) {
    return {
      isDark: true,
      bg: '#090C11',
      cardBg: '#151A23',
      cardStroke: 'rgba(255,255,255,0.09)',
      slotBg: '#1D2432',
      textPrimary: '#FFFFFF',
      textSecondary: '#94A3B8',
      textDetail: '#CBD5E1',
      divider: 'rgba(255,255,255,0.08)',
      guideLine: 'rgba(148,163,184,0.16)',
      rainAccent: '#38BDF8',
      rainMuted: '#64748B',
      warmAccent: '#FBBF24',
      feelsAccent: '#FCD34D',
      advisoryText: '#FCD34D',
      dryBar: '#2A3446',
      trackBg: 'rgba(255,255,255,0.10)',
      radarBg: '#0C121D',
      radarGrid: 'rgba(148,163,184,0.08)',
      radarRoadPrimary: 'rgba(148,163,184,0.34)',
      radarRing: 'rgba(148,163,184,0.22)',
      hudBg: 'rgba(21, 26, 35, 0.92)',
      hudStroke: 'rgba(255,255,255,0.12)',
      vehicleDiscBg: '#0B0E14',
      dryStatus: '#34D399',
      warnStatus: '#F59E0B',
    };
  }
  return {
    isDark: false,
    bg: '#EEF2F7',
    cardBg: '#FFFFFF',
    cardStroke: 'rgba(15,23,42,0.09)',
    slotBg: '#F1F5F9',
    textPrimary: '#0F172A',
    textSecondary: '#475569',
    textDetail: '#334155',
    divider: 'rgba(15,23,42,0.09)',
    guideLine: 'rgba(71,85,105,0.18)',
    rainAccent: '#0284C7',
    rainMuted: '#64748B',
    warmAccent: '#B45309',
    feelsAccent: '#C2410C',
    advisoryText: '#B45309',
    dryBar: '#DCE4F0',
    trackBg: 'rgba(15,23,42,0.10)',
    radarBg: '#E6EEF7',
    radarGrid: 'rgba(51,65,85,0.09)',
    radarRoadPrimary: 'rgba(100,116,139,0.55)',
    radarRing: 'rgba(71,85,105,0.30)',
    hudBg: 'rgba(255, 255, 255, 0.94)',
    hudStroke: 'rgba(15,23,42,0.12)',
    vehicleDiscBg: '#FFFFFF',
    dryStatus: '#059669',
    warnStatus: '#B45309',
  };
}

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
  condition: WeatherCondition,
  onLightSurface = false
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

  const isStormy = condition === 'thunderstorm' || condition === 'heavy-rain';
  const cloudTop = isStormy
    ? onLightSurface
      ? '#64748B'
      : '#CBD5E1'
    : onLightSurface
    ? '#94A3B8'
    : '#FFFFFF';
  const cloudBot = isStormy
    ? onLightSurface
      ? '#334155'
      : '#64748B'
    : onLightSurface
    ? '#64748B'
    : '#CBD5E1';

  const cloudGrad = ctx.createLinearGradient(cx, cy - r * 0.5, cx, cy + r * 0.35);
  cloudGrad.addColorStop(0, cloudTop);
  cloudGrad.addColorStop(1, cloudBot);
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
    ctx.strokeStyle = onLightSurface ? '#0284C7' : '#38BDF8';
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
    ctx.fillStyle = '#F59E0B';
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
  isDark,
  provider,
  rainViewerManifest,
  openWeatherConfigured,
  onSelectCity,
  onToggleUnits,
  onToggleTheme,
  onSelectProvider,
}: AndroidAutoPreviewViewProps) {
  const [aaScreen, setAaScreen] = useState<AAScreen>('canvas');
  const [canvasMode, setCanvasMode] = useState<AACanvasMode>('oneui');
  const [layoutMode, setLayoutMode] = useState<AALayoutMode>('coolwalk-split');
  const [selectedDayIdx, setSelectedDayIdx] = useState<number>(0);

  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const containerRef = useRef<HTMLDivElement | null>(null);
  const tickRef = useRef<number>(0);

  const safeDayIdx =
    activeCity.daily.length > 0 ? selectedDayIdx % activeCity.daily.length : 0;

  // Live animation loop mirroring OneUiCarSurfaceRenderer.kt (adapting to carContext.isDarkMode)
  useEffect(() => {
    if (aaScreen !== 'canvas') return;

    let rafId = 0;
    let lastTs = performance.now();
    const palette = resolveCarPalette(isDark);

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
              drawOneUiBento(ctx, w, h, activeCity, units, tickRef.current, palette);
            } else if (canvasMode === 'day-rain') {
              drawDayRainCanvas(ctx, w, h, activeCity, units, safeDayIdx, palette);
            } else if (canvasMode === 'day-temp') {
              drawDayTempCanvas(ctx, w, h, activeCity, units, safeDayIdx, palette);
            } else if (canvasMode === 'outlook') {
              drawRainOutlookCanvas(ctx, w, h, activeCity, units, palette);
            } else {
              drawRadarCanvas(
                ctx,
                w,
                h,
                activeCity,
                units,
                tickRef.current,
                palette,
                provider,
                rainViewerManifest,
                openWeatherConfigured
              );
            }
            ctx.restore();
          }
        }
      }
      rafId = requestAnimationFrame(render);
    };

    rafId = requestAnimationFrame(render);
    return () => cancelAnimationFrame(rafId);
  }, [
    aaScreen,
    canvasMode,
    activeCity,
    units,
    layoutMode,
    safeDayIdx,
    isDark,
    provider,
    rainViewerManifest,
    openWeatherConfigured,
  ]);

  const handlePrevDay = () => {
    const count = Math.max(1, activeCity.daily.length);
    setSelectedDayIdx((idx) => (idx - 1 + count) % count);
  };

  const handleNextDay = () => {
    const count = Math.max(1, activeCity.daily.length);
    setSelectedDayIdx((idx) => (idx + 1) % count);
  };

  const handleCanvasClick = (e: MouseEvent<HTMLCanvasElement>) => {
    if (
      (canvasMode !== 'day-rain' && canvasMode !== 'day-temp') ||
      activeCity.daily.length === 0
    ) {
      return;
    }
    const rect = e.currentTarget.getBoundingClientRect();
    const clickX = e.clientX - rect.left;
    const clickY = e.clientY - rect.top;
    const pad = 12;
    const top = 58;
    const totalH = Math.max(160, rect.height - pad - top);
    const stripH = Math.min(40, totalH * 0.14);
    if (clickY >= top && clickY <= top + stripH && clickX >= pad && clickX <= rect.width - pad) {
      const stripW = rect.width - pad * 2;
      const idx = Math.floor(((clickX - pad) / stripW) * activeCity.daily.length);
      if (idx >= 0 && idx < activeCity.daily.length) {
        setSelectedDayIdx(idx);
      }
    }
  };

  const selectedDay = activeCity.daily[safeDayIdx];
  const themeLabel = isDark ? 'Night' : 'Day';
  const templateStatus =
    aaScreen === 'canvas'
      ? canvasMode === 'oneui'
        ? `NavigationTemplate · One UI Bento (${themeLabel})`
        : canvasMode === 'day-rain'
        ? `NavigationTemplate · ${selectedDay?.day ?? 'Day'} Rain (${themeLabel})`
        : canvasMode === 'day-temp'
        ? `NavigationTemplate · ${selectedDay?.day ?? 'Day'} Temp (${themeLabel})`
        : canvasMode === 'outlook'
        ? `NavigationTemplate · 7-Day Outlook (${themeLabel})`
        : `NavigationTemplate · Live Doppler Radar (${themeLabel})`
      : `ListTemplate · Routes & Cities (${themeLabel})`;

  const stripShell = isDark
    ? 'bg-[#1A202C]/92 border-white/15 text-white'
    : 'bg-white/94 border-slate-900/12 text-slate-900';
  const stripPrimaryBtn = isDark
    ? 'bg-white/10 hover:bg-white/20 text-white'
    : 'bg-slate-900/8 hover:bg-slate-900/15 text-slate-900';
  const stripIconBtn = isDark
    ? 'hover:bg-white/15 text-white'
    : 'hover:bg-slate-900/10 text-slate-800';
  const stripRainIconBtn = isDark
    ? 'hover:bg-white/15 text-sky-300'
    : 'hover:bg-slate-900/10 text-sky-600';
  const stripTempIconBtn = isDark
    ? 'hover:bg-white/15 text-amber-300'
    : 'hover:bg-slate-900/10 text-amber-600';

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

        <div className="flex flex-wrap items-center gap-2.5">
          {/* Quick Canvas Mode Switcher */}
          <div className="flex items-center gap-1 p-1 rounded-[14px] bg-slate-100 dark:bg-white/[0.06]">
            {(
              [
                { id: 'oneui', label: 'One UI' },
                { id: 'day-rain', label: 'Day Rain' },
                { id: 'day-temp', label: 'Day Temp' },
                { id: 'outlook', label: '7-Day Outlook' },
                { id: 'radar', label: 'Radar' },
              ] as const
            ).map((tab) => {
              const active = aaScreen === 'canvas' && canvasMode === tab.id;
              return (
                <button
                  key={tab.id}
                  type="button"
                  onClick={() => {
                    setAaScreen('canvas');
                    setCanvasMode(tab.id);
                  }}
                  className={`min-h-[38px] px-3 py-1.5 rounded-[10px] text-xs font-semibold transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                    active
                      ? 'bg-blue-600 text-white'
                      : 'text-slate-600 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white'
                  }`}
                >
                  {tab.label}
                </button>
              );
            })}
          </div>

          {/* Car System Day / Night Mode Simulator Switch */}
          <button
            type="button"
            onClick={onToggleTheme}
            className="min-h-[44px] px-3.5 py-2 rounded-[14px] bg-slate-100 dark:bg-white/[0.06] hover:bg-slate-200 dark:hover:bg-white/[0.12] text-xs font-semibold text-slate-800 dark:text-slate-100 inline-flex items-center gap-1.5 transition-colors whitespace-nowrap shrink-0 cursor-pointer"
          >
            {isDark ? <Sun className="w-3.5 h-3.5 text-amber-400" /> : <Moon className="w-3.5 h-3.5 text-blue-600" />}
            <span>{isDark ? 'Night Mode' : 'Day Mode'}</span>
          </button>

          {/* Head-Unit Screen Layout Switcher */}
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
          {/* Authentic Android Auto Left Taskbar Dock (always dark per Android Auto Coolwalk spec) */}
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
              className={`relative flex-1 min-w-0 h-full rounded-[22px] overflow-hidden border ${
                isDark
                  ? 'bg-[#090C11] border-white/[0.07]'
                  : 'bg-[#EEF2F7] border-slate-300/60'
              }`}
            >
              {aaScreen === 'canvas' ? (
                <>
                  <canvas
                    ref={canvasRef}
                    onClick={handleCanvasClick}
                    className={`w-full h-full block ${
                      canvasMode === 'day-rain' || canvasMode === 'day-temp' ? 'cursor-pointer' : ''
                    }`}
                  />

                  {/* Simulated Android Auto Floating 4-Button NavigationTemplate ActionStrip */}
                  <div
                    className={`absolute right-3.5 top-3.5 z-20 flex items-center gap-1.5 px-2 py-1.5 rounded-[18px] backdrop-blur-md border shadow-lg ${stripShell}`}
                  >
                    {canvasMode === 'day-rain' || canvasMode === 'day-temp' ? (
                      <>
                        <button
                          type="button"
                          onClick={() => setCanvasMode('oneui')}
                          className={`min-h-[38px] px-3.5 rounded-[13px] text-xs font-semibold transition-colors whitespace-nowrap cursor-pointer ${stripPrimaryBtn}`}
                        >
                          One UI
                        </button>
                        <button
                          type="button"
                          onClick={handlePrevDay}
                          title="Previous Day"
                          aria-label="Previous Day"
                          className={`w-9 h-9 rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${stripIconBtn}`}
                        >
                          <ChevronLeft className="w-4 h-4" />
                        </button>
                        <button
                          type="button"
                          onClick={handleNextDay}
                          title="Next Day"
                          aria-label="Next Day"
                          className={`w-9 h-9 rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${stripIconBtn}`}
                        >
                          <ChevronRight className="w-4 h-4" />
                        </button>
                        {canvasMode === 'day-rain' ? (
                          <button
                            type="button"
                            onClick={() => setCanvasMode('day-temp')}
                            title="Switch to Chosen Day Temperature"
                            aria-label="Switch to Chosen Day Temperature"
                            className={`w-9 h-9 rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${stripTempIconBtn}`}
                          >
                            <Thermometer className="w-4 h-4" />
                          </button>
                        ) : (
                          <button
                            type="button"
                            onClick={() => setCanvasMode('day-rain')}
                            title="Switch to Chosen Day Rain"
                            aria-label="Switch to Chosen Day Rain"
                            className={`w-9 h-9 rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${stripRainIconBtn}`}
                          >
                            <Droplets className="w-4 h-4" />
                          </button>
                        )}
                      </>
                    ) : canvasMode === 'oneui' ? (
                      <>
                        <button
                          type="button"
                          onClick={() => setCanvasMode('radar')}
                          className={`min-h-[38px] px-3.5 rounded-[13px] text-xs font-semibold transition-colors whitespace-nowrap cursor-pointer ${stripPrimaryBtn}`}
                        >
                          Radar
                        </button>
                        <button
                          type="button"
                          onClick={() => setCanvasMode('day-rain')}
                          title="Chosen Day Rain Tab"
                          aria-label="Open Chosen Day Rain Tab"
                          className={`w-9 h-9 rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${stripRainIconBtn}`}
                        >
                          <Droplets className="w-4 h-4" />
                        </button>
                        <button
                          type="button"
                          onClick={() => setCanvasMode('day-temp')}
                          title="Chosen Day Temperature Tab"
                          aria-label="Open Chosen Day Temperature Tab"
                          className={`w-9 h-9 rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${stripTempIconBtn}`}
                        >
                          <Thermometer className="w-4 h-4" />
                        </button>
                        <button
                          type="button"
                          onClick={() => setCanvasMode('outlook')}
                          title="7-Day Visual Rain Outlook"
                          aria-label="Open 7-Day Visual Rain Outlook"
                          className={`w-9 h-9 rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${stripIconBtn}`}
                        >
                          <Calendar className="w-4 h-4" />
                        </button>
                      </>
                    ) : (
                      <>
                        <button
                          type="button"
                          onClick={() => setCanvasMode('oneui')}
                          className={`min-h-[38px] px-3.5 rounded-[13px] text-xs font-semibold transition-colors whitespace-nowrap cursor-pointer ${stripPrimaryBtn}`}
                        >
                          One UI
                        </button>
                        <button
                          type="button"
                          onClick={() => setCanvasMode('day-rain')}
                          title="Chosen Day Rain Tab"
                          aria-label="Open Chosen Day Rain Tab"
                          className={`w-9 h-9 rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${stripRainIconBtn}`}
                        >
                          <Droplets className="w-4 h-4" />
                        </button>
                        <button
                          type="button"
                          onClick={() => setCanvasMode('day-temp')}
                          title="Chosen Day Temperature Tab"
                          aria-label="Open Chosen Day Temperature Tab"
                          className={`w-9 h-9 rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${stripTempIconBtn}`}
                        >
                          <Thermometer className="w-4 h-4" />
                        </button>
                        <button
                          type="button"
                          onClick={() => setAaScreen('locations')}
                          title="Switch City & Units"
                          aria-label="Open Saved Cities"
                          className={`w-9 h-9 rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${stripIconBtn}`}
                        >
                          <MapPin className="w-4 h-4" />
                        </button>
                      </>
                    )}
                  </div>
                </>
              ) : (
                /* Simulated Android Auto ListTemplate: Routes & Cities (adapts to Day/Night) */
                <div
                  className={`h-full flex flex-col ${
                    isDark ? 'bg-[#12161F] text-white' : 'bg-[#F3F6FA] text-slate-900'
                  }`}
                >
                  <div
                    className={`px-5 py-3.5 border-b flex items-center justify-between gap-3 ${
                      isDark ? 'border-white/[0.08]' : 'border-slate-200'
                    }`}
                  >
                    <div className="flex items-center gap-3">
                      <button
                        type="button"
                        onClick={() => setAaScreen('canvas')}
                        className={`w-10 h-10 rounded-full flex items-center justify-center cursor-pointer ${
                          isDark ? 'hover:bg-white/10' : 'hover:bg-slate-200'
                        }`}
                        aria-label="Back to One UI Weather"
                      >
                        <ArrowLeft className="w-5 h-5" />
                      </button>
                      <span className="font-display text-lg font-semibold">
                        Routes &amp; Cities
                      </span>
                    </div>
                    <div className="flex items-center gap-2">
                      <button
                        type="button"
                        onClick={() =>
                          onSelectProvider(
                            provider === 'open-meteo' ? 'openweathermap' : 'open-meteo'
                          )
                        }
                        className={`min-h-[38px] px-3 rounded-[12px] text-xs font-semibold transition-colors whitespace-nowrap cursor-pointer ${
                          isDark
                            ? 'bg-blue-500/20 hover:bg-blue-500/30 text-sky-300'
                            : 'bg-blue-50 hover:bg-blue-100 text-blue-700'
                        }`}
                      >
                        {provider === 'open-meteo' ? 'Open-Meteo' : 'OpenWeather'}
                      </button>
                      <button
                        type="button"
                        onClick={onToggleUnits}
                        className={`min-h-[38px] px-3.5 rounded-[12px] text-xs font-semibold transition-colors whitespace-nowrap cursor-pointer ${
                          isDark
                            ? 'bg-white/10 hover:bg-white/20 text-white'
                            : 'bg-slate-900/10 hover:bg-slate-900/15 text-slate-900'
                        }`}
                      >
                        {units === 'metric' ? '°C / mm' : '°F / in'}
                      </button>
                    </div>
                  </div>
                  <div
                    className={`flex-1 overflow-y-auto divide-y px-4 ${
                      isDark ? 'divide-white/[0.06]' : 'divide-slate-200'
                    }`}
                  >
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
                          className={`w-full py-3.5 px-2 text-left rounded-xl transition-colors cursor-pointer ${
                            isDark ? 'hover:bg-white/[0.05]' : 'hover:bg-white'
                          }`}
                        >
                          <div className="text-sm font-semibold">
                            {c.name} {active ? '(Active)' : ''} · {formatTemp(c.current.tempC, units)}
                          </div>
                          <div
                            className={`text-xs mt-0.5 ${
                              isDark ? 'text-slate-400' : 'text-slate-600'
                            }`}
                          >
                            {c.current.rainSummaryHeadline} · Road {c.current.roadCondition}
                          </div>
                        </button>
                      );
                    })}
                  </div>
                </div>
              )}
            </div>

            {/* Simulated Coolwalk Companion Map Tile on the Right (adapts to Day/Night) */}
            {layoutMode === 'coolwalk-split' && (
              <div
                className={`hidden md:flex w-[27%] shrink-0 h-full rounded-[22px] border relative overflow-hidden flex-col justify-between p-4 select-none ${
                  isDark
                    ? 'bg-[#161B24] border-white/[0.07]'
                    : 'bg-[#E9EFF6] border-slate-300/70'
                }`}
              >
                <svg
                  className={`absolute inset-0 w-full h-full ${isDark ? 'opacity-35' : 'opacity-65'}`}
                  viewBox="0 0 240 480"
                  fill="none"
                  aria-hidden="true"
                >
                  <path
                    d="M40 0 L88 180 L135 480"
                    stroke={isDark ? '#94A3B8' : '#FFFFFF'}
                    strokeWidth="12"
                  />
                  <path
                    d="M0 160 L240 130"
                    stroke={isDark ? '#64748B' : '#CBD5E1'}
                    strokeWidth="7"
                  />
                  <path
                    d="M0 320 L240 355"
                    stroke={isDark ? '#64748B' : '#CBD5E1'}
                    strokeWidth="6"
                  />
                  <path
                    d="M88 180 L240 130"
                    stroke="#EF4444"
                    strokeWidth="8"
                    strokeLinecap="round"
                  />
                </svg>
                <div className="relative z-10 flex items-center justify-between">
                  <span
                    className={`text-xs font-semibold ${
                      isDark ? 'text-slate-200' : 'text-slate-800'
                    }`}
                  >
                    Coolwalk Map Card
                  </span>
                  <span
                    className={`font-mono text-xs ${
                      isDark ? 'text-slate-400' : 'text-slate-600'
                    }`}
                  >
                    {activeCity.routeCorridor.split('·')[0].trim()}
                  </span>
                </div>
                <div className="relative z-10 flex items-end justify-between">
                  <div>
                    <div
                      className={`font-display text-lg font-semibold tabular-nums ${
                        isDark ? 'text-white' : 'text-slate-900'
                      }`}
                    >
                      0 km/h
                    </div>
                    <div className={`text-[11px] ${isDark ? 'text-slate-400' : 'text-slate-600'}`}>
                      Parked preview
                    </div>
                  </div>
                  <div className="w-10 h-10 rounded-full bg-white text-slate-900 font-display text-sm font-bold flex items-center justify-center ring-2 ring-red-500 shadow-sm">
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
        Tip: Toggle Day Mode / Night Mode above to preview how the native APK automatically adapts to your car&apos;s system light/dark mode (headlights, tunnels, or Android Auto theme settings).
      </p>
    </div>
  );
}

function drawSurfaceCard(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  w: number,
  h: number,
  r: number,
  palette: CarUiPalette
) {
  drawRoundRect(ctx, x, y, w, h, r);
  ctx.fillStyle = palette.cardBg;
  ctx.fill();
  ctx.strokeStyle = palette.cardStroke;
  ctx.lineWidth = 1;
  ctx.stroke();
}

/** Mirrors OneUiCarSurfaceRenderer.drawOneUiBentoDashboard 1:1 on HTML5 Canvas */
function drawOneUiBento(
  ctx: CanvasRenderingContext2D,
  w: number,
  h: number,
  city: WeatherCityData,
  units: UnitSystem,
  tick: number,
  palette: CarUiPalette
) {
  ctx.fillStyle = palette.bg;
  ctx.fillRect(0, 0, w, h);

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

    drawHero(ctx, left, top, leftColW, topRowH, corner, city, units, tick, palette);
    drawNowcast(ctx, left + leftColW + gap, top, totalW - leftColW - gap, topRowH, corner, city, units, palette);
    drawDrivingGrid(ctx, left, top + topRowH + gap, leftColW, totalH - topRowH - gap, corner, gap * 0.8, city, units, palette);
    drawHourly(ctx, left + leftColW + gap, top + topRowH + gap, totalW - leftColW - gap, totalH - topRowH - gap, corner, city, units, palette);
  } else {
    const h1 = (totalH - gap * 2) * 0.37;
    const h2 = (totalH - gap * 2) * 0.33;
    drawHero(ctx, left, top, totalW, h1, corner, city, units, tick, palette);
    drawNowcast(ctx, left, top + h1 + gap, totalW, h2, corner, city, units, palette);
    drawDrivingGrid(ctx, left, top + h1 + h2 + gap * 2, totalW, totalH - h1 - h2 - gap * 2, corner, gap * 0.75, city, units, palette);
  }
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
  tick: number,
  palette: CarUiPalette
) {
  const { current } = city;
  const stopsDark: Record<WeatherCondition, [string, string, string]> = {
    thunderstorm: ['#17233D', '#1E3156', '#0F172A'],
    'heavy-rain': ['#162B4D', '#1E3A66', '#101E35'],
    rain: ['#1C4070', '#22518A', '#152E52'],
    drizzle: ['#27496E', '#2F5A87', '#1C3552'],
    clear: ['#1E63B8', '#2B7BD6', '#184A8C'],
    'partly-cloudy': ['#1E63B8', '#2B7BD6', '#184A8C'],
    cloudy: ['#2E435C', '#3A5270', '#203045'],
    fog: ['#2E435C', '#3A5270', '#203045'],
  };
  const stopsLight: Record<WeatherCondition, [string, string, string]> = {
    thunderstorm: ['#243B6B', '#314E87', '#1E2F54'],
    'heavy-rain': ['#1E4B8A', '#2563B5', '#193A6B'],
    rain: ['#2563C2', '#347CE0', '#1E4E99'],
    drizzle: ['#316AA6', '#4284C9', '#28578A'],
    clear: ['#2675E0', '#3B95F7', '#1D5BB3'],
    'partly-cloudy': ['#2675E0', '#3B95F7', '#1D5BB3'],
    cloudy: ['#476282', '#587699', '#374F6B'],
    fog: ['#476282', '#587699', '#374F6B'],
  };
  const [c0, c1, c2] = (palette.isDark ? stopsDark : stopsLight)[current.condition];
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
    ctx.strokeStyle = 'rgba(224, 242, 254, 0.35)';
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

  ctx.fillStyle = '#BAE6FD';
  ctx.font = `600 ${subSize}px "JetBrains Mono", monospace`;
  ctx.textAlign = 'right';
  ctx.fillText(formatRainRate(current.rainRateMmH, units), x + w - p, y + p + titleSize * 0.85);

  ctx.fillStyle = 'rgba(239, 246, 255, 0.9)';
  ctx.font = `400 ${subSize}px "Plus Jakarta Sans", sans-serif`;
  ctx.textAlign = 'left';
  ctx.fillText(city.routeCorridor, x + p, y + p + titleSize + subSize * 1.35);

  ctx.fillStyle = '#FFFFFF';
  ctx.font = `500 ${tempSize}px "Outfit", sans-serif`;
  ctx.fillText(formatTemp(current.tempC, units), x + p, y + h - p - subSize * 1.45);

  ctx.fillStyle = 'rgba(239, 246, 255, 0.92)';
  ctx.font = `500 ${subSize}px "Plus Jakarta Sans", sans-serif`;
  ctx.fillText(
    `${current.conditionLabel} · Feels ${formatTemp(current.feelsLikeC, units)} · H ${formatTemp(current.highC, units)} / L ${formatTemp(current.lowC, units)}`,
    x + p,
    y + h - p * 0.72
  );

  const iconSize = Math.min(h * 0.44, w * 0.28);
  drawWeatherGlyph(ctx, x + w - p - iconSize * 0.52, y + h * 0.52, iconSize, current.condition, false);
}

function drawNowcast(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  w: number,
  h: number,
  r: number,
  city: WeatherCityData,
  units: UnitSystem,
  palette: CarUiPalette
) {
  drawSurfaceCard(ctx, x, y, w, h, r, palette);

  const p = Math.min(15, h * 0.1);
  const left = x + p;
  const right = x + w - p;
  const titleSize = Math.max(13, Math.min(19, h * 0.105));
  const metaSize = Math.max(10, Math.min(12.5, h * 0.068));

  ctx.fillStyle = palette.textPrimary;
  ctx.font = `600 ${titleSize}px "Outfit", sans-serif`;
  ctx.textAlign = 'left';
  ctx.fillText(city.current.rainSummaryHeadline, left, y + p + titleSize * 0.85);

  const peak = Math.max(...city.nowcast60m.map((pt) => pt.mmPerHour));
  ctx.fillStyle = palette.rainAccent;
  ctx.font = `600 ${metaSize}px "JetBrains Mono", monospace`;
  ctx.textAlign = 'right';
  ctx.fillText(`Peak ${formatRainRate(peak, units)}`, right, y + p + titleSize * 0.85);

  ctx.fillStyle = palette.textSecondary;
  ctx.font = `400 ${metaSize}px "Plus Jakarta Sans", sans-serif`;
  ctx.textAlign = 'left';
  ctx.fillText('60-min rain intensity · 5-min intervals', left, y + p + titleSize + metaSize * 1.25);

  const chartTop = y + p + titleSize + metaSize * 2.1;
  const chartBottom = y + h - p - metaSize * 1.4;
  const chartH = Math.max(24, chartBottom - chartTop);

  ctx.strokeStyle = palette.guideLine;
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
        ? '#F59E0B'
        : pt.mmPerHour >= 2.2
        ? '#2563EB'
        : pt.mmPerHour >= 0.15
        ? '#38BDF8'
        : palette.dryBar;
    drawRoundRect(ctx, bx, chartBottom - bh, bw, bh, Math.min(5, bw * 0.45));
    ctx.fill();
  });

  const axisY = y + h - p * 0.65;
  const labels = ['Now', '+15m', '+30m', '+45m', '+60m'];
  ctx.fillStyle = palette.textSecondary;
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
  units: UnitSystem,
  palette: CarUiPalette
) {
  const { current } = city;
  const tileW = (w - gap) / 2;
  const tileH = (h - gap) / 2;
  const sr = Math.min(r * 0.85, Math.min(tileW, tileH) * 0.25);

  const roadColor =
    current.roadCondition === 'Standing Water'
      ? palette.warnStatus
      : current.roadCondition === 'Wet'
      ? palette.rainAccent
      : current.roadCondition === 'Damp'
      ? '#2563EB'
      : palette.dryStatus;
  const visStatus =
    current.visibilityKm < 5 ? 'Reduced' : current.visibilityKm < 9 ? 'Moderate' : 'Clear';

  const tiles = [
    { label: 'Road Surface', value: current.roadCondition, detail: `Wipers: ${current.wiperRecommendation}`, valueColor: roadColor },
    { label: 'Visibility', value: formatDistance(current.visibilityKm, units), detail: visStatus, valueColor: palette.textPrimary },
    { label: 'Wind', value: formatSpeed(current.windKmh, units), detail: `${current.windDirection} · Gusts ${formatSpeed(current.windGustKmh, units)}`, valueColor: palette.textPrimary },
    { label: 'Humidity', value: `${current.humidity}%`, detail: `Dew pt ${formatTemp(current.dewPointC, units)}`, valueColor: palette.textPrimary },
  ];

  tiles.forEach((tile, idx) => {
    const col = idx % 2;
    const row = Math.floor(idx / 2);
    const tx = x + col * (tileW + gap);
    const ty = y + row * (tileH + gap);
    drawSurfaceCard(ctx, tx, ty, tileW, tileH, sr, palette);

    const p = Math.min(12, tileH * 0.14);
    const lblSize = Math.max(10, Math.min(12, tileH * 0.13));
    const valSize = Math.max(14, Math.min(22, tileH * 0.24));
    const detSize = Math.max(9.5, Math.min(12, tileH * 0.13));

    ctx.textAlign = 'left';
    ctx.fillStyle = palette.textSecondary;
    ctx.font = `600 ${lblSize}px "Plus Jakarta Sans", sans-serif`;
    ctx.fillText(tile.label, tx + p, ty + p + lblSize * 0.85);

    ctx.fillStyle = tile.valueColor;
    ctx.font = `600 ${valSize}px "Outfit", sans-serif`;
    ctx.fillText(tile.value, tx + p, ty + tileH * 0.57 + valSize * 0.15);

    ctx.fillStyle = palette.textDetail;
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
  units: UnitSystem,
  palette: CarUiPalette
) {
  drawSurfaceCard(ctx, x, y, w, h, r, palette);

  const p = Math.min(15, h * 0.1);
  const left = x + p;
  const right = x + w - p;
  const titleSize = Math.max(13, Math.min(18, h * 0.105));
  const metaSize = Math.max(10, Math.min(12, h * 0.068));

  ctx.fillStyle = palette.textPrimary;
  ctx.font = `600 ${titleSize}px "Outfit", sans-serif`;
  ctx.textAlign = 'left';
  ctx.fillText('Next 5 Hours', left, y + p + titleSize * 0.85);

  ctx.fillStyle = palette.textSecondary;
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
    ctx.fillStyle = palette.slotBg;
    ctx.fill();

    const cx = sx + slotW / 2;
    ctx.textAlign = 'center';
    ctx.fillStyle = palette.textSecondary;
    ctx.font = `500 ${Math.min(11.5, slotH * 0.12)}px "JetBrains Mono", monospace`;
    ctx.fillText(slot.time, cx, slotTop + 16);

    const gSize = Math.min(slotH * 0.3, slotW * 0.54);
    drawWeatherGlyph(ctx, cx, slotTop + slotH * 0.44, gSize, slot.condition, !palette.isDark);

    ctx.fillStyle = palette.textPrimary;
    ctx.font = `600 ${Math.min(16, slotH * 0.18)}px "Outfit", sans-serif`;
    ctx.fillText(formatTemp(slot.tempC, units), cx, slotBottom - 20);

    ctx.fillStyle = palette.rainAccent;
    ctx.font = `600 ${Math.min(11.5, slotH * 0.12)}px "JetBrains Mono", monospace`;
    ctx.fillText(`${slot.rainChance}%`, cx, slotBottom - 6);
  });

  ctx.textAlign = 'left';
  ctx.fillStyle = palette.advisoryText;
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
  tick: number,
  palette: CarUiPalette,
  provider: WeatherProvider,
  rainViewerManifest: RainViewerManifest | null,
  openWeatherConfigured: boolean
) {
  ctx.fillStyle = palette.radarBg;
  ctx.fillRect(0, 0, w, h);

  const cx = w / 2;
  const cy = h / 2;
  const radius = Math.min(w, h) * 0.44;
  const cycle = (tick * 0.22) % 1;
  const offsetMin = Math.round(-30 + cycle * 120);

  const tileResult = drawLiveMapAndRadarTiles(
    ctx,
    w,
    h,
    city.coordinates.lat,
    city.coordinates.lng,
    1.0,
    palette.isDark,
    provider,
    rainViewerManifest,
    offsetMin,
    openWeatherConfigured
  );

  if (!tileResult.drewBasemap) {
    ctx.strokeStyle = palette.radarGrid;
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

    ctx.strokeStyle = palette.radarRoadPrimary;
    ctx.lineWidth = 3;
    ctx.beginPath();
    ctx.moveTo(cx - radius * 0.15, 0);
    ctx.lineTo(cx + radius * 0.18, h);
    ctx.moveTo(0, cy + radius * 0.12);
    ctx.lineTo(w, cy - radius * 0.18);
    ctx.stroke();
  }

  ctx.strokeStyle = palette.radarRing;
  ctx.lineWidth = 1.2;
  ctx.setLineDash([5, 6]);
  ctx.beginPath();
  ctx.arc(cx, cy, radius * 0.42, 0, Math.PI * 2);
  ctx.stroke();
  ctx.beginPath();
  ctx.arc(cx, cy, radius * 0.84, 0, Math.PI * 2);
  ctx.stroke();
  ctx.setLineDash([]);

  const drift = (offsetMin / 60) * radius * 0.65;
  const peak = Math.max(...city.nowcast60m.map((p) => p.mmPerHour), 0);

  if (!tileResult.drewRadar && peak > 0.15) {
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
  ctx.fillStyle = palette.vehicleDiscBg;
  ctx.fill();
  ctx.lineWidth = 2.6;
  ctx.strokeStyle = '#2563EB';
  ctx.stroke();

  ctx.beginPath();
  ctx.moveTo(cx, cy - 6.5);
  ctx.lineTo(cx + 5, cy + 5);
  ctx.lineTo(cx, cy + 2.5);
  ctx.lineTo(cx - 5, cy + 5);
  ctx.closePath();
  ctx.fillStyle = '#2563EB';
  ctx.fill();

  // Floating One UI Radar HUD
  const hudH = 48;
  drawRoundRect(ctx, 14, h - 14 - hudH, w - 28, hudH, 16);
  ctx.fillStyle = palette.hudBg;
  ctx.fill();
  ctx.strokeStyle = palette.hudStroke;
  ctx.lineWidth = 1;
  ctx.stroke();

  const offsetText =
    tileResult.activeFrameTimeLabel ??
    (offsetMin >= -2 && offsetMin <= 2
      ? 'Now'
      : offsetMin > 0
      ? `+${offsetMin} min`
      : `${offsetMin} min`);

  const sourceTag = provider === 'open-meteo' ? 'RainViewer' : 'OpenWeather';

  ctx.textAlign = 'left';
  ctx.fillStyle = palette.textPrimary;
  ctx.font = '600 13px "Outfit", sans-serif';
  ctx.fillText(
    `${sourceTag} · ${city.name} (${city.current.rainSummaryHeadline})`,
    28,
    h - 14 - hudH / 2 + 4.5
  );

  ctx.textAlign = 'right';
  ctx.fillStyle = palette.rainAccent;
  ctx.font = '600 12.5px "JetBrains Mono", monospace';
  ctx.fillText(
    `${offsetText} · ${formatRainRate(city.current.rainRateMmH, units)}`,
    w - 28,
    h - 14 - hudH / 2 + 4.5
  );
}

/** Mirrors OneUiCarSurfaceRenderer.drawRainOutlookDashboard 1:1 on HTML5 Canvas */
function drawRainOutlookCanvas(
  ctx: CanvasRenderingContext2D,
  w: number,
  h: number,
  city: WeatherCityData,
  units: UnitSystem,
  palette: CarUiPalette
) {
  ctx.fillStyle = palette.bg;
  ctx.fillRect(0, 0, w, h);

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

  const title = `${city.name} · 7-Day Rain Outlook`;
  ctx.textAlign = 'left';
  ctx.fillStyle = palette.textPrimary;
  ctx.font = '600 16px "Outfit", sans-serif';
  ctx.fillText(title, left + 4, 36);
  const titleW = ctx.measureText(title).width;
  if (left + titleW + 250 < right) {
    ctx.fillStyle = palette.textSecondary;
    ctx.font = '400 12px "Plus Jakarta Sans", sans-serif';
    ctx.fillText(city.routeCorridor, left + titleW + 14, 36);
  }

  const isWide = totalW >= totalH * 1.05;
  if (isWide) {
    const leftColW = (totalW - gap) * 0.57;
    const rightTopH = (totalH - gap) * 0.56;

    drawSevenDayTempCard(ctx, left, top, leftColW, totalH, corner, city, units, 7, palette);
    drawRainfallVolumeCard(
      ctx,
      left + leftColW + gap,
      top,
      totalW - leftColW - gap,
      rightTopH,
      corner,
      city,
      units,
      palette
    );
    drawOutlookHighlightTiles(
      ctx,
      left + leftColW + gap,
      top + rightTopH + gap,
      totalW - leftColW - gap,
      totalH - rightTopH - gap,
      corner,
      gap * 0.85,
      city,
      units,
      palette
    );
  } else {
    const topH = (totalH - gap) * 0.42;
    drawRainfallVolumeCard(ctx, left, top, totalW, topH, corner, city, units, palette);
    drawSevenDayTempCard(ctx, left, top + topH + gap, totalW, totalH - topH - gap, corner, city, units, 5, palette);
  }
}

function drawSevenDayTempCard(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  w: number,
  h: number,
  r: number,
  city: WeatherCityData,
  units: UnitSystem,
  maxRows: number,
  palette: CarUiPalette
) {
  drawSurfaceCard(ctx, x, y, w, h, r, palette);

  const days = city.daily.slice(0, maxRows);
  if (days.length === 0) return;

  const p = Math.min(14, h * 0.06);
  const left = x + p;
  const right = x + w - p;
  const innerW = right - left;

  const weekLow = Math.min(...days.map((d) => d.lowC));
  const weekHigh = Math.max(...days.map((d) => d.highC));
  const weekSpan = Math.max(1, weekHigh - weekLow);

  const titleSize = Math.max(12, Math.min(16.5, h * 0.045));
  const metaSize = Math.max(10, Math.min(12, h * 0.032));

  const headerY = y + p + titleSize * 0.85;
  ctx.textAlign = 'left';
  ctx.fillStyle = palette.textPrimary;
  ctx.font = `600 ${titleSize}px "Outfit", sans-serif`;
  ctx.fillText('Daily Temperature & Rain', left, headerY);

  ctx.textAlign = 'right';
  ctx.fillStyle = palette.textSecondary;
  ctx.font = `500 ${metaSize}px "JetBrains Mono", monospace`;
  ctx.fillText(
    `Range ${formatTempValue(weekLow, units)}° – ${formatTempValue(weekHigh, units)}°`,
    right,
    headerY
  );

  const rowsTop = headerY + 12;
  const rowsBottom = y + h - p * 0.7;
  const rowH = Math.max(26, (rowsBottom - rowsTop) / days.length);

  const iconColX = left + innerW * 0.31;
  const rainColRight = left + innerW * 0.48;
  const lowColRight = left + innerW * 0.59;
  const barLeft = lowColRight + 8;
  const highColRight = right;
  const barRight = Math.max(barLeft + 30, highColRight - 34);
  const barTrackW = barRight - barLeft;
  const barH = Math.min(6.5, rowH * 0.22);

  days.forEach((day, idx) => {
    const ry = rowsTop + idx * rowH;
    const cy = ry + rowH * 0.5;

    if (idx > 0) {
      ctx.strokeStyle = palette.divider;
      ctx.lineWidth = 1;
      ctx.beginPath();
      ctx.moveTo(left, ry);
      ctx.lineTo(right, ry);
      ctx.stroke();
    }

    const daySize = Math.max(11, Math.min(14.5, rowH * 0.34));
    const subSize = Math.max(9, Math.min(11, rowH * 0.23));

    ctx.textAlign = 'left';
    ctx.fillStyle = palette.textPrimary;
    ctx.font = `600 ${daySize}px "Outfit", sans-serif`;
    ctx.fillText(day.day, left, cy - 1);

    ctx.fillStyle = palette.textSecondary;
    ctx.font = `400 ${subSize}px "Plus Jakarta Sans", sans-serif`;
    ctx.fillText(day.date, left, cy + subSize * 1.15);

    const gSize = Math.min(25, rowH * 0.58);
    drawWeatherGlyph(ctx, iconColX, cy, gSize, day.condition, !palette.isDark);

    ctx.textAlign = 'right';
    ctx.fillStyle = day.rainChance >= 60 ? palette.rainAccent : palette.rainMuted;
    ctx.font = `600 ${Math.max(10, Math.min(13, rowH * 0.3))}px "JetBrains Mono", monospace`;
    ctx.fillText(`${day.rainChance}%`, rainColRight, cy + 4);

    ctx.fillStyle = palette.textSecondary;
    ctx.font = `500 ${Math.max(10.5, Math.min(13.5, rowH * 0.31))}px "JetBrains Mono", monospace`;
    ctx.fillText(`${formatTempValue(day.lowC, units)}°`, lowColRight, cy + 4);

    drawRoundRect(ctx, barLeft, cy - barH / 2, barTrackW, barH, barH / 2);
    ctx.fillStyle = palette.trackBg;
    ctx.fill();

    const segStart = barLeft + ((day.lowC - weekLow) / weekSpan) * barTrackW;
    const segEnd = Math.min(
      barRight,
      Math.max(segStart + barTrackW * 0.14, barLeft + ((day.highC - weekLow) / weekSpan) * barTrackW)
    );
    const barGrad = ctx.createLinearGradient(barLeft, cy, barRight, cy);
    barGrad.addColorStop(0, '#38BDF8');
    barGrad.addColorStop(0.52, '#2563EB');
    barGrad.addColorStop(1, '#F59E0B');
    drawRoundRect(ctx, segStart, cy - barH / 2, segEnd - segStart, barH, barH / 2);
    ctx.fillStyle = barGrad;
    ctx.fill();

    ctx.textAlign = 'right';
    ctx.fillStyle = palette.textPrimary;
    ctx.font = `600 ${Math.max(10.5, Math.min(14, rowH * 0.32))}px "JetBrains Mono", monospace`;
    ctx.fillText(`${formatTempValue(day.highC, units)}°`, highColRight, cy + 4);
  });
}

function drawRainfallVolumeCard(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  w: number,
  h: number,
  r: number,
  city: WeatherCityData,
  units: UnitSystem,
  palette: CarUiPalette
) {
  drawSurfaceCard(ctx, x, y, w, h, r, palette);

  const days = city.daily.slice(0, 7);
  if (days.length === 0) return;

  const p = Math.min(14, h * 0.1);
  const left = x + p;
  const right = x + w - p;
  const totalMm = days.reduce((acc, d) => acc + d.rainTotalMm, 0);
  const maxMm = Math.max(12, ...days.map((d) => d.rainTotalMm));

  const titleSize = Math.max(12, Math.min(16.5, h * 0.09));
  const metaSize = Math.max(10, Math.min(12, h * 0.068));

  const headerY = y + p + titleSize * 0.85;
  ctx.textAlign = 'left';
  ctx.fillStyle = palette.textPrimary;
  ctx.font = `600 ${titleSize}px "Outfit", sans-serif`;
  ctx.fillText('Daily Rainfall Volume', left, headerY);

  ctx.textAlign = 'right';
  ctx.fillStyle = palette.rainAccent;
  ctx.font = `600 ${metaSize}px "JetBrains Mono", monospace`;
  ctx.fillText(`${formatRainAmount(totalMm, units)} week`, right, headerY);

  const chartTop = headerY + 22;
  const chartBottom = Math.max(chartTop + 28, y + h - p - metaSize * 1.45);
  const chartH = chartBottom - chartTop;

  ctx.strokeStyle = palette.guideLine;
  ctx.setLineDash([4, 4]);
  ctx.beginPath();
  ctx.moveTo(left, chartTop + chartH * 0.25);
  ctx.lineTo(right, chartTop + chartH * 0.25);
  ctx.moveTo(left, chartTop + chartH * 0.65);
  ctx.lineTo(right, chartTop + chartH * 0.65);
  ctx.stroke();
  ctx.setLineDash([]);

  const gap = 8;
  const bw = (right - left - gap * (days.length - 1)) / days.length;
  const br = Math.min(6, bw * 0.42);

  days.forEach((day, idx) => {
    const frac = day.rainTotalMm < 0.2 ? 0.09 : Math.min(1, Math.max(0.18, day.rainTotalMm / maxMm));
    const bh = chartH * frac;
    const bx = left + idx * (bw + gap);
    const barTop = chartBottom - bh;

    ctx.fillStyle =
      day.rainTotalMm >= 18
        ? '#F59E0B'
        : day.rainTotalMm >= 8
        ? '#2563EB'
        : day.rainTotalMm >= 0.3
        ? '#38BDF8'
        : palette.dryBar;
    drawRoundRect(ctx, bx, barTop, bw, bh, br);
    ctx.fill();

    if (day.rainTotalMm >= 0.4) {
      const shortVol =
        units === 'imperial'
          ? `${(day.rainTotalMm / 25.4).toFixed(1)}"`
          : `${Math.round(day.rainTotalMm)}`;
      ctx.textAlign = 'center';
      ctx.fillStyle = palette.textDetail;
      ctx.font = `500 ${Math.max(9, Math.min(11, h * 0.055))}px "JetBrains Mono", monospace`;
      ctx.fillText(shortVol, bx + bw / 2, barTop - 5);
    }

    const shortDay = day.day === 'Today' ? 'Tod' : day.day.slice(0, 3);
    ctx.textAlign = 'center';
    ctx.fillStyle = palette.textSecondary;
    ctx.font = `500 ${metaSize}px "JetBrains Mono", monospace`;
    ctx.fillText(shortDay, bx + bw / 2, y + h - p * 0.65);
  });
}

function drawOutlookHighlightTiles(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  w: number,
  h: number,
  r: number,
  gap: number,
  city: WeatherCityData,
  units: UnitSystem,
  palette: CarUiPalette
) {
  const days = city.daily;
  if (days.length === 0) return;

  const wettest = days.reduce((best, d) => (d.rainTotalMm > best.rainTotalMm ? d : best), days[0]);
  const driest = days.reduce(
    (best, d) =>
      d.rainChance * 100 + d.rainTotalMm * 10 < best.rainChance * 100 + best.rainTotalMm * 10
        ? d
        : best,
    days[0]
  );

  const tileW = (w - gap) / 2;
  const subR = Math.min(r * 0.9, Math.min(tileW, h) * 0.24);

  const wetGrad = ctx.createLinearGradient(x, y, x + tileW, y + h);
  wetGrad.addColorStop(0, palette.isDark ? '#1B3B6F' : '#1E56A0');
  wetGrad.addColorStop(1, palette.isDark ? '#13274A' : '#163E75');
  drawRoundRect(ctx, x, y, tileW, h, subR);
  ctx.fillStyle = wetGrad;
  ctx.fill();

  const rx = x + tileW + gap;
  drawSurfaceCard(ctx, rx, y, tileW, h, subR, palette);

  const p = Math.min(12, h * 0.14);
  const lblSize = Math.max(10, Math.min(12, h * 0.11));
  const bigSize = Math.max(14, Math.min(20, h * 0.19));
  const detSize = Math.max(9.5, Math.min(12, h * 0.105));
  const maxChars = Math.max(14, Math.floor((tileW - p * 2) / (detSize * 0.56)));
  const clip = (s: string) => (s.length > maxChars ? `${s.slice(0, maxChars - 1)}…` : s);

  ctx.textAlign = 'left';
  ctx.fillStyle = '#BFDBFE';
  ctx.font = `600 ${lblSize}px "Plus Jakarta Sans", sans-serif`;
  ctx.fillText('Wettest Day', x + p, y + p + lblSize * 0.85);

  ctx.fillStyle = '#FFFFFF';
  ctx.font = `600 ${bigSize}px "Outfit", sans-serif`;
  ctx.fillText(
    `${wettest.day} · ${formatRainAmount(wettest.rainTotalMm, units)}`,
    x + p,
    y + h * 0.55 + bigSize * 0.16
  );

  ctx.fillStyle = '#E0F2FE';
  ctx.font = `400 ${detSize}px "Plus Jakarta Sans", sans-serif`;
  ctx.fillText(clip(`${wettest.rainChance}% · ${wettest.rainWindow}`), x + p, y + h - p * 0.72);

  ctx.fillStyle = palette.dryStatus;
  ctx.font = `600 ${lblSize}px "Plus Jakarta Sans", sans-serif`;
  ctx.fillText('Best Dry Day', rx + p, y + p + lblSize * 0.85);

  ctx.fillStyle = palette.textPrimary;
  ctx.font = `600 ${bigSize}px "Outfit", sans-serif`;
  ctx.fillText(`${driest.day} · ${driest.rainChance}%`, rx + p, y + h * 0.55 + bigSize * 0.16);

  ctx.fillStyle = palette.textDetail;
  ctx.font = `400 ${detSize}px "Plus Jakarta Sans", sans-serif`;
  ctx.fillText(clip(`${driest.conditionLabel} · ${driest.rainWindow}`), rx + p, y + h - p * 0.72);
}

function buildDayRainTimeline(day: DailyForecastItem): DayRainSlot[] {
  if (day.dayRainSlots && day.dayRainSlots.length >= 6) {
    return day.dayRainSlots;
  }
  const hours = [0, 3, 6, 9, 12, 15, 18, 21];
  const labels = ['00:00', '03:00', '06:00', '09:00', '12:00', '15:00', '18:00', '21:00'];

  if (day.rainTotalMm < 0.05 && day.rainChance <= 20) {
    return labels.map((lbl) => ({
      hourLabel: lbl,
      mmPerHour: 0,
      rainChance: Math.max(0, Math.floor(day.rainChance * 0.6)),
    }));
  }

  const w = day.rainWindow.toLowerCase();
  let peakHour = 13.5;
  let spread = 4.8;
  if (w.includes('04:00') || w.includes('before sunrise')) {
    peakHour = 6.0;
    spread = 3.2;
  } else if (w.includes('06:00') || w.includes('morning') || w.includes('am')) {
    peakHour = 8.5;
    spread = 3.8;
  } else if (w.includes('08:00') || w.includes('07:00')) {
    peakHour = 12.0;
    spread = 5.2;
  } else if (w.includes('10:00') || w.includes('11:30')) {
    peakHour = 14.0;
    spread = 4.5;
  } else if (w.includes('12:00') || w.includes('13:00')) {
    peakHour = 15.5;
    spread = 4.2;
  } else if (
    w.includes('14:00') ||
    w.includes('16:00') ||
    w.includes('18:00') ||
    w.includes('evening') ||
    w.includes('late')
  ) {
    peakHour = 19.0;
    spread = 3.8;
  } else if (w.includes('all evening') || w.includes('ending')) {
    peakHour = 18.0;
    spread = 5.0;
  }

  const rawWeights = hours.map((hr) => {
    const diff = (hr - peakHour) / spread;
    return Math.exp(-0.5 * diff * diff);
  });
  const weightSum = Math.max(0.01, rawWeights.reduce((a, b) => a + b, 0));
  const maxWeight = Math.max(0.01, ...rawWeights);

  return hours.map((_, i) => {
    const share = rawWeights[i] / weightSum;
    const rate = day.rainTotalMm <= 0.05 ? 0 : Math.max(0, (day.rainTotalMm * share) / 1.9);
    const norm = Math.min(1, Math.max(0, rawWeights[i] / maxWeight));
    const chance = Math.min(100, Math.max(5, Math.floor(day.rainChance * (0.18 + 0.82 * norm))));
    return {
      hourLabel: labels[i],
      mmPerHour: rate < 0.08 ? 0 : rate,
      rainChance:
        day.rainTotalMm <= 0.05
          ? Math.min(100, Math.max(0, Math.floor(day.rainChance * norm)))
          : chance,
    };
  });
}

function drawDayRainCanvas(
  ctx: CanvasRenderingContext2D,
  w: number,
  h: number,
  city: WeatherCityData,
  units: UnitSystem,
  dayIndex: number,
  palette: CarUiPalette
) {
  ctx.fillStyle = palette.bg;
  ctx.fillRect(0, 0, w, h);

  const days = city.daily;
  if (days.length === 0) return;
  const safeIdx = Math.max(0, Math.min(days.length - 1, dayIndex));
  const day = days[safeIdx];
  const timeline = buildDayRainTimeline(day);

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

  const title = `${city.name} · ${day.day} (${day.date}) Rain`;
  ctx.textAlign = 'left';
  ctx.fillStyle = palette.textPrimary;
  ctx.font = '600 16px "Outfit", sans-serif';
  ctx.fillText(title, left + 4, 36);
  const titleW = ctx.measureText(title).width;
  if (left + titleW + 210 < right) {
    ctx.fillStyle = palette.rainAccent;
    ctx.font = '600 12.5px "JetBrains Mono", monospace';
    ctx.fillText(`Day ${safeIdx + 1} of ${days.length}`, left + titleW + 12, 36);
  }

  // 1) Compact 7-Day Selector Strip
  const stripH = Math.min(40, totalH * 0.14);
  const chipGap = 6;
  const chipW = (totalW - chipGap * (days.length - 1)) / days.length;
  const chipR = Math.min(12, stripH * 0.35);

  days.forEach((d, idx) => {
    const cx = left + idx * (chipW + chipGap);
    const isSelected = idx === safeIdx;
    drawRoundRect(ctx, cx, top, chipW, stripH, chipR);
    ctx.fillStyle = isSelected ? '#2563EB' : palette.cardBg;
    ctx.fill();
    if (!isSelected) {
      ctx.strokeStyle = palette.cardStroke;
      ctx.lineWidth = 1;
      ctx.stroke();
    }

    ctx.textAlign = 'center';
    ctx.fillStyle = isSelected ? '#FFFFFF' : palette.textPrimary;
    ctx.font = `600 ${Math.max(10, Math.min(12.5, stripH * 0.33))}px "Outfit", sans-serif`;
    const shortName = d.day === 'Today' ? 'Today' : d.day.slice(0, 3);
    ctx.fillText(shortName, cx + chipW / 2, top + stripH * 0.46);

    ctx.fillStyle = isSelected ? '#DBEAFE' : d.rainChance >= 50 ? palette.rainAccent : palette.rainMuted;
    ctx.font = `600 ${Math.max(9, Math.min(10.5, stripH * 0.25))}px "JetBrains Mono", monospace`;
    ctx.fillText(`${d.rainChance}%`, cx + chipW / 2, top + stripH - stripH * 0.16);
  });

  // 2) Full-Width Hourly Rain Bar Chart Card
  const remainTop = top + stripH + gap;
  const remainH = Math.max(120, bottom - remainTop);
  const chartHCard = (remainH - gap) * 0.6;
  const chartY = remainTop;
  const metricsY = chartY + chartHCard + gap;
  const metricsH = bottom - metricsY;

  drawSurfaceCard(ctx, left, chartY, totalW, chartHCard, corner, palette);

  const p = Math.min(14, chartHCard * 0.1);
  const cLeft = left + p;
  const cRight = right - p;
  const peakSlot = timeline.reduce(
    (best, s) => (s.mmPerHour > best.mmPerHour ? s : best),
    timeline[0]
  );
  const peakRate = peakSlot?.mmPerHour ?? 0;
  const maxScale = Math.max(6, peakRate);

  const titleSize = Math.max(12.5, Math.min(18, chartHCard * 0.09));
  const metaSize = Math.max(10, Math.min(12.5, chartHCard * 0.065));
  const headerY = chartY + p + titleSize * 0.85;

  const rainHeadline =
    day.rainTotalMm < 0.1 && day.rainChance <= 20
      ? 'No Significant Rain Expected'
      : `${day.conditionLabel} · ${day.rainWindow}`;

  ctx.textAlign = 'left';
  ctx.fillStyle = palette.textPrimary;
  ctx.font = `600 ${titleSize}px "Outfit", sans-serif`;
  ctx.fillText(rainHeadline, cLeft, headerY);

  ctx.textAlign = 'right';
  ctx.fillStyle = palette.rainAccent;
  ctx.font = `600 ${metaSize}px "JetBrains Mono", monospace`;
  ctx.fillText(
    `Peak ${formatRainRate(peakRate, units)} · ${formatRainAmount(day.rainTotalMm, units)}`,
    cRight,
    headerY
  );

  const subY = headerY + metaSize * 1.35;
  ctx.textAlign = 'left';
  ctx.fillStyle = palette.textSecondary;
  ctx.font = `400 ${metaSize}px "Plus Jakarta Sans", sans-serif`;
  ctx.fillText('24-hour rain intensity & probability · 3-hour blocks', cLeft, subY);

  const barsTop = subY + 20;
  const axisBlockH = metaSize * 2.55;
  const barsBottom = Math.max(barsTop + 26, chartY + chartHCard - p - axisBlockH);
  const barsH = barsBottom - barsTop;

  ctx.strokeStyle = palette.guideLine;
  ctx.setLineDash([4, 4]);
  ctx.beginPath();
  ctx.moveTo(cLeft, barsTop + barsH * 0.22);
  ctx.lineTo(cRight, barsTop + barsH * 0.22);
  ctx.moveTo(cLeft, barsTop + barsH * 0.62);
  ctx.lineTo(cRight, barsTop + barsH * 0.62);
  ctx.stroke();
  ctx.setLineDash([]);

  const barGap = 10;
  const bw = (cRight - cLeft - barGap * (timeline.length - 1)) / timeline.length;
  const br = Math.min(8, bw * 0.35);

  timeline.forEach((slot, idx) => {
    const frac =
      slot.mmPerHour < 0.1 ? 0.08 : Math.min(1, Math.max(0.18, slot.mmPerHour / maxScale));
    const bh = barsH * frac;
    const bx = cLeft + idx * (bw + barGap);
    const barTop = barsBottom - bh;

    ctx.fillStyle =
      slot.mmPerHour >= 4.5
        ? '#F59E0B'
        : slot.mmPerHour >= 1.8
        ? '#2563EB'
        : slot.mmPerHour >= 0.1
        ? '#38BDF8'
        : palette.dryBar;
    drawRoundRect(ctx, bx, barTop, bw, bh, br);
    ctx.fill();

    if (slot.mmPerHour >= 0.15) {
      const shortRate =
        units === 'imperial' ? (slot.mmPerHour / 25.4).toFixed(2) : slot.mmPerHour.toFixed(1);
      ctx.textAlign = 'center';
      ctx.fillStyle = palette.textPrimary;
      ctx.font = `600 ${Math.max(9.5, Math.min(11.5, chartHCard * 0.055))}px "JetBrains Mono", monospace`;
      ctx.fillText(shortRate, bx + bw / 2, barTop - 5);
    }

    ctx.textAlign = 'center';
    ctx.fillStyle = palette.textSecondary;
    ctx.font = `500 ${metaSize}px "JetBrains Mono", monospace`;
    ctx.fillText(slot.hourLabel, bx + bw / 2, barsBottom + metaSize * 1.2);

    ctx.fillStyle = slot.rainChance >= 50 ? palette.rainAccent : palette.rainMuted;
    ctx.font = `600 ${Math.max(9.5, Math.min(11.5, chartHCard * 0.055))}px "JetBrains Mono", monospace`;
    ctx.fillText(`${slot.rainChance}%`, bx + bw / 2, barsBottom + metaSize * 2.35);
  });

  // 3) Bottom 4 Dedicated Rain Metric Tiles
  const isWide = totalW >= totalH * 1.05;
  const cols = isWide ? 4 : 2;
  const rows = isWide ? 1 : 2;
  const mGap = gap * 0.85;
  const tileW = (totalW - mGap * (cols - 1)) / cols;
  const tileH = (metricsH - mGap * (rows - 1)) / rows;
  const subR = Math.min(corner * 0.85, Math.min(tileW, tileH) * 0.25);

  const wiperMode =
    peakRate >= 4.5
      ? 'High'
      : peakRate >= 1.6
      ? 'Normal'
      : peakRate >= 0.15
      ? 'Intermittent'
      : 'Off';
  const roadStatus =
    day.rainTotalMm >= 20
      ? 'Standing Water'
      : day.rainTotalMm >= 4
      ? 'Wet Roads'
      : day.rainTotalMm >= 0.3
      ? 'Damp Roads'
      : 'Dry Roads';
  const peakHourText =
    peakRate >= 0.15 && peakSlot ? `Peak at ${peakSlot.hourLabel}` : 'Clear all day';
  const probDesc =
    day.rainChance >= 75
      ? 'High rain risk'
      : day.rainChance >= 40
      ? 'Scattered showers'
      : 'Low rain risk';

  const tiles = [
    {
      label: 'Total Rain',
      value: formatRainAmount(day.rainTotalMm, units),
      detail: day.conditionLabel,
      valColor: '#FFFFFF',
      hero: true,
    },
    {
      label: 'Rain Chance',
      value: `${day.rainChance}%`,
      detail: probDesc,
      valColor: palette.rainAccent,
      hero: false,
    },
    {
      label: 'Rain Window',
      value: day.rainWindow,
      detail: peakHourText,
      valColor: palette.textPrimary,
      hero: false,
    },
    {
      label: 'Wipers & Road',
      value: wiperMode,
      detail: roadStatus,
      valColor: peakRate >= 4.5 ? palette.warnStatus : palette.dryStatus,
      hero: false,
    },
  ];

  tiles.forEach((tile, idx) => {
    const col = idx % cols;
    const row = Math.floor(idx / cols);
    const tx = left + col * (tileW + mGap);
    const ty = metricsY + row * (tileH + mGap);

    if (tile.hero) {
      const heroGrad = ctx.createLinearGradient(tx, ty, tx + tileW, ty + tileH);
      heroGrad.addColorStop(0, palette.isDark ? '#1B3B6F' : '#1E56A0');
      heroGrad.addColorStop(1, palette.isDark ? '#122444' : '#163E75');
      drawRoundRect(ctx, tx, ty, tileW, tileH, subR);
      ctx.fillStyle = heroGrad;
      ctx.fill();
    } else {
      drawSurfaceCard(ctx, tx, ty, tileW, tileH, subR, palette);
    }

    const tp = Math.min(12, tileH * 0.14);
    const lblSize = Math.max(10, Math.min(12, tileH * 0.13));
    const valSize = Math.max(13, Math.min(20, tileH * 0.22));
    const detSize = Math.max(9.5, Math.min(11.5, tileH * 0.13));

    const maxValChars = Math.max(10, Math.floor((tileW - tp * 2) / (valSize * 0.56)));
    const maxDetChars = Math.max(12, Math.floor((tileW - tp * 2) / (detSize * 0.56)));
    const clipVal = (s: string) => (s.length > maxValChars ? `${s.slice(0, maxValChars - 1)}…` : s);
    const clipDet = (s: string) => (s.length > maxDetChars ? `${s.slice(0, maxDetChars - 1)}…` : s);

    ctx.textAlign = 'left';
    ctx.fillStyle = tile.hero ? '#BFDBFE' : palette.textSecondary;
    ctx.font = `600 ${lblSize}px "Plus Jakarta Sans", sans-serif`;
    ctx.fillText(tile.label, tx + tp, ty + tp + lblSize * 0.85);

    ctx.fillStyle = tile.valColor;
    ctx.font = `600 ${valSize}px "Outfit", sans-serif`;
    ctx.fillText(clipVal(tile.value), tx + tp, ty + tileH * 0.57 + valSize * 0.15);

    ctx.fillStyle = tile.hero ? '#E0F2FE' : palette.textDetail;
    ctx.font = `400 ${detSize}px "Plus Jakarta Sans", sans-serif`;
    ctx.fillText(clipDet(tile.detail), tx + tp, ty + tileH - tp * 0.72);
  });
}

function buildDayTempTimeline(day: DailyForecastItem): DayTempSlot[] {
  if (day.dayTempSlots && day.dayTempSlots.length >= 6) {
    return day.dayTempSlots;
  }
  const labels = ['00:00', '03:00', '06:00', '09:00', '12:00', '15:00', '18:00', '21:00'];
  const weights = [0.22, 0.08, 0.0, 0.36, 0.78, 1.0, 0.72, 0.4];
  const span = day.highC - day.lowC;
  const chillOffset =
    day.rainChance >= 70
      ? -2
      : day.condition === 'cloudy' || day.condition === 'fog' || day.rainChance >= 35
      ? -1
      : 0;

  return labels.map((lbl, i) => {
    const temp = Math.round(day.lowC + span * weights[i]);
    const nightExtra = i <= 2 || i === 7 ? -1 : 0;
    const feels = temp + chillOffset + (temp <= 12 ? nightExtra : 0);
    return {
      hourLabel: lbl,
      tempC: temp,
      feelsLikeC: feels,
    };
  });
}

function drawDayTempCanvas(
  ctx: CanvasRenderingContext2D,
  w: number,
  h: number,
  city: WeatherCityData,
  units: UnitSystem,
  dayIndex: number,
  palette: CarUiPalette
) {
  ctx.fillStyle = palette.bg;
  ctx.fillRect(0, 0, w, h);

  const days = city.daily;
  if (days.length === 0) return;
  const safeIdx = Math.max(0, Math.min(days.length - 1, dayIndex));
  const day = days[safeIdx];
  const timeline = buildDayTempTimeline(day);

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

  const title = `${city.name} · ${day.day} (${day.date}) Temp`;
  ctx.textAlign = 'left';
  ctx.fillStyle = palette.textPrimary;
  ctx.font = '600 16px "Outfit", sans-serif';
  ctx.fillText(title, left + 4, 36);
  const titleW = ctx.measureText(title).width;
  if (left + titleW + 210 < right) {
    ctx.fillStyle = palette.warmAccent;
    ctx.font = '600 12.5px "JetBrains Mono", monospace';
    ctx.fillText(`Day ${safeIdx + 1} of ${days.length}`, left + titleW + 12, 36);
  }

  // 1) Compact 7-Day Selector Strip with High / Low
  const stripH = Math.min(40, totalH * 0.14);
  const chipGap = 6;
  const chipW = (totalW - chipGap * (days.length - 1)) / days.length;
  const chipR = Math.min(12, stripH * 0.35);

  days.forEach((d, idx) => {
    const cx = left + idx * (chipW + chipGap);
    const isSelected = idx === safeIdx;
    drawRoundRect(ctx, cx, top, chipW, stripH, chipR);
    ctx.fillStyle = isSelected ? '#D97706' : palette.cardBg;
    ctx.fill();
    if (!isSelected) {
      ctx.strokeStyle = palette.cardStroke;
      ctx.lineWidth = 1;
      ctx.stroke();
    }

    ctx.textAlign = 'center';
    ctx.fillStyle = isSelected ? '#FFFFFF' : palette.textPrimary;
    ctx.font = `600 ${Math.max(10, Math.min(12.5, stripH * 0.33))}px "Outfit", sans-serif`;
    const shortName = d.day === 'Today' ? 'Today' : d.day.slice(0, 3);
    ctx.fillText(shortName, cx + chipW / 2, top + stripH * 0.46);

    ctx.fillStyle = isSelected ? '#FEF3C7' : palette.warmAccent;
    ctx.font = `600 ${Math.max(9, Math.min(10.5, stripH * 0.25))}px "JetBrains Mono", monospace`;
    ctx.fillText(
      `${formatTempValue(d.highC, units)}°/${formatTempValue(d.lowC, units)}°`,
      cx + chipW / 2,
      top + stripH - stripH * 0.16
    );
  });

  // 2) Full-Width 24-Hour Smooth Temperature Curve Card
  const remainTop = top + stripH + gap;
  const remainH = Math.max(120, bottom - remainTop);
  const chartHCard = (remainH - gap) * 0.6;
  const chartY = remainTop;
  const metricsY = chartY + chartHCard + gap;
  const metricsH = bottom - metricsY;

  drawSurfaceCard(ctx, left, chartY, totalW, chartHCard, corner, palette);

  const p = Math.min(14, chartHCard * 0.1);
  const cLeft = left + p;
  const cRight = right - p;

  const feelsMin = Math.min(...timeline.map((s) => s.feelsLikeC));
  const feelsMax = Math.max(...timeline.map((s) => s.feelsLikeC));
  const swingDisplay =
    units === 'imperial' ? Math.round(((day.highC - day.lowC) * 9) / 5) : day.highC - day.lowC;

  const titleSize = Math.max(12.5, Math.min(18, chartHCard * 0.09));
  const metaSize = Math.max(10, Math.min(12.5, chartHCard * 0.065));
  const headerY = chartY + p + titleSize * 0.85;

  ctx.textAlign = 'left';
  ctx.fillStyle = palette.textPrimary;
  ctx.font = `600 ${titleSize}px "Outfit", sans-serif`;
  ctx.fillText(
    `Hourly Temperature · High ${formatTempValue(day.highC, units)}° / Low ${formatTempValue(day.lowC, units)}°`,
    cLeft,
    headerY
  );

  ctx.textAlign = 'right';
  ctx.fillStyle = palette.warmAccent;
  ctx.font = `600 ${metaSize}px "JetBrains Mono", monospace`;
  ctx.fillText(
    `Feels ${formatTempValue(feelsMin, units)}° – ${formatTempValue(feelsMax, units)}° · Swing ${swingDisplay}°`,
    cRight,
    headerY
  );

  const subY = headerY + metaSize * 1.35;
  ctx.textAlign = 'left';
  ctx.fillStyle = palette.textSecondary;
  ctx.font = `400 ${metaSize}px "Plus Jakarta Sans", sans-serif`;
  ctx.fillText('24-hour temperature curve & feels-like · 3-hour blocks', cLeft, subY);

  const plotTop = subY + 24;
  const axisBlockH = metaSize * 2.55;
  const plotBottom = Math.max(plotTop + 28, chartY + chartHCard - p - axisBlockH);
  const plotH = plotBottom - plotTop;

  ctx.strokeStyle = palette.guideLine;
  ctx.setLineDash([4, 4]);
  ctx.beginPath();
  ctx.moveTo(cLeft, plotTop + plotH * 0.15);
  ctx.lineTo(cRight, plotTop + plotH * 0.15);
  ctx.moveTo(cLeft, plotTop + plotH * 0.85);
  ctx.lineTo(cRight, plotTop + plotH * 0.85);
  ctx.stroke();
  ctx.setLineDash([]);

  const minT = day.lowC - 1;
  const maxT = day.highC + 1;
  const spanT = Math.max(4, maxT - minT);
  const insetX = 22;
  const usableW = Math.max(40, cRight - cLeft - insetX * 2);
  const stepX = usableW / Math.max(1, timeline.length - 1);

  const pts = timeline.map((slot, idx) => {
    const px = cLeft + insetX + idx * stepX;
    const norm = Math.max(0, Math.min(1, (slot.tempC - minT) / spanT));
    const py = plotBottom - norm * plotH;
    return { x: px, y: py, slot };
  });

  const isColdDay = day.highC <= 6;
  const lineColor = isColdDay ? '#0284C7' : '#EA580C';
  const fillGrad = ctx.createLinearGradient(0, plotTop, 0, plotBottom);
  if (isColdDay) {
    fillGrad.addColorStop(0, palette.isDark ? 'rgba(56, 189, 248, 0.45)' : 'rgba(2, 132, 199, 0.30)');
    fillGrad.addColorStop(1, 'rgba(56, 189, 248, 0.02)');
  } else {
    fillGrad.addColorStop(0, palette.isDark ? 'rgba(245, 158, 11, 0.46)' : 'rgba(234, 88, 12, 0.30)');
    fillGrad.addColorStop(1, 'rgba(245, 158, 11, 0.02)');
  }

  ctx.beginPath();
  ctx.moveTo(pts[0].x, plotBottom);
  ctx.lineTo(pts[0].x, pts[0].y);
  for (let i = 0; i < pts.length - 1; i++) {
    const midX = (pts[i].x + pts[i + 1].x) * 0.5;
    ctx.bezierCurveTo(midX, pts[i].y, midX, pts[i + 1].y, pts[i + 1].x, pts[i + 1].y);
  }
  ctx.lineTo(pts[pts.length - 1].x, plotBottom);
  ctx.closePath();
  ctx.fillStyle = fillGrad;
  ctx.fill();

  ctx.beginPath();
  ctx.moveTo(pts[0].x, pts[0].y);
  for (let i = 0; i < pts.length - 1; i++) {
    const midX = (pts[i].x + pts[i + 1].x) * 0.5;
    ctx.bezierCurveTo(midX, pts[i].y, midX, pts[i + 1].y, pts[i + 1].x, pts[i + 1].y);
  }
  ctx.strokeStyle = lineColor;
  ctx.lineWidth = 3;
  ctx.lineCap = 'round';
  ctx.lineJoin = 'round';
  ctx.stroke();

  pts.forEach(({ x: px, y: py, slot }) => {
    ctx.beginPath();
    ctx.arc(px, py, 4.8, 0, Math.PI * 2);
    ctx.fillStyle = lineColor;
    ctx.fill();

    ctx.beginPath();
    ctx.arc(px, py, 2.2, 0, Math.PI * 2);
    ctx.fillStyle = palette.cardBg;
    ctx.fill();

    ctx.textAlign = 'center';
    ctx.fillStyle = palette.textPrimary;
    ctx.font = `600 ${Math.max(10, Math.min(12.5, chartHCard * 0.06))}px "JetBrains Mono", monospace`;
    ctx.fillText(`${formatTempValue(slot.tempC, units)}°`, px, py - 9);

    ctx.fillStyle = palette.textSecondary;
    ctx.font = `500 ${metaSize}px "JetBrains Mono", monospace`;
    ctx.fillText(slot.hourLabel, px, plotBottom + metaSize * 1.25);

    ctx.fillStyle = palette.feelsAccent;
    ctx.font = `500 ${Math.max(9, Math.min(11, chartHCard * 0.052))}px "JetBrains Mono", monospace`;
    ctx.fillText(`FL ${formatTempValue(slot.feelsLikeC, units)}°`, px, plotBottom + metaSize * 2.35);
  });

  // 3) Bottom 4 Dedicated Temperature Metric Tiles
  const isWide = totalW >= totalH * 1.05;
  const cols = isWide ? 4 : 2;
  const rows = isWide ? 1 : 2;
  const mGap = gap * 0.85;
  const tileW = (totalW - mGap * (cols - 1)) / cols;
  const tileH = (metricsH - mGap * (rows - 1)) / rows;
  const subR = Math.min(corner * 0.85, Math.min(tileW, tileH) * 0.25);

  const frost =
    day.lowC <= 1
      ? { title: 'Freeze Risk', detail: 'Watch for black ice', color: palette.rainAccent }
      : day.lowC <= 4
      ? { title: 'Cold Bridges', detail: 'Near-frost at dawn', color: '#2563EB' }
      : day.highC >= 26
      ? { title: 'High Heat', detail: 'Heavy cabin AC load', color: palette.warnStatus }
      : { title: 'No Frost Risk', detail: 'Normal tire grip', color: palette.dryStatus };

  const tiles = [
    {
      label: 'Day High',
      value: formatTemp(day.highC, units),
      detail: 'Peak at 15:00',
      valColor: '#FFFFFF',
      hero: true,
    },
    {
      label: 'Overnight Low',
      value: formatTemp(day.lowC, units),
      detail: 'Coldest at 06:00',
      valColor: palette.rainAccent,
      hero: false,
    },
    {
      label: 'Feels Like',
      value: `${formatTempValue(feelsMin, units)}° – ${formatTempValue(feelsMax, units)}°`,
      detail: day.rainChance >= 60 ? 'Damp chill factor' : 'Steady comfort',
      valColor: palette.textPrimary,
      hero: false,
    },
    {
      label: 'Road & Frost',
      value: frost.title,
      detail: frost.detail,
      valColor: frost.color,
      hero: false,
    },
  ];

  tiles.forEach((tile, idx) => {
    const col = idx % cols;
    const row = Math.floor(idx / cols);
    const tx = left + col * (tileW + mGap);
    const ty = metricsY + row * (tileH + mGap);

    if (tile.hero) {
      const warmGrad = ctx.createLinearGradient(tx, ty, tx + tileW, ty + tileH);
      warmGrad.addColorStop(0, palette.isDark ? '#542B12' : '#D97706');
      warmGrad.addColorStop(1, palette.isDark ? '#26150C' : '#B45309');
      drawRoundRect(ctx, tx, ty, tileW, tileH, subR);
      ctx.fillStyle = warmGrad;
      ctx.fill();
    } else {
      drawSurfaceCard(ctx, tx, ty, tileW, tileH, subR, palette);
    }

    const tp = Math.min(12, tileH * 0.14);
    const lblSize = Math.max(10, Math.min(12, tileH * 0.13));
    const valSize = Math.max(13, Math.min(20, tileH * 0.22));
    const detSize = Math.max(9.5, Math.min(11.5, tileH * 0.13));

    const maxValChars = Math.max(10, Math.floor((tileW - tp * 2) / (valSize * 0.56)));
    const maxDetChars = Math.max(12, Math.floor((tileW - tp * 2) / (detSize * 0.56)));
    const clipVal = (s: string) => (s.length > maxValChars ? `${s.slice(0, maxValChars - 1)}…` : s);
    const clipDet = (s: string) => (s.length > maxDetChars ? `${s.slice(0, maxDetChars - 1)}…` : s);

    ctx.textAlign = 'left';
    ctx.fillStyle = tile.hero ? '#FEF3C7' : palette.textSecondary;
    ctx.font = `600 ${lblSize}px "Plus Jakarta Sans", sans-serif`;
    ctx.fillText(tile.label, tx + tp, ty + tp + lblSize * 0.85);

    ctx.fillStyle = tile.valColor;
    ctx.font = `600 ${valSize}px "Outfit", sans-serif`;
    ctx.fillText(clipVal(tile.value), tx + tp, ty + tileH * 0.57 + valSize * 0.15);

    ctx.fillStyle = tile.hero ? '#FEF3C7' : palette.textDetail;
    ctx.font = `400 ${detSize}px "Plus Jakarta Sans", sans-serif`;
    ctx.fillText(clipDet(tile.detail), tx + tp, ty + tileH - tp * 0.72);
  });
}
