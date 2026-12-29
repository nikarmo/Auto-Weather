import { hasLiveData } from '../utils/liveData';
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
  LocateFixed,
  Volume2,
  VolumeX,
  Loader2,
  Move,
  Palette,
  SlidersHorizontal,
  Grid2x2,
  Play,
  Pause,
  Route,
} from 'lucide-react';
import {
  CieloCompactStripWidget,
  CieloForecastWidget,
  CieloSquareTileWidget,
} from './CieloWidgetsPreview';
import type {
  DailyForecastItem,
  DayRainSlot,
  DayTempSlot,
  ImgwRadarManifest,
  RainViewerManifest,
  UnitSystem,
  WeatherCityData,
  WeatherCondition,
  WeatherProvider,
} from '../types/weather';
import {
  formatDistance,
  formatRainAmount,
  formatRainBar,
  formatRainRate,
  formatSpeed,
  formatTemp,
  formatTempValue,
} from '../data/weatherData';
import { drawLiveMapAndRadarTiles } from '../services/radarTiles';
import {
  rainAmountWord,
  tr,
  translateCondition,
  translateDayName,
  translateHourLabel,
  translateRainHeadline,
  translateRainWindow,
  translateRoadCondition,
  translateVisibilityStatus,
  translateWindDir,
  translateWiper,
} from '../i18n/translations';
import { bearingToCompass } from '../utils/weatherFormatters';
import {
  computeDriverBiometAdvice,
  computeStormHailAdvice,
  computeSunGlareAdvice,
} from '../utils/driverInsights';
import {
  buildSampleVoiceAlert,
  evaluateWebInDriveAlert,
  loadVoiceAlertPrefs,
  saveVoiceAlertPrefs,
  speakTtsAlert,
  stopTtsAlert,
  type VoiceAlertPrefs,
  type WebInDriveAlert,
} from '../utils/voiceAlerts';

interface AndroidAutoPreviewViewProps {
  cities: WeatherCityData[];
  activeCity: WeatherCityData;
  units: UnitSystem;
  isDark: boolean;
  provider: WeatherProvider;
  isLocating: boolean;
  isSpeaking?: boolean;
  isGeneratingVoice?: boolean;
  voiceBannerText?: string | null;
  rainViewerManifest: RainViewerManifest | null;
  imgwManifest?: ImgwRadarManifest | null;
  openWeatherConfigured: boolean;
  widgetOpacityPercent?: number;
  onSelectWidgetOpacity?: (percent: number) => void;
  onSelectCity: (cityId: string) => void;
  onUseCurrentLocation: () => void;
  onToggleUnits: () => void;
  onToggleTheme: () => void;
  onSelectProvider: (provider: WeatherProvider) => void;
  onToggleVoice?: () => void;
  onRefreshLocationForVoice?: () => Promise<WeatherCityData | null>;
}

type AAScreen = 'canvas' | 'locations';
type AACanvasMode = 'oneui' | 'highway-hud' | 'day-rain' | 'day-temp' | 'outlook' | 'radar';
type AALayoutMode = 'fullscreen' | 'coolwalk-split' | 'cielo-widgets';
type AAScreenPreset = '1280x480' | '1024x600' | '800x480' | 'auto';
type CieloWallpaperPreset = 'off' | 'sky' | 'sage' | 'amber' | 'violet';

interface CieloPresetSpec {
  id: CieloWallpaperPreset;
  labelEn: string;
  labelPl: string;
  swatch: string;
  accentDark: string;
  accentLight: string;
  neutralBgDark: string;
  neutralSlotDark: string;
  neutralBgLight: string;
  neutralSlotLight: string;
}

const CIELO_PRESETS: CieloPresetSpec[] = [
  {
    id: 'off',
    labelEn: 'Classic',
    labelPl: 'Klasyk',
    swatch: '#475569',
    accentDark: '#38BDF8',
    accentLight: '#0284C7',
    neutralBgDark: '#090C11',
    neutralSlotDark: '#1D2432',
    neutralBgLight: '#EEF2F7',
    neutralSlotLight: '#F1F5F9',
  },
  {
    id: 'sky',
    labelEn: 'Cielo Sky',
    labelPl: 'Niebo',
    swatch: '#38BDF8',
    accentDark: '#7DD3FC',
    accentLight: '#0369A1',
    neutralBgDark: '#0D1726',
    neutralSlotDark: '#182840',
    neutralBgLight: '#E7F1FA',
    neutralSlotLight: '#DCEAF8',
  },
  {
    id: 'sage',
    labelEn: 'Sage',
    labelPl: 'Szałwia',
    swatch: '#34D399',
    accentDark: '#6EE7B7',
    accentLight: '#047857',
    neutralBgDark: '#0D1C17',
    neutralSlotDark: '#172E26',
    neutralBgLight: '#E8F4EE',
    neutralSlotLight: '#DBEDE3',
  },
  {
    id: 'amber',
    labelEn: 'Sand',
    labelPl: 'Piasek',
    swatch: '#F59E0B',
    accentDark: '#FCD34D',
    accentLight: '#B45309',
    neutralBgDark: '#1C160F',
    neutralSlotDark: '#2E2418',
    neutralBgLight: '#F7EFE4',
    neutralSlotLight: '#F0E4D2',
  },
  {
    id: 'violet',
    labelEn: 'Twilight',
    labelPl: 'Zmierzch',
    swatch: '#A78BFA',
    accentDark: '#C4B5FD',
    accentLight: '#6D28D9',
    neutralBgDark: '#151224',
    neutralSlotDark: '#231E3A',
    neutralBgLight: '#F0ECFA',
    neutralSlotLight: '#E5DEF6',
  },
];

function parseHexRgb(hex: string): [number, number, number] {
  const clean = hex.replace('#', '');
  const n = parseInt(clean, 16);
  return [(n >> 16) & 255, (n >> 8) & 255, n & 255];
}

function blendHex(baseHex: string, targetHex: string, ratio: number): string {
  const [r1, g1, b1] = parseHexRgb(baseHex);
  const [r2, g2, b2] = parseHexRgb(targetHex);
  const r = Math.round(r1 + (r2 - r1) * ratio);
  const g = Math.round(g1 + (g2 - g1) * ratio);
  const b = Math.round(b1 + (b2 - b1) * ratio);
  return `#${((1 << 24) + (r << 16) + (g << 8) + b).toString(16).slice(1)}`;
}

function hexToRgba(hex: string, alpha: number): string {
  const [r, g, b] = parseHexRgb(hex);
  return `rgba(${r}, ${g}, ${b}, ${alpha})`;
}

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

function resolveCarPalette(
  isDark: boolean,
  cieloPreset: CieloWallpaperPreset = 'sky'
): CarUiPalette {
  const base: CarUiPalette = isDark
    ? {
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
        dryStatus: '#F8FAFC',
        warnStatus: '#F59E0B',
      }
    : {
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
        dryStatus: '#0F172A',
        warnStatus: '#B45309',
      };

  if (cieloPreset === 'off') return base;
  const spec = CIELO_PRESETS.find((p) => p.id === cieloPreset) ?? CIELO_PRESETS[1];

  if (isDark) {
    const dynBg = blendHex(base.bg, spec.neutralBgDark, 0.45);
    const dynCard = blendHex(blendHex(base.cardBg, spec.neutralSlotDark, 0.36), spec.accentDark, 0.06);
    const dynSlot = blendHex(blendHex(base.slotBg, spec.neutralSlotDark, 0.4), spec.accentDark, 0.09);
    const dynStroke = hexToRgba(blendHex('#FFFFFF', spec.accentDark, 0.52), 0.16);
    return {
      ...base,
      bg: dynBg,
      cardBg: dynCard,
      cardStroke: dynStroke,
      slotBg: dynSlot,
      dryBar: blendHex(base.dryBar, spec.accentDark, 0.16),
      hudBg: hexToRgba(dynCard, 0.92),
      hudStroke: hexToRgba(blendHex('#FFFFFF', spec.accentDark, 0.6), 0.22),
    };
  }

  const dynBg = blendHex(blendHex(base.bg, spec.neutralBgLight, 0.6), spec.accentLight, 0.06);
  const dynSlot = blendHex(blendHex(base.slotBg, spec.neutralSlotLight, 0.6), spec.accentLight, 0.08);
  const dynStroke = hexToRgba(blendHex('#0F172A', spec.accentLight, 0.45), 0.13);
  return {
    ...base,
    bg: dynBg,
    cardStroke: dynStroke,
    slotBg: dynSlot,
    dryBar: blendHex(base.dryBar, spec.accentLight, 0.14),
    hudStroke: hexToRgba(blendHex('#0F172A', spec.accentLight, 0.55), 0.19),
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
  onLightSurface = false,
  isDay = true
) {
  const r = size * 0.5;

  if (condition === 'clear' || condition === 'partly-cloudy') {
    const orbX = condition === 'clear' ? cx : cx + r * 0.34;
    const orbY = condition === 'clear' ? cy : cy - r * 0.28;
    const orbR = condition === 'clear' ? r * 0.55 : r * 0.36;
    if (isDay) {
      const sunGrad = ctx.createLinearGradient(orbX - orbR, orbY - orbR, orbX + orbR, orbY + orbR);
      sunGrad.addColorStop(0, '#FFE169');
      sunGrad.addColorStop(1, '#F59E0B');
      ctx.fillStyle = sunGrad;
      ctx.beginPath();
      ctx.arc(orbX, orbY, orbR, 0, Math.PI * 2);
      ctx.fill();
    } else {
      const deg = Math.PI / 180;
      const mr = condition === 'clear' ? r * 0.66 : r * 0.38;
      const mx = condition === 'clear' ? cx : cx + r * 0.32;
      const my = condition === 'clear' ? cy : cy - r * 0.32;
      const innerCx = mx + mr * 0.44;
      const innerCy = my - mr * 0.32;
      const innerR = mr * 0.84;
      ctx.fillStyle = '#FDE047';
      ctx.beginPath();
      ctx.arc(mx, my, mr, 21.11 * deg, (21.11 + 245.72) * deg, false);
      ctx.arc(innerCx, innerCy, innerR, -126.13 * deg, (-126.13 - 179.8) * deg, true);
      ctx.closePath();
      ctx.fill();
    }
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

  if (condition === 'fog') {
    const stroke = Math.max(1.8, size * 0.068);
    const rgb = onLightSurface ? '100, 116, 139' : '203, 213, 225';
    ctx.lineWidth = stroke;
    ctx.lineCap = 'round';
    const bars: Array<[number, number, number, number]> = [
      [-0.58, 0.58, 0.5, 0.95],
      [-0.44, 0.5, 0.7, 0.78],
      [-0.3, 0.34, 0.9, 0.56],
    ];
    bars.forEach(([x0, x1, yOff, alpha]) => {
      ctx.strokeStyle = `rgba(${rgb}, ${alpha})`;
      ctx.beginPath();
      ctx.moveTo(cx + r * x0, cy + r * yOff);
      ctx.lineTo(cx + r * x1, cy + r * yOff);
      ctx.stroke();
    });
  }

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

  if (condition === 'sleet') {
    ctx.strokeStyle = onLightSurface ? '#0284C7' : '#38BDF8';
    ctx.lineWidth = Math.max(2, size * 0.068);
    ctx.lineCap = 'round';
    [-0.38, 0.38].forEach((ox) => {
      const dx = cx + ox * r;
      const dy = cy + r * 0.46;
      ctx.beginPath();
      ctx.moveTo(dx, dy);
      ctx.lineTo(dx - r * 0.13, dy + r * 0.34);
      ctx.stroke();
    });
    ctx.strokeStyle = onLightSurface ? '#0369A1' : '#E0F2FE';
    ctx.lineWidth = Math.max(1.5, size * 0.055);
    const fr = r * 0.165;
    const fy = cy + r * 0.68;
    for (let arm = 0; arm < 3; arm++) {
      const angle = (arm * Math.PI) / 3;
      const dx = Math.cos(angle) * fr;
      const dy = Math.sin(angle) * fr;
      ctx.beginPath();
      ctx.moveTo(cx - dx, fy - dy);
      ctx.lineTo(cx + dx, fy + dy);
      ctx.stroke();
    }
  }

  if (condition === 'snow') {
    ctx.strokeStyle = onLightSurface ? '#0284C7' : '#E0F2FE';
    ctx.lineWidth = Math.max(1.5, size * 0.052);
    ctx.lineCap = 'round';
    const fr = r * 0.145;
    const centers: Array<[number, number]> = [
      [cx - r * 0.34, cy + r * 0.58],
      [cx, cy + r * 0.72],
      [cx + r * 0.34, cy + r * 0.58],
    ];
    centers.forEach(([fx, fy]) => {
      for (let arm = 0; arm < 3; arm++) {
        const angle = (arm * Math.PI) / 3;
        const dx = Math.cos(angle) * fr;
        const dy = Math.sin(angle) * fr;
        ctx.beginPath();
        ctx.moveTo(fx - dx, fy - dy);
        ctx.lineTo(fx + dx, fy + dy);
        ctx.stroke();
      }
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
  isLocating,
  isSpeaking = false,
  isGeneratingVoice = false,
  voiceBannerText = null,
  rainViewerManifest,
  imgwManifest = null,
  openWeatherConfigured,
  widgetOpacityPercent = 100,
  onSelectWidgetOpacity,
  onSelectCity,
  onUseCurrentLocation,
  onToggleUnits,
  onToggleTheme,
  onSelectProvider,
  onToggleVoice,
  onRefreshLocationForVoice,
}: AndroidAutoPreviewViewProps) {
  const [aaScreen, setAaScreen] = useState<AAScreen>('canvas');
  const [canvasMode, setCanvasMode] = useState<AACanvasMode>('oneui');
  const [autoHighwayEnabled, setAutoHighwayEnabled] = useState<boolean>(() => {
    try {
      return localStorage.getItem('aa_auto_highway_enabled') === '1';
    } catch {
      return false;
    }
  });
  const [autoHighwaySpeedKmh, setAutoHighwaySpeedKmh] = useState<number>(() => {
    try {
      const saved = Number(localStorage.getItem('aa_auto_highway_speed_kmh'));
      return [70, 80, 90, 100, 110, 120].includes(saved) ? saved : 90;
    } catch {
      return 90;
    }
  });
  const [simSpeedKmh, setSimSpeedKmh] = useState<number>(60);
  const autoHudTriggeredRef = useRef<boolean>(false);
  const [voiceAlertPrefs, setVoiceAlertPrefs] = useState<VoiceAlertPrefs>(() =>
    loadVoiceAlertPrefs()
  );
  const [activeInDriveAlert, setActiveInDriveAlert] = useState<WebInDriveAlert | null>(null);
  const spokenAlertIdsRef = useRef<Set<string>>(new Set());
  const alertClearTimerRef = useRef<number | null>(null);

  const showInDriveAlert = (alert: WebInDriveAlert, speak: boolean) => {
    setActiveInDriveAlert(alert);
    if (alertClearTimerRef.current !== null) {
      window.clearTimeout(alertClearTimerRef.current);
    }
    alertClearTimerRef.current = window.setTimeout(() => {
      setActiveInDriveAlert(null);
      alertClearTimerRef.current = null;
    }, 8500);
    if (speak) {
      speakTtsAlert(alert.spokenText);
    }
  };

  useEffect(() => {
    saveVoiceAlertPrefs(voiceAlertPrefs);
  }, [voiceAlertPrefs]);

  useEffect(() => {
    return () => {
      stopTtsAlert();
      if (alertClearTimerRef.current !== null) {
        window.clearTimeout(alertClearTimerRef.current);
      }
    };
  }, []);

  useEffect(() => {
    if (!voiceAlertPrefs.enabled || isLocating) return;
    const candidate = evaluateWebInDriveAlert(activeCity, units, 35, voiceAlertPrefs);
    if (!candidate || spokenAlertIdsRef.current.has(candidate.id)) return;
    spokenAlertIdsRef.current.add(candidate.id);
    showInDriveAlert(candidate, true);
  }, [activeCity, isLocating, units, voiceAlertPrefs]);

  const testingTtsRef = useRef<boolean>(false);
  const handleTestTtsAlert = async () => {
    if (testingTtsRef.current) return;
    testingTtsRef.current = true;
    try {
      let targetCity = activeCity;
      if (onRefreshLocationForVoice) {
        setActiveInDriveAlert({
          id: `locating:${Date.now()}`,
          severity: 1,
          category: 'rainStorm',
          title: tr('Updating location…', 'Aktualizowanie lokalizacji…'),
          detail: tr(
            'Refreshing GPS and live forecast before speaking',
            'Odświeżanie GPS i prognozy przed komunikatem głosowym'
          ),
          spokenText: '',
        });
        targetCity = (await onRefreshLocationForVoice()) ?? activeCity;
      }
      const sample = buildSampleVoiceAlert(targetCity, units, 35, voiceAlertPrefs);
      showInDriveAlert(sample, true);
    } finally {
      testingTtsRef.current = false;
    }
  };

  useEffect(() => {
    try {
      localStorage.setItem('aa_auto_highway_enabled', autoHighwayEnabled ? '1' : '0');
      localStorage.setItem('aa_auto_highway_speed_kmh', String(autoHighwaySpeedKmh));
    } catch {
      // ignore storage errors
    }
  }, [autoHighwayEnabled, autoHighwaySpeedKmh]);

  useEffect(() => {
    if (!autoHighwayEnabled) {
      autoHudTriggeredRef.current = false;
      return;
    }
    const exitThreshold = Math.max(35, autoHighwaySpeedKmh - 20);
    if (simSpeedKmh >= autoHighwaySpeedKmh && canvasMode === 'oneui') {
      autoHudTriggeredRef.current = true;
      setCanvasMode('highway-hud');
    } else if (
      autoHudTriggeredRef.current &&
      simSpeedKmh < exitThreshold &&
      canvasMode === 'highway-hud'
    ) {
      autoHudTriggeredRef.current = false;
      setCanvasMode('oneui');
    }
  }, [autoHighwayEnabled, autoHighwaySpeedKmh, simSpeedKmh, canvasMode]);
  const [layoutMode, setLayoutMode] = useState<AALayoutMode>('fullscreen');
  const [screenPreset, setScreenPreset] = useState<AAScreenPreset>('1024x600');
  const [selectedDayIdx, setSelectedDayIdx] = useState<number>(0);
  const [controlsVisible, setControlsVisible] = useState<boolean>(true);
  const [cieloPreset, setCieloPreset] = useState<CieloWallpaperPreset>('sky');
  const [quickSettingsOpen, setQuickSettingsOpen] = useState<boolean>(false);
  const [radarIsPlaying, setRadarIsPlaying] = useState<boolean>(true);
  const [showBiometOverlay, setShowBiometOverlay] = useState<boolean>(false);

  const canvasRef = useRef<HTMLCanvasElement | null>(null);
  const containerRef = useRef<HTMLDivElement | null>(null);
  const tickRef = useRef<number>(0);
  const hideControlsTimerRef = useRef<number | null>(null);
  const bentoHitboxesRef = useRef<BentoHitboxes>({
    hero: null,
    nowcast: null,
    hourly: null,
    driving: null,
    advisory: null,
    biometTile: null,
  });

  useEffect(() => {
    if (canvasMode !== 'oneui') {
      setShowBiometOverlay(false);
    }
  }, [canvasMode]);

  const wakeControls = () => {
    setControlsVisible(true);
    if (hideControlsTimerRef.current !== null) {
      window.clearTimeout(hideControlsTimerRef.current);
    }
    if (!isSpeaking && !isGeneratingVoice) {
      hideControlsTimerRef.current = window.setTimeout(() => {
        setControlsVisible(false);
        hideControlsTimerRef.current = null;
      }, 4000);
    }
  };

  useEffect(() => {
    wakeControls();
    return () => {
      if (hideControlsTimerRef.current !== null) {
        window.clearTimeout(hideControlsTimerRef.current);
        hideControlsTimerRef.current = null;
      }
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [aaScreen, canvasMode, isSpeaking, isGeneratingVoice]);

  const safeDayIdx =
    activeCity.daily.length > 0 ? selectedDayIdx % activeCity.daily.length : 0;

  // Live animation loop mirroring OneUiCarSurfaceRenderer.kt (adapting to carContext.isDarkMode)
  useEffect(() => {
    if (aaScreen !== 'canvas') return;

    let rafId = 0;
    let lastTs = performance.now();
    const palette = resolveCarPalette(isDark, cieloPreset);

    const render = (now: number) => {
      const dt = (now - lastTs) / 1000;
      lastTs = now;
      if (canvasMode !== 'radar' || radarIsPlaying) {
        tickRef.current = (tickRef.current + dt * 0.7) % 1000;
      }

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
              drawOneUiBento(ctx, w, h, activeCity, units, tickRef.current, palette, 35, bentoHitboxesRef.current);
              if (showBiometOverlay) {
                drawBiometOverlayCard(ctx, w, h, activeCity, units, palette);
              }
            } else if (canvasMode === 'highway-hud') {
              drawHighwayHudCanvas(ctx, w, h, activeCity, units, 35);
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
                openWeatherConfigured,
                imgwManifest,
                35,
                radarIsPlaying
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
    screenPreset,
    safeDayIdx,
    isDark,
    cieloPreset,
    provider,
    rainViewerManifest,
    imgwManifest,
    openWeatherConfigured,
    radarIsPlaying,
    showBiometOverlay,
  ]);

  const handlePrevDay = () => {
    const count = Math.max(1, activeCity.daily.length);
    setSelectedDayIdx((idx) => (idx - 1 + count) % count);
  };

  const handleNextDay = () => {
    const count = Math.max(1, activeCity.daily.length);
    setSelectedDayIdx((idx) => (idx + 1) % count);
  };

  const cycleCanvasMode = (delta: number) => {
    const order: AACanvasMode[] = ['oneui', 'highway-hud', 'day-rain', 'day-temp', 'outlook', 'radar'];
    const idx = order.indexOf(canvasMode);
    const nextIdx = (idx + delta + order.length) % order.length;
    setCanvasMode(order[nextIdx]);
  };

  const handleCanvasClick = (e: MouseEvent<HTMLCanvasElement>) => {
    const rect = e.currentTarget.getBoundingClientRect();
    const clickX = e.clientX - rect.left;
    const clickY = e.clientY - rect.top;

    if (canvasMode === 'highway-hud') {
      setCanvasMode('oneui');
      return;
    }

    if (canvasMode === 'oneui') {
      if (showBiometOverlay) {
        setShowBiometOverlay(false);
        return;
      }
      const hit = (box: BentoRect | null) =>
        box !== null &&
        clickX >= box.x &&
        clickX <= box.x + box.w &&
        clickY >= box.y &&
        clickY <= box.y + box.h;
      const boxes = bentoHitboxesRef.current;
      if (hit(boxes.advisory) || hit(boxes.biometTile)) {
        setShowBiometOverlay(true);
        return;
      }
      if (hit(boxes.hero)) {
        if (cities.length > 1) {
          const idx = Math.max(0, cities.findIndex((c) => c.id === activeCity.id));
          onSelectCity(cities[(idx + 1) % cities.length].id);
        }
        return;
      }
      if (hit(boxes.nowcast)) {
        setCanvasMode('day-rain');
        return;
      }
      if (hit(boxes.hourly)) {
        const hasRain =
          activeCity.current.rainRateMmH >= 0.2 ||
          activeCity.nowcast60m.some((pt) => pt.mmPerHour >= 0.3);
        setCanvasMode(hasRain ? 'day-rain' : 'day-temp');
        return;
      }
      if (hit(boxes.driving)) {
        setCanvasMode('highway-hud');
        return;
      }
      return;
    }

    if (
      (canvasMode !== 'day-rain' && canvasMode !== 'day-temp') ||
      activeCity.daily.length === 0
    ) {
      return;
    }
    const m = createCarMetrics(rect.width, rect.height);
    const pad = Math.max(4, Math.min(m.u(6), Math.min(rect.width, rect.height) * 0.022));
    const top = m.contentTop;
    const totalH = Math.max(160, rect.height - pad - top);
    const stripH = Math.max(42, Math.min(m.u(53), totalH * 0.17));
    if (clickY >= top && clickY <= top + stripH && clickX >= pad && clickX <= rect.width - pad) {
      const stripW = rect.width - pad * 2;
      const idx = Math.floor(((clickX - pad) / stripW) * activeCity.daily.length);
      if (idx >= 0 && idx < activeCity.daily.length) {
        setSelectedDayIdx(idx);
      }
    }
  };

  const selectedDay = activeCity.daily[safeDayIdx];
  const selectedDayLabel = selectedDay ? translateDayName(selectedDay.day) : tr('Day', 'Dzień');
  const themeLabel = isDark ? tr('Night', 'Noc') : tr('Day', 'Dzień');
  const templateStatus =
    aaScreen === 'canvas'
      ? canvasMode === 'oneui'
        ? `NavigationTemplate · ${tr('Forecast', 'Prognoza')} (${themeLabel})`
        : canvasMode === 'highway-hud'
        ? `NavigationTemplate · ${tr('Highway HUD (Low-Glare Night)', 'Tryb Autostrada · Noc')}`
        : canvasMode === 'day-rain'
        ? `NavigationTemplate · ${selectedDayLabel} ${tr('Rain', 'Deszcz')} (${themeLabel})`
        : canvasMode === 'day-temp'
        ? `NavigationTemplate · ${selectedDayLabel} ${tr('Temp', 'Temp.')} (${themeLabel})`
        : canvasMode === 'outlook'
        ? `NavigationTemplate · ${tr('7-Day Outlook', '7 dni')} (${themeLabel})`
        : `NavigationTemplate · ${tr('Live Doppler Radar', 'Radar opadów')} (${themeLabel})`
      : `ListTemplate · ${tr('Saved Places', 'Zapisane miejsca')} (${themeLabel})`;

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
            {tr('Android Auto Car Screen Preview', 'Podgląd ekranu Android Auto')}
          </h2>
          <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5">
            {tr("Live simulation of the native APK's", 'Podgląd na żywo natywnej aplikacji:')}{' '}
            <span className="font-mono">{templateStatus}</span>
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          {/* Quick Canvas Mode Switcher */}
          <div className="flex flex-wrap items-center gap-1 p-1 rounded-[14px] bg-slate-100 dark:bg-white/[0.06]">
            {(
              [
                { id: 'oneui', label: tr('Forecast', 'Prognoza') },
                { id: 'highway-hud', label: tr('Highway HUD', 'Autostrada') },
                { id: 'day-rain', label: tr('Day Rain', 'Deszcz') },
                { id: 'day-temp', label: tr('Day Temp', 'Temp.') },
                { id: 'outlook', label: tr('7-Day Outlook', '7 dni') },
                { id: 'radar', label: tr('Radar', 'Radar') },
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
            <span>{isDark ? tr('Night Mode', 'Tryb nocny') : tr('Day Mode', 'Tryb dzienny')}</span>
          </button>

          {onToggleVoice && (
            <button
              type="button"
              onClick={onToggleVoice}
              className={`min-h-[44px] px-3.5 py-2 rounded-[14px] text-xs font-semibold inline-flex items-center gap-1.5 transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                isSpeaking || isGeneratingVoice
                  ? 'bg-amber-500 hover:bg-amber-600 text-white'
                  : 'bg-blue-600 hover:bg-blue-500 text-white'
              }`}
            >
              {isGeneratingVoice ? (
                <Loader2 className="w-3.5 h-3.5 animate-spin" />
              ) : isSpeaking ? (
                <VolumeX className="w-3.5 h-3.5" />
              ) : (
                <Volume2 className="w-3.5 h-3.5" />
              )}
              <span>
                {isGeneratingVoice
                  ? tr('Gemini…', 'Gemini…')
                  : isSpeaking
                  ? tr('Stop Briefing', 'Zatrzymaj głos')
                  : tr('Speak Forecast', 'Czytaj prognozę')}
              </span>
            </button>
          )}

          {/* Head-Unit Resolution Preset Switcher */}
          <div className="flex flex-wrap items-center gap-1 p-1 rounded-[14px] bg-slate-100 dark:bg-white/[0.06]">
            {(
              [
                { id: '1280x480', label: '1280×480' },
                { id: '1024x600', label: '1024×600' },
                { id: '800x480', label: '800×480' },
                { id: 'auto', label: 'Auto' },
              ] as const
            ).map((preset) => (
              <button
                key={preset.id}
                type="button"
                onClick={() => setScreenPreset(preset.id)}
                className={`min-h-[38px] px-2.5 py-1.5 rounded-[10px] text-xs font-mono font-semibold transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                  screenPreset === preset.id
                    ? 'bg-blue-600 text-white'
                    : 'text-slate-600 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white'
                }`}
              >
                {preset.label}
              </button>
            ))}
          </div>

          {/* Head-Unit Screen Layout Switcher (the side columns it controls need a wider screen) */}
          <div className="hidden md:flex flex-wrap items-center gap-1 p-1 rounded-[14px] bg-slate-100 dark:bg-white/[0.06]">
            <button
              type="button"
              onClick={() => setLayoutMode('cielo-widgets')}
              className={`min-h-[38px] px-3 py-1.5 rounded-[10px] text-xs font-semibold inline-flex items-center gap-1.5 transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                layoutMode === 'cielo-widgets'
                  ? 'bg-blue-600 text-white'
                  : 'text-slate-600 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white'
              }`}
            >
              <Grid2x2 className="w-3.5 h-3.5" />
              <span>{tr('Cielo Widgets', 'Widżety Cielo')}</span>
            </button>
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
              <span>{tr('Coolwalk Split', 'Podział Coolwalk')}</span>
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
              <span>{tr('Full Car Screen', 'Pełny ekran')}</span>
            </button>
          </div>

          {/* Cielo Material 3 Dynamic Wallpaper Palette Switcher */}
          <div className="flex items-center gap-1.5 px-2.5 py-1.5 rounded-[14px] bg-slate-100 dark:bg-white/[0.06]">
            <Palette className="w-3.5 h-3.5 text-slate-500 dark:text-slate-400 shrink-0" />
            <span className="text-[11px] font-semibold text-slate-600 dark:text-slate-300 mr-0.5 whitespace-nowrap">
              Cielo M3
            </span>
            {CIELO_PRESETS.map((preset) => {
              const active = cieloPreset === preset.id;
              const swatchClass =
                preset.id === 'sky'
                  ? 'bg-sky-400'
                  : preset.id === 'sage'
                  ? 'bg-emerald-400'
                  : preset.id === 'amber'
                  ? 'bg-amber-500'
                  : preset.id === 'violet'
                  ? 'bg-violet-400'
                  : 'bg-slate-500';
              return (
                <button
                  key={preset.id}
                  type="button"
                  onClick={() => setCieloPreset(preset.id)}
                  title={tr(preset.labelEn, preset.labelPl)}
                  aria-label={tr(`Cielo wallpaper theme: ${preset.labelEn}`, `Paleta tapety Cielo: ${preset.labelPl}`)}
                  className={`w-6 h-6 rounded-full flex items-center justify-center transition-transform cursor-pointer ${
                    active
                      ? 'ring-2 ring-blue-500 ring-offset-2 ring-offset-white dark:ring-offset-[#151A23] scale-105'
                      : 'opacity-75 hover:opacity-100'
                  }`}
                >
                  <span className={`w-4 h-4 rounded-full block ${swatchClass}`} />
                </button>
              );
            })}
          </div>
        </div>

        {/* Auto Highway HUD Speed Threshold Bar (mirrors Phone Settings) */}
        <div className="w-full pt-3 mt-1 border-t border-slate-200/70 dark:border-white/[0.06] flex flex-wrap items-center justify-between gap-3">
          <div className="flex flex-wrap items-center gap-2.5">
            <button
              type="button"
              onClick={() => setAutoHighwayEnabled((v) => !v)}
              className={`min-h-[36px] px-3 py-1.5 rounded-[12px] text-xs font-semibold inline-flex items-center gap-1.5 transition-colors cursor-pointer ${
                autoHighwayEnabled
                  ? 'bg-blue-600 text-white'
                  : 'bg-slate-100 dark:bg-white/[0.06] text-slate-700 dark:text-slate-300 hover:bg-slate-200 dark:hover:bg-white/[0.12]'
              }`}
            >
              <Route className="w-3.5 h-3.5" />
              <span>
                {tr('Auto Highway HUD', 'Auto-tryb Autostrada')}:{' '}
                {autoHighwayEnabled ? tr('ON', 'WŁ') : tr('OFF', 'WYŁ')}
              </span>
            </button>

            <div className="flex flex-wrap items-center gap-1 p-1 rounded-[12px] bg-slate-100 dark:bg-white/[0.06]">
              <span className="px-2 text-[11px] font-medium text-slate-500 dark:text-slate-400">
                {tr('Threshold', 'Próg')}:
              </span>
              {[70, 80, 90, 100, 110, 120].map((spd) => {
                const active = autoHighwaySpeedKmh === spd;
                const lbl =
                  units === 'imperial' ? `${Math.round(spd * 0.621371)} mph` : `${spd}`;
                return (
                  <button
                    key={spd}
                    type="button"
                    onClick={() => setAutoHighwaySpeedKmh(spd)}
                    className={`min-h-[30px] px-2.5 rounded-[8px] text-[11px] font-mono font-semibold transition-colors cursor-pointer ${
                      active
                        ? 'bg-blue-600 text-white'
                        : 'text-slate-600 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white'
                    }`}
                  >
                    {lbl}
                  </button>
                );
              })}
              {units === 'metric' && (
                <span className="pr-2 pl-0.5 text-[11px] text-slate-500 dark:text-slate-400">
                  km/h
                </span>
              )}
            </div>
          </div>

          {autoHighwayEnabled && (
            <div className="flex flex-wrap items-center gap-2.5 text-xs text-slate-600 dark:text-slate-300">
              <span className="whitespace-nowrap">
                {tr('Test GPS speed', 'Test prędkości')}:{' '}
                <strong className="font-mono text-sky-600 dark:text-sky-400">
                  {formatSpeed(simSpeedKmh, units)}
                </strong>
              </span>
              <input
                type="range"
                min={0}
                max={140}
                step={5}
                value={simSpeedKmh}
                onChange={(e) => setSimSpeedKmh(Number(e.target.value))}
                aria-label={tr('Simulated GPS speed', 'Symulowana prędkość GPS')}
                className="w-28 min-w-0 accent-blue-600 cursor-pointer"
              />
            </div>
          )}
        </div>

        {/* In-Drive Voice Alerts (TTS) Control Bar (mirrors Phone Settings) */}
        <div className="w-full pt-3 mt-1 border-t border-slate-200/70 dark:border-white/[0.06] flex flex-wrap items-center justify-between gap-2.5">
          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={() =>
                setVoiceAlertPrefs((prev) => ({ ...prev, enabled: !prev.enabled }))
              }
              className={`min-h-[36px] px-3 py-1.5 rounded-[12px] text-xs font-semibold inline-flex items-center gap-1.5 transition-colors cursor-pointer ${
                voiceAlertPrefs.enabled
                  ? 'bg-blue-600 text-white'
                  : 'bg-slate-100 dark:bg-white/[0.06] text-slate-700 dark:text-slate-300 hover:bg-slate-200 dark:hover:bg-white/[0.12]'
              }`}
            >
              {voiceAlertPrefs.enabled ? (
                <Volume2 className="w-3.5 h-3.5" />
              ) : (
                <VolumeX className="w-3.5 h-3.5" />
              )}
              <span>
                {tr('Voice Alerts (TTS)', 'Alerty głosowe (TTS)')}:{' '}
                {voiceAlertPrefs.enabled ? tr('ON', 'WŁ') : tr('OFF', 'WYŁ')}
              </span>
            </button>

            {voiceAlertPrefs.enabled && (
              <div className="flex flex-wrap items-center gap-1 p-1 rounded-[12px] bg-slate-100 dark:bg-white/[0.06]">
                {(
                  [
                    ['rainStorm', tr('Rain / Storm', 'Opady / Burza')],
                    ['roadWind', tr('Ice / Wind', 'Lód / Wiatr')],
                    ['biometSmog', tr('Biomet / Smog', 'Biomet / Smog')],
                  ] as const
                ).map(([key, label]) => {
                  const active = voiceAlertPrefs[key];
                  return (
                    <button
                      key={key}
                      type="button"
                      onClick={() =>
                        setVoiceAlertPrefs((prev) => ({ ...prev, [key]: !prev[key] }))
                      }
                      className={`min-h-[30px] px-2.5 rounded-[8px] text-[11px] font-semibold transition-colors cursor-pointer ${
                        active
                          ? 'bg-blue-600 text-white'
                          : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-white'
                      }`}
                    >
                      {label}
                    </button>
                  );
                })}
              </div>
            )}
          </div>

          {voiceAlertPrefs.enabled && (
            <button
              type="button"
              onClick={handleTestTtsAlert}
              className="min-h-[36px] px-3 py-1.5 rounded-[12px] text-xs font-semibold inline-flex items-center gap-1.5 bg-sky-500/15 text-sky-700 dark:text-sky-300 hover:bg-sky-500/25 transition-colors cursor-pointer"
            >
              <Play className="w-3.5 h-3.5" />
              <span>{tr('Test TTS', 'Przetestuj TTS')}</span>
            </button>
          )}
        </div>
      </section>

      {/* Realistic Android Auto Cielo 7-Inch / Ultrawide 1280×480 Head-Unit Simulator Frame */}
      <div className="w-full overflow-x-auto pb-1">
        <div
          className={`mx-auto rounded-[32px] bg-[#04060A] p-1.5 sm:p-4 border border-slate-800/90 shadow-2xl transition-[max-width] duration-200 ${
            screenPreset === '1280x480'
              ? 'w-[1312px]'
              : screenPreset === '800x480'
              ? 'w-full max-w-[832px]'
              : screenPreset === '1024x600'
              ? 'w-full max-w-[1056px]'
              : 'w-full'
          }`}
        >
          <div
            className={`relative w-full rounded-[24px] overflow-hidden flex transition-[height] duration-200 ${
              isDark ? 'bg-[#080B10]' : 'bg-[#DFE7F2]'
            } ${
              screenPreset === '800x480' || screenPreset === '1280x480'
                ? 'h-[480px]'
                : screenPreset === '1024x600'
                ? 'h-[560px] sm:h-[600px]'
                : 'h-[520px] sm:h-[560px]'
            }`}
          >
            {/* Android Auto Cielo Left Taskbar Dock (adapts to system-wide Light / Dark Mode + Quick Settings trigger) */}
            <div
              className={`${
                screenPreset === '800x480' || screenPreset === '1280x480' ? 'w-[48px] sm:w-[54px]' : 'w-[48px] sm:w-[62px]'
              } shrink-0 border-r py-3.5 flex flex-col items-center justify-between select-none transition-colors ${
                isDark
                  ? 'bg-[#0B0F17] border-white/[0.07]'
                  : 'bg-[#F5F8FC] border-slate-900/10'
              }`}
            >
              <button
                type="button"
                onClick={() => setQuickSettingsOpen((open) => !open)}
                title={tr('Open Cielo Quick Settings', 'Otwórz szybkie ustawienia Cielo')}
                className={`flex flex-col items-center gap-0.5 px-1.5 py-1.5 rounded-[14px] transition-colors cursor-pointer ${
                  quickSettingsOpen
                    ? 'bg-blue-600 text-white'
                    : isDark
                    ? 'hover:bg-white/10 text-white/90'
                    : 'hover:bg-slate-900/8 text-slate-900'
                }`}
              >
                <span className="font-display text-xs font-semibold tabular-nums">
                  11:37
                </span>
                <span
                  className={`text-[9px] font-semibold flex items-center gap-0.5 ${
                    quickSettingsOpen
                      ? 'text-sky-100'
                      : isDark
                      ? 'text-slate-400'
                      : 'text-slate-500'
                  }`}
                >
                  5G · 86%
                </span>
              </button>

            <div className="flex flex-col items-center gap-3">
              <div
                className={`w-10 h-10 rounded-full flex items-center justify-center ${
                  isDark ? 'bg-sky-500/20 text-sky-400' : 'bg-sky-500/15 text-sky-700'
                }`}
              >
                <Navigation className="w-4 h-4" />
              </div>
              <div
                className={`w-10 h-10 rounded-full flex items-center justify-center ${
                  isDark ? 'bg-emerald-500/20 text-emerald-400' : 'bg-emerald-500/15 text-emerald-700'
                }`}
              >
                <Music className="w-4 h-4" />
              </div>
              <div
                className={`w-10 h-10 rounded-full flex items-center justify-center ${
                  isDark ? 'bg-green-500/20 text-green-400' : 'bg-green-500/15 text-green-700'
                }`}
              >
                <Phone className="w-4 h-4" />
              </div>
              {/* Active Auto Weather App Icon */}
              <button
                type="button"
                onClick={() => setAaScreen('canvas')}
                title="Auto Weather"
                className="w-11 h-11 rounded-[14px] bg-gradient-to-br from-[#1E63B8] to-[#0E2448] ring-2 ring-sky-400 flex items-center justify-center shadow-md cursor-pointer"
              >
                <img
                  src="./icon.svg"
                  alt="Auto Weather"
                  className="w-8 h-8 rounded-lg"
                />
              </button>
            </div>

            <div
              className={`flex flex-col items-center gap-3 ${
                isDark ? 'text-slate-400' : 'text-slate-600'
              }`}
            >
              <Mic className="w-4 h-4" />
              <button
                type="button"
                onClick={() => setQuickSettingsOpen((open) => !open)}
                aria-label={tr('Toggle Cielo Quick Settings', 'Przełącz szybkie ustawienia Cielo')}
                className={`w-8 h-8 rounded-full flex items-center justify-center cursor-pointer transition-colors ${
                  isDark ? 'hover:bg-white/10' : 'hover:bg-slate-900/8'
                }`}
              >
                <LayoutGrid className="w-4 h-4" />
              </button>
            </div>
          </div>

          {/* Cielo Quick Settings Overlay (toggled from dock clock/status pill) */}
          {quickSettingsOpen && (
            <div
              className={`absolute left-2 right-2 sm:left-[72px] sm:right-auto top-3 z-30 sm:w-64 rounded-[22px] p-3.5 border shadow-2xl backdrop-blur-xl flex flex-col gap-2.5 ${
                isDark
                  ? 'bg-[#121824]/95 border-white/15 text-white'
                  : 'bg-white/95 border-slate-900/12 text-slate-900'
              }`}
            >
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-1.5 text-xs font-semibold">
                  <SlidersHorizontal className="w-3.5 h-3.5 text-blue-500" />
                  <span>{tr('Cielo Quick Settings', 'Szybkie ustawienia Cielo')}</span>
                </div>
                <button
                  type="button"
                  onClick={() => setQuickSettingsOpen(false)}
                  className={`text-[11px] font-semibold px-2 py-0.5 rounded-lg cursor-pointer ${
                    isDark ? 'bg-white/10 hover:bg-white/20' : 'bg-slate-900/8 hover:bg-slate-900/15'
                  }`}
                >
                  {tr('Done', 'Gotowe')}
                </button>
              </div>
              <div className="grid grid-cols-2 gap-2">
                <button
                  type="button"
                  onClick={onToggleTheme}
                  className={`rounded-[14px] px-3 py-2.5 text-left text-xs font-semibold flex items-center gap-2 cursor-pointer transition-colors ${
                    !isDark
                      ? 'bg-blue-600 text-white'
                      : 'bg-white/10 hover:bg-white/16 text-white'
                  }`}
                >
                  {isDark ? <Moon className="w-4 h-4 text-sky-300" /> : <Sun className="w-4 h-4 text-amber-200" />}
                  <span>{isDark ? tr('Dark', 'Ciemny') : tr('Light', 'Jasny')}</span>
                </button>
                <button
                  type="button"
                  onClick={onToggleUnits}
                  className={`rounded-[14px] px-3 py-2.5 text-left text-xs font-semibold flex items-center justify-between cursor-pointer transition-colors ${
                    isDark
                      ? 'bg-white/10 hover:bg-white/16 text-white'
                      : 'bg-slate-900/8 hover:bg-slate-900/12 text-slate-900'
                  }`}
                >
                  <span>{tr('Units', 'Jednostki')}</span>
                  <span className="font-mono">{units === 'metric' ? '°C' : '°F'}</span>
                </button>
              </div>
              <div className="flex items-center justify-between pt-1">
                <span className={`text-[11px] font-medium ${isDark ? 'text-slate-400' : 'text-slate-600'}`}>
                  {tr('Wallpaper Accent', 'Akcent tapety')}
                </span>
                <div className="flex items-center gap-1.5">
                  {CIELO_PRESETS.map((preset) => {
                    const swatchClass =
                      preset.id === 'sky'
                        ? 'bg-sky-400'
                        : preset.id === 'sage'
                        ? 'bg-emerald-400'
                        : preset.id === 'amber'
                        ? 'bg-amber-500'
                        : preset.id === 'violet'
                        ? 'bg-violet-400'
                        : 'bg-slate-500';
                    return (
                      <button
                        key={preset.id}
                        type="button"
                        onClick={() => setCieloPreset(preset.id)}
                        className={`w-5 h-5 rounded-full flex items-center justify-center cursor-pointer ${
                          cieloPreset === preset.id ? 'ring-2 ring-blue-500' : 'opacity-70 hover:opacity-100'
                        }`}
                      >
                        <span className={`w-3.5 h-3.5 rounded-full block ${swatchClass}`} />
                      </button>
                    );
                  })}
                </div>
              </div>
            </div>
          )}

          {/* Primary Android Auto App Viewport + Optional Coolwalk Map / Cielo Widgets Side Column */}
          <div
            className={`flex-1 min-w-0 p-1 sm:p-2.5 flex gap-2.5 transition-colors ${
              isDark ? 'bg-[#05070B]' : 'bg-[#DFE7F2]'
            }`}
          >
            {/* Main One UI Weather Android Auto Surface Window */}
            <div
              ref={containerRef}
              onMouseMove={wakeControls}
              onClick={wakeControls}
              onTouchStart={wakeControls}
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
                      canvasMode === 'oneui' ||
                      canvasMode === 'highway-hud' ||
                      canvasMode === 'day-rain' ||
                      canvasMode === 'day-temp'
                        ? 'cursor-pointer'
                        : ''
                    }`}
                  />

                  {/* Simulated Android Auto Floating 4-Button NavigationTemplate ActionStrip */}
                  <div
                    className={`absolute z-20 flex items-center rounded-[16px] backdrop-blur-md border shadow-lg transition-opacity duration-300 ${
                      controlsVisible || isSpeaking || isGeneratingVoice
                        ? 'opacity-100 pointer-events-auto'
                        : 'opacity-0 pointer-events-none'
                    } ${
                      screenPreset === '800x480' || screenPreset === '1280x480'
                        ? 'right-1.5 sm:right-2.5 top-2 gap-0.5 sm:gap-1 px-1 sm:px-1.5 py-1'
                        : 'right-1.5 sm:right-3.5 top-2 sm:top-3.5 gap-0.5 sm:gap-1.5 px-1 sm:px-2 py-1 sm:py-1.5 rounded-[18px]'
                    } ${stripShell}`}
                  >
                    {canvasMode === 'day-rain' || canvasMode === 'day-temp' ? (
                      <>
                        <button
                          type="button"
                          onClick={() => setCanvasMode('oneui')}
                          className={`min-h-[38px] px-2 sm:px-3.5 rounded-[13px] text-xs font-semibold transition-colors whitespace-nowrap cursor-pointer ${stripPrimaryBtn}`}
                        >
                          {tr('Forecast', 'Prognoza')}
                        </button>
                        <button
                          type="button"
                          onClick={handlePrevDay}
                          title={tr('Previous Day', 'Poprzedni dzień')}
                          aria-label={tr('Previous Day', 'Poprzedni dzień')}
                          className={`w-9 h-9 rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${stripIconBtn}`}
                        >
                          <ChevronLeft className="w-4 h-4" />
                        </button>
                        <button
                          type="button"
                          onClick={handleNextDay}
                          title={tr('Next Day', 'Następny dzień')}
                          aria-label={tr('Next Day', 'Następny dzień')}
                          className={`w-9 h-9 rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${stripIconBtn}`}
                        >
                          <ChevronRight className="w-4 h-4" />
                        </button>
                        {canvasMode === 'day-rain' ? (
                          <button
                            type="button"
                            onClick={() => setCanvasMode('day-temp')}
                            title={tr('Switch to Chosen Day Temperature', 'Przełącz na temperaturę dnia')}
                            aria-label={tr('Switch to Chosen Day Temperature', 'Przełącz na temperaturę dnia')}
                            className={`w-9 h-9 rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${stripTempIconBtn}`}
                          >
                            <Thermometer className="w-4 h-4" />
                          </button>
                        ) : (
                          <button
                            type="button"
                            onClick={() => setCanvasMode('day-rain')}
                            title={tr('Switch to Chosen Day Rain', 'Przełącz na opady dnia')}
                            aria-label={tr('Switch to Chosen Day Rain', 'Przełącz na opady dnia')}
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
                          className={`min-h-[38px] px-2 sm:px-3.5 rounded-[13px] text-xs font-semibold transition-colors whitespace-nowrap cursor-pointer ${stripPrimaryBtn}`}
                        >
                          Radar
                        </button>
                        <button
                          type="button"
                          onClick={() => setCanvasMode('day-rain')}
                          title={tr('Chosen Day Rain Tab', 'Opady wybranego dnia')}
                          aria-label={tr('Open Chosen Day Rain Tab', 'Otwórz opady wybranego dnia')}
                          className={`w-9 h-9 rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${stripRainIconBtn}`}
                        >
                          <Droplets className="w-4 h-4" />
                        </button>
                        <button
                          type="button"
                          onClick={() => setCanvasMode('outlook')}
                          title={tr('7-Day Visual Rain Outlook', 'Prognoza 7-dniowa')}
                          aria-label={tr('Open 7-Day Visual Rain Outlook', 'Otwórz prognozę 7-dniową')}
                          className={`w-9 h-9 rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${stripIconBtn}`}
                        >
                          <Calendar className="w-4 h-4" />
                        </button>
                        <button
                          type="button"
                          onClick={() => setAaScreen('locations')}
                          title={tr('Current Location & Saved Places', 'Bieżąca lokalizacja i zapisane miejsca')}
                          aria-label={tr('Open Current Location & Saved Places', 'Otwórz zapisane miejsca')}
                          className={`w-9 h-9 rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${stripIconBtn}`}
                        >
                          <MapPin className="w-4 h-4" />
                        </button>
                      </>
                    ) : canvasMode === 'highway-hud' ? (
                      <>
                        <button
                          type="button"
                          onClick={() => setCanvasMode('oneui')}
                          className={`min-h-[38px] px-2 sm:px-3.5 rounded-[13px] text-xs font-semibold transition-colors whitespace-nowrap cursor-pointer ${stripPrimaryBtn}`}
                        >
                          {tr('Forecast', 'Prognoza')}
                        </button>
                        <button
                          type="button"
                          onClick={() => setCanvasMode('radar')}
                          title={tr('Live Doppler Radar', 'Radar opadów')}
                          aria-label={tr('Open Live Doppler Radar', 'Otwórz radar opadów')}
                          className={`w-9 h-9 rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${stripRainIconBtn}`}
                        >
                          <Droplets className="w-4 h-4" />
                        </button>
                        <button
                          type="button"
                          onClick={() => setCanvasMode('outlook')}
                          title={tr('7-Day Visual Rain Outlook', 'Prognoza 7-dniowa')}
                          aria-label={tr('Open 7-Day Visual Rain Outlook', 'Otwórz prognozę 7-dniową')}
                          className={`w-9 h-9 rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${stripIconBtn}`}
                        >
                          <Calendar className="w-4 h-4" />
                        </button>
                        <button
                          type="button"
                          onClick={() => setAaScreen('locations')}
                          title={tr('Current Location & Saved Places', 'Bieżąca lokalizacja i zapisane miejsca')}
                          aria-label={tr('Open Saved Places', 'Otwórz zapisane miejsca')}
                          className={`w-9 h-9 rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${stripIconBtn}`}
                        >
                          <MapPin className="w-4 h-4" />
                        </button>
                      </>
                    ) : (
                      <>
                        <button
                          type="button"
                          onClick={() => setCanvasMode('oneui')}
                          className={`min-h-[38px] px-2 sm:px-3.5 rounded-[13px] text-xs font-semibold transition-colors whitespace-nowrap cursor-pointer ${stripPrimaryBtn}`}
                        >
                          {tr('Forecast', 'Prognoza')}
                        </button>
                        {canvasMode === 'radar' ? (
                          <button
                            type="button"
                            onClick={() => setRadarIsPlaying((p) => !p)}
                            title={radarIsPlaying ? tr('Pause Radar', 'Wstrzymaj radar') : tr('Play Radar', 'Odtwórz radar')}
                            aria-label={radarIsPlaying ? tr('Pause Radar', 'Wstrzymaj radar') : tr('Play Radar', 'Odtwórz radar')}
                            className={`w-9 h-9 rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${stripRainIconBtn}`}
                          >
                            {radarIsPlaying ? <Pause className="w-4 h-4" /> : <Play className="w-4 h-4" />}
                          </button>
                        ) : (
                          <button
                            type="button"
                            onClick={() => setCanvasMode('day-rain')}
                            title={tr('Chosen Day Rain Tab', 'Opady wybranego dnia')}
                            aria-label={tr('Open Chosen Day Rain Tab', 'Otwórz opady wybranego dnia')}
                            className={`w-9 h-9 rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${stripRainIconBtn}`}
                          >
                            <Droplets className="w-4 h-4" />
                          </button>
                        )}
                        <button
                          type="button"
                          onClick={() => setCanvasMode('day-temp')}
                          title={tr('Chosen Day Temperature Tab', 'Temperatura wybranego dnia')}
                          aria-label={tr('Open Chosen Day Temperature Tab', 'Otwórz temperaturę wybranego dnia')}
                          className={`w-9 h-9 rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${stripTempIconBtn}`}
                        >
                          <Thermometer className="w-4 h-4" />
                        </button>
                        <button
                          type="button"
                          onClick={() => setAaScreen('locations')}
                          title={tr('Switch City & Units', 'Zmień miejsce i jednostki')}
                          aria-label={tr('Open Saved Places', 'Otwórz zapisane miejsca')}
                          className={`w-9 h-9 rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${stripIconBtn}`}
                        >
                          <MapPin className="w-4 h-4" />
                        </button>
                      </>
                    )}
                  </div>

                  {/* Simulated Android Auto Vertical MapActionStrip (PAN, Prev, Next, Gemini Voice Briefing) */}
                  <div
                    className={`absolute z-20 flex flex-col items-center rounded-[16px] backdrop-blur-md border shadow-lg transition-opacity duration-300 ${
                      controlsVisible || isSpeaking || isGeneratingVoice
                        ? 'opacity-100 pointer-events-auto'
                        : 'opacity-0 pointer-events-none'
                    } ${
                      screenPreset === '800x480' || screenPreset === '1280x480'
                        ? 'right-2.5 bottom-2.5 gap-1 p-1'
                        : 'right-3.5 bottom-3.5 gap-1.5 p-1.5 rounded-[18px]'
                    } ${stripShell}`}
                  >
                    <div
                      title={tr('Rotary / Pan Mode (Android Auto)', 'Tryb przesuwania / pokrętła')}
                      className={`w-9 h-9 rounded-[12px] flex items-center justify-center opacity-70 ${stripIconBtn}`}
                    >
                      <Move className="w-4 h-4" />
                    </div>
                    <button
                      type="button"
                      onClick={() =>
                        setCanvasMode(canvasMode === 'highway-hud' ? 'oneui' : 'highway-hud')
                      }
                      title={
                        canvasMode === 'highway-hud'
                          ? tr('Exit Highway HUD', 'Wyłącz tryb Autostrada')
                          : tr('Highway HUD · Night Mode', 'Tryb Autostrada · Noc')
                      }
                      aria-label={tr('Toggle Highway HUD Mode', 'Przełącz tryb Autostrada')}
                      className={`w-9 h-9 rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${
                        canvasMode === 'highway-hud'
                          ? 'bg-sky-500/25 text-sky-300 ring-1 ring-sky-400/50'
                          : stripIconBtn
                      }`}
                    >
                      <Route className="w-4 h-4" />
                    </button>
                    <button
                      type="button"
                      onClick={() => cycleCanvasMode(1)}
                      title={tr('Next View', 'Następny ekran')}
                      aria-label={tr('Next View', 'Następny ekran')}
                      className={`w-9 h-9 rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${stripIconBtn}`}
                    >
                      <ChevronRight className="w-4 h-4" />
                    </button>
                    {onToggleVoice && (
                      <button
                        type="button"
                        onClick={onToggleVoice}
                        title={
                          isSpeaking || isGeneratingVoice
                            ? tr('Stop Gemini Forecast Briefing', 'Zatrzymaj komunikat Gemini')
                            : tr('Read Forecast & Rain with Gemini', 'Przeczytaj prognozę i opady przez Gemini')
                        }
                        aria-label={
                          isSpeaking || isGeneratingVoice
                            ? tr('Stop Gemini Forecast Briefing', 'Zatrzymaj komunikat Gemini')
                            : tr('Read Forecast & Rain with Gemini', 'Przeczytaj prognozę i opady przez Gemini')
                        }
                        className={`w-9 h-9 rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${
                          isSpeaking || isGeneratingVoice
                            ? 'bg-amber-500 text-white'
                            : isDark
                            ? 'bg-sky-500/20 hover:bg-sky-500/35 text-sky-300'
                            : 'bg-blue-600/12 hover:bg-blue-600/20 text-blue-600'
                        }`}
                      >
                        {isGeneratingVoice ? (
                          <Loader2 className="w-4 h-4 animate-spin" />
                        ) : isSpeaking ? (
                          <VolumeX className="w-4 h-4" />
                        ) : (
                          <Volume2 className="w-4 h-4" />
                        )}
                      </button>
                    )}
                  </div>

                  {/* Simulated Android Auto CarToast while Gemini is generating or speaking */}
                  {voiceBannerText && (
                    <div
                      className={`absolute left-3.5 right-16 bottom-3.5 z-20 px-3.5 py-2.5 rounded-[14px] backdrop-blur-md border shadow-lg flex items-center gap-2.5 ${
                        isDark
                          ? 'bg-[#0F172A]/94 border-sky-400/35 text-white'
                          : 'bg-slate-900/92 border-slate-700 text-white'
                      }`}
                    >
                      {isGeneratingVoice ? (
                        <Loader2 className="w-4 h-4 shrink-0 text-sky-300 animate-spin" />
                      ) : (
                        <Volume2 className="w-4 h-4 shrink-0 text-sky-300" />
                      )}
                      <span className="text-xs font-medium leading-snug line-clamp-2">
                        {voiceBannerText}
                      </span>
                    </div>
                  )}

                  {/* Simulated Android Auto In-Drive Spoken Safety Alert CarToast */}
                  {!voiceBannerText && activeInDriveAlert && (
                    <button
                      type="button"
                      onClick={() => {
                        stopTtsAlert();
                        setActiveInDriveAlert(null);
                      }}
                      className={`absolute left-3.5 right-16 bottom-3.5 z-20 px-3.5 py-2.5 rounded-[14px] backdrop-blur-md border shadow-lg flex items-center gap-2.5 text-left cursor-pointer ${
                        activeInDriveAlert.severity >= 3
                          ? 'bg-red-950/94 border-red-400/50 text-white'
                          : activeInDriveAlert.severity === 2
                          ? 'bg-amber-950/94 border-amber-400/45 text-white'
                          : 'bg-[#0F172A]/94 border-sky-400/40 text-white'
                      }`}
                    >
                      <Volume2 className="w-4 h-4 shrink-0 text-sky-300" />
                      <div className="min-w-0 flex-1">
                        <div className="text-xs font-semibold leading-tight truncate">
                          {activeInDriveAlert.title}
                        </div>
                        <div className="text-[11px] text-slate-200/90 leading-snug line-clamp-1">
                          {activeInDriveAlert.detail}
                        </div>
                      </div>
                    </button>
                  )}
                </>
              ) : (
                /* Simulated Android Auto ListTemplate: Saved Places */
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
                        aria-label={tr('Back to Auto Weather', 'Wróć do Auto Weather')}
                      >
                        <ArrowLeft className="w-5 h-5" />
                      </button>
                      <span className="font-display text-lg font-semibold">
                        {tr('Saved Places', 'Zapisane miejsca')}
                      </span>
                    </div>
                    <div className="flex items-center gap-2">
                      <button
                        type="button"
                        onClick={() =>
                          onSelectProvider(
                            provider === 'open-meteo'
                              ? 'openweathermap'
                              : provider === 'openweathermap'
                              ? 'google-weather'
                              : 'open-meteo'
                          )
                        }
                        className={`min-h-[38px] px-3 rounded-[12px] text-xs font-semibold transition-colors whitespace-nowrap cursor-pointer ${
                          isDark
                            ? 'bg-blue-500/20 hover:bg-blue-500/30 text-sky-300'
                            : 'bg-blue-50 hover:bg-blue-100 text-blue-700'
                        }`}
                      >
                        {provider === 'open-meteo'
                          ? 'Open-Meteo'
                          : provider === 'openweathermap'
                          ? 'OpenWeather'
                          : 'Google'}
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
                    {/* Live GPS Current Location Row */}
                    <button
                      type="button"
                      onClick={() => {
                        onUseCurrentLocation();
                        setAaScreen('canvas');
                      }}
                      className={`w-full py-3.5 px-2 text-left rounded-xl transition-colors cursor-pointer flex items-center justify-between gap-3 ${
                        isDark ? 'hover:bg-white/[0.05]' : 'hover:bg-white'
                      }`}
                    >
                      <div className="min-w-0">
                        <div className="text-sm font-semibold flex items-center gap-2 text-sky-500 dark:text-sky-400">
                          <LocateFixed className={`w-4 h-4 shrink-0 ${isLocating ? 'animate-pulse' : ''}`} />
                          <span>
                            {isLocating
                              ? tr('Checking Current Location (GPS)…', 'Sprawdzanie lokalizacji (GPS)…')
                              : tr('Use Current Location (GPS)', 'Użyj bieżącej lokalizacji (GPS)')}
                          </span>
                        </div>
                        <div
                          className={`text-xs mt-0.5 ${
                            isDark ? 'text-slate-400' : 'text-slate-600'
                          }`}
                        >
                          {tr(
                            'Refresh GPS position & fetch live weather here',
                            'Odśwież pozycję GPS i pobierz pogodę tutaj'
                          )}
                        </div>
                      </div>
                    </button>

                    {/* Highway / Night HUD Mode Toggle Row */}
                    <button
                      type="button"
                      onClick={() => {
                        setCanvasMode(canvasMode === 'highway-hud' ? 'oneui' : 'highway-hud');
                        setAaScreen('canvas');
                      }}
                      className={`w-full py-3.5 px-2 text-left rounded-xl transition-colors cursor-pointer flex items-center justify-between gap-3 ${
                        isDark ? 'hover:bg-white/[0.05]' : 'hover:bg-white'
                      }`}
                    >
                      <div className="min-w-0">
                        <div className="text-sm font-semibold flex items-center gap-2">
                          <Route className="w-4 h-4 shrink-0 text-sky-400" />
                          <span>
                            {canvasMode === 'highway-hud'
                              ? tr('Highway HUD · Night (On)', 'Tryb Autostrada · Noc (Włączony)')
                              : tr('Highway HUD · Night', 'Tryb Autostrada · Noc')}
                          </span>
                        </div>
                        <div
                          className={`text-xs mt-0.5 ${
                            isDark ? 'text-slate-400' : 'text-slate-600'
                          }`}
                        >
                          {canvasMode === 'highway-hud'
                            ? tr('Tap to return to full forecast', 'Dotknij, aby wrócić do pełnej prognozy')
                            : tr('Dimmed minimalist night driving view', 'Przyciemniony minimalistyczny widok nocny')}
                        </div>
                      </div>
                      <span
                        className={`text-xs font-semibold px-2.5 py-1 rounded-full shrink-0 ${
                          canvasMode === 'highway-hud'
                            ? 'bg-sky-500/20 text-sky-300'
                            : isDark
                            ? 'bg-white/10 text-slate-300'
                            : 'bg-slate-200 text-slate-700'
                        }`}
                      >
                        {canvasMode === 'highway-hud' ? tr('ON', 'WŁ') : tr('OFF', 'WYŁ')}
                      </span>
                    </button>

                    {cities.slice(0, 5).map((c) => {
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
                            {c.isCurrentLocation ? 'GPS · ' : ''}
                            {c.name} {active ? tr('(Active)', '(Aktywne)') : ''} · {hasLiveData(c) ? formatTemp(c.current.tempC, units) : '—'}
                          </div>
                          <div
                            className={`text-xs mt-0.5 ${
                              isDark ? 'text-slate-400' : 'text-slate-600'
                            }`}
                          >
                            {hasLiveData(c)
                              ? `${translateRainHeadline(c.current.rainSummaryHeadline)} · ${tr('Road', 'Droga')} ${translateRoadCondition(c.current.roadCondition)}`
                              : c.region}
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
                    {tr('Coolwalk Map Card', 'Karta mapy Coolwalk')}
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
                      {tr('Parked preview', 'Podgląd na postoju')}
                    </div>
                  </div>
                  <div className="w-10 h-10 rounded-full bg-white text-slate-900 font-display text-sm font-bold flex items-center justify-center ring-2 ring-red-500 shadow-sm">
                    50
                  </div>
                </div>
              </div>
            )}

            {/* Simulated Cielo Multi-Widget Dashboard Column (2x2 Auto Weather Tile + Companion Media Tile) */}
            {layoutMode === 'cielo-widgets' && (
              <div className="hidden md:flex w-[30%] max-w-[260px] shrink-0 h-full flex-col gap-2.5 select-none">
                <div className="flex-1 min-h-0 flex flex-col justify-center">
                  <CieloSquareTileWidget
                    city={activeCity}
                    units={units}
                    isDark={isDark}
                    opacityPercent={widgetOpacityPercent}
                    compact
                  />
                </div>
                <div
                  className={`rounded-[22px] border p-3.5 flex flex-col justify-between gap-2 ${
                    isDark
                      ? 'bg-[#141A24] border-white/10 text-white'
                      : 'bg-white border-slate-900/10 text-slate-900 shadow-sm'
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-[11px] font-semibold text-emerald-500">
                      {tr('Cielo Media Widget', 'Widżet mediów Cielo')}
                    </span>
                    <Music className="w-3.5 h-3.5 text-emerald-500" />
                  </div>
                  <div className="min-w-0">
                    <div className="text-xs font-bold truncate">Midnight Drive FM</div>
                    <div className={`text-[10.5px] truncate ${isDark ? 'text-slate-400' : 'text-slate-500'}`}>
                      {activeCity.name} · {tr('Live Audio', 'Audio na żywo')}
                    </div>
                  </div>
                  <div className={`h-1.5 rounded-full overflow-hidden ${isDark ? 'bg-white/10' : 'bg-slate-200'}`}>
                    <div className="h-full w-3/5 rounded-full bg-emerald-500" />
                  </div>
                </div>
              </div>
            )}
          </div>
        </div>
      </div>
      </div>

      {/* Live Android & Cielo Home Screen Widgets Preview Gallery */}
      <section className="bg-white dark:bg-[#151A23] rounded-[24px] p-5 border border-slate-200/80 dark:border-white/[0.06] flex flex-col gap-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h3 className="font-display text-base font-semibold text-slate-900 dark:text-white">
              {tr('Home Screen & Cielo Dashboard Widgets', 'Widżety ekranu głównego i pulpitu Cielo')}
            </h3>
            <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5">
              {tr(
                'Live preview of the native 2×2 Cielo Tile, 4×1 Compact, and 4×4 Forecast widgets with opacity & IMGW badges.',
                'Podgląd na żywo natywnych widżetów: Kafelek 2×2 Cielo, Pasek 4×1 i Prognoza 4×4 z przezroczystością i odznaką IMGW.'
              )}
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            {onSelectWidgetOpacity && (
              <div className="flex flex-wrap items-center gap-1 p-1 rounded-[12px] bg-slate-100 dark:bg-white/[0.06]">
                {([100, 85, 65, 45, 25] as const).map((pct) => (
                  <button
                    key={pct}
                    type="button"
                    onClick={() => onSelectWidgetOpacity(pct)}
                    className={`min-h-[28px] px-2 rounded-[8px] text-[11px] font-mono font-semibold transition-colors cursor-pointer ${
                      widgetOpacityPercent === pct
                        ? 'bg-blue-600 text-white'
                        : 'text-slate-600 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white'
                    }`}
                  >
                    {pct}%
                  </button>
                ))}
              </div>
            )}
            <span className="text-[11px] font-mono font-semibold px-2.5 py-1 rounded-[10px] bg-slate-100 dark:bg-white/[0.06] text-slate-600 dark:text-slate-300">
              Cielo Ready
            </span>
          </div>
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-12 gap-4 items-start">
          <div className="lg:col-span-5 flex flex-col gap-3">
            <div className="max-w-[240px]">
              <div className="text-[11px] font-semibold text-slate-500 dark:text-slate-400 mb-1.5">
                {tr('Auto Weather · Tile (2×2)', 'Auto Weather · Kafelek (2×2)')}
              </div>
              <CieloSquareTileWidget
                city={activeCity}
                units={units}
                isDark={isDark}
                opacityPercent={widgetOpacityPercent}
              />
            </div>
            <div>
              <div className="text-[11px] font-semibold text-slate-500 dark:text-slate-400 mb-1.5">
                {tr('Auto Weather · Compact (4×1)', 'Auto Weather · Kompaktowy (4×1)')}
              </div>
              <CieloCompactStripWidget
                city={activeCity}
                units={units}
                isDark={isDark}
                opacityPercent={widgetOpacityPercent}
              />
            </div>
          </div>

          <div className="lg:col-span-7">
            <div className="text-[11px] font-semibold text-slate-500 dark:text-slate-400 mb-1.5">
              {tr('Auto Weather · Forecast (4×4)', 'Auto Weather · Prognoza (4×4)')}
            </div>
            <CieloForecastWidget
              city={activeCity}
              units={units}
              isDark={isDark}
              opacityPercent={widgetOpacityPercent}
            />
          </div>
        </div>
      </section>

      {/* Quick Hint Line */}
      <p className="text-xs text-slate-500 dark:text-slate-400 px-1">
        {tr(
          'Tip: Tap the 11:37 status pill in the Android Auto dock to open Cielo Quick Settings, switch Material 3 wallpaper accents, or toggle Cielo Widgets & Day/Night modes.',
          'Wskazówka: Kliknij godzinę 11:37 na pasku Android Auto, aby otworzyć szybkie ustawienia Cielo, zmienić paletę tapety Material 3 lub przełączyć widok Widżety Cielo i tryb Dzień/Noc.'
        )}
      </p>
    </div>
  );
}

interface CarMetrics {
  geomScale: number;
  textScale: number;
  aspectRatio: number;
  isCompact: boolean;
  isUltraCompact: boolean;
  isUltraWide: boolean;
  contentTop: number;
  actionStripWidth: number;
  u: (value: number) => number;
  sp: (value: number, minPx?: number) => number;
}

function clamp(v: number, minVal: number, maxVal: number): number {
  return Math.max(minVal, Math.min(maxVal, v));
}

function createCarMetrics(w: number, h: number): CarMetrics {
  const widthScale = clamp(w / 780, 0.72, 2.2);
  const heightScale = clamp(h / 470, 0.72, 2.35);
  const geomScale = clamp(Math.min(widthScale, heightScale), 0.72, 2.2);
  const textViewportScale = geomScale * 0.55 + heightScale * 0.45;
  const textScale = clamp((textViewportScale * 0.62 + 0.38) * 1.18, 1.16, 2.65);
  const aspectRatio = w / Math.max(1, h);
  const u = (v: number) => v * geomScale;
  const sp = (v: number, minPx = 14) => Math.max(minPx, v * textScale);
  return {
    geomScale,
    textScale,
    aspectRatio,
    isCompact: w < 760 || h < 490,
    isUltraCompact: w < 560 || h < 420,
    isUltraWide: w >= 900 && aspectRatio >= 2.15,
    contentTop:
      h <= 490
        ? clamp(Math.max(u(42), sp(26, 36)), 36, 52)
        : clamp(Math.max(u(48), sp(30, 42)), 42, Math.max(64, h * 0.095)),
    actionStripWidth: Math.min(Math.max(210, u(275)), w * 0.52),
    u,
    sp,
  };
}

function compactHourLabel(label: string, narrow: boolean): string {
  if (!narrow) return label;
  if (label.endsWith(':00') && label.length === 5) {
    return `${label.slice(0, 2)}h`;
  }
  return label;
}

function fitCanvasFontSize(
  ctx: CanvasRenderingContext2D,
  text: string,
  weight: number | string,
  size: number,
  family: string,
  maxWidth: number,
  minSize: number
): number {
  let activeSize = size;
  if (maxWidth <= 4 || !text || activeSize <= minSize) {
    ctx.font = `${weight} ${activeSize}px ${family}`;
    return activeSize;
  }
  ctx.font = `${weight} ${activeSize}px ${family}`;
  let measured = ctx.measureText(text).width;
  if (measured <= maxWidth) return activeSize;

  const ratio = clamp((maxWidth / measured) * 0.965, 0.32, 0.99);
  activeSize = Math.max(minSize, activeSize * ratio);
  ctx.font = `${weight} ${activeSize}px ${family}`;
  measured = ctx.measureText(text).width;

  let guard = 0;
  while (measured > maxWidth && activeSize > minSize && guard < 16) {
    activeSize = Math.max(minSize, activeSize - Math.max(0.75, activeSize * 0.045));
    ctx.font = `${weight} ${activeSize}px ${family}`;
    measured = ctx.measureText(text).width;
    guard++;
  }
  return activeSize;
}

function ellipsizeCanvasText(
  ctx: CanvasRenderingContext2D,
  text: string,
  maxWidth: number
): string {
  if (maxWidth <= 4 || !text) return '';
  if (ctx.measureText(text).width <= maxWidth) return text;
  const ellipsis = '…';
  let lo = 0;
  let hi = text.length;
  while (lo < hi) {
    const mid = Math.ceil((lo + hi) / 2);
    const candidate = `${text.slice(0, mid).trimEnd()}${ellipsis}`;
    if (ctx.measureText(candidate).width <= maxWidth) {
      lo = mid;
    } else {
      hi = mid - 1;
    }
  }
  return lo <= 0 ? ellipsis : `${text.slice(0, lo).trimEnd()}${ellipsis}`;
}

function drawFittedText(
  ctx: CanvasRenderingContext2D,
  text: string,
  x: number,
  y: number,
  weight: number | string,
  size: number,
  family: string,
  maxWidth: number,
  minSize = size * 0.78
) {
  if (maxWidth <= 4 || !text) return;
  fitCanvasFontSize(ctx, text, weight, size, family, maxWidth, minSize);
  const out = ellipsizeCanvasText(ctx, text, maxWidth);
  ctx.fillText(out, x, y);
}

function wrapCanvasText(
  ctx: CanvasRenderingContext2D,
  text: string,
  maxWidth: number,
  maxLines: number
): string[] {
  const clean = text.trim();
  if (!clean || maxWidth <= 4 || maxLines <= 0) return [];
  if (maxLines === 1 || ctx.measureText(clean).width <= maxWidth) return [clean];
  const words = clean.split(/\s+/);
  const lines: string[] = [];
  let current = '';
  for (const word of words) {
    const candidate = current ? `${current} ${word}` : word;
    if (ctx.measureText(candidate).width <= maxWidth) {
      current = candidate;
    } else if (!current) {
      lines.push(word);
    } else {
      lines.push(current);
      current = word;
    }
  }
  if (current) lines.push(current);
  return lines;
}

function drawFittedMultilineText(
  ctx: CanvasRenderingContext2D,
  text: string,
  x: number,
  topY: number,
  bottomY: number,
  weight: number | string,
  size: number,
  family: string,
  maxWidth: number,
  maxLines = 2,
  minSize = size * 0.72
) {
  const clean = text.trim();
  if (!clean || maxWidth <= 4) return;
  let activeSize = size;
  const availH = Math.max(minSize, bottomY - topY);
  ctx.font = `${weight} ${activeSize}px ${family}`;
  let lines = wrapCanvasText(ctx, clean, maxWidth, maxLines);

  let guard = 0;
  while (
    (lines.length > maxLines ||
      (lines.length === 1 && ctx.measureText(lines[0]).width > maxWidth) ||
      lines.length * activeSize * 1.22 > availH + 2) &&
    activeSize > minSize &&
    guard < 16
  ) {
    activeSize = Math.max(minSize, activeSize - Math.max(0.75, activeSize * 0.05));
    ctx.font = `${weight} ${activeSize}px ${family}`;
    lines = wrapCanvasText(ctx, clean, maxWidth, maxLines);
    guard++;
  }

  const visibleLines =
    lines.length > maxLines
      ? [
          ...lines.slice(0, maxLines - 1),
          ellipsizeCanvasText(ctx, lines.slice(maxLines - 1).join(' '), maxWidth),
        ]
      : lines.map((line) => ellipsizeCanvasText(ctx, line, maxWidth));

  const lineH = activeSize * 1.2;
  const blockH = visibleLines.length === 1 ? activeSize : (visibleLines.length - 1) * lineH + activeSize;
  const startTop = topY + Math.max(0, (availH - blockH) * 0.5);
  visibleLines.forEach((line, idx) => {
    ctx.fillText(line, x, startTop + activeSize * 0.84 + idx * lineH);
  });
}

function drawAdvisoryBlock(
  ctx: CanvasRenderingContext2D,
  city: WeatherCityData,
  x: number,
  topY: number,
  bottomY: number,
  maxWidth: number,
  baseSize: number,
  minImgwSize: number,
  minRoadSize: number,
  imgwColor: string,
  roadColor: string,
  advisoryOnlyColor: string
) {
  const topImgw = city.imgwWarnings?.[0] ?? null;
  const imgwCount = city.imgwWarnings?.length ?? 0;
  const availH = Math.max(minRoadSize * 1.2, bottomY - topY);
  const family = '"Plus Jakarta Sans", sans-serif';
  ctx.textAlign = 'left';

  if (topImgw) {
    const moreTag = imgwCount > 1 ? ` +${imgwCount - 1}` : '';
    const untilTag = topImgw.validToShort ? ` (${tr('to', 'do')} ${topImgw.validToShort})` : '';
    const imgwLine = `IMGW ${topImgw.level}°: ${topImgw.event}${moreTag}${untilTag}`;

    const line1Start = Math.max(minImgwSize, Math.min(baseSize, availH * 0.44));
    const line2Start = Math.max(minRoadSize, Math.min(baseSize * 0.9, availH * 0.39));

    let roadText = city.current.drivingAdvisory.trim();
    const fittedProbe = fitCanvasFontSize(ctx, roadText, 400, line2Start, family, maxWidth, minRoadSize);
    ctx.font = `400 ${fittedProbe}px ${family}`;
    if (ctx.measureText(roadText).width > maxWidth && roadText.includes(';')) {
      const firstClause = roadText.split(';')[0].trim();
      if (firstClause) roadText = firstClause;
    }

    const size1 = fitCanvasFontSize(ctx, imgwLine, 600, line1Start, family, maxWidth, minImgwSize);
    const size2 = fitCanvasFontSize(ctx, roadText, 400, line2Start, family, maxWidth, minRoadSize);
    const lineGap = Math.max(2, availH * 0.08);
    const totalBlockH = size1 + lineGap + size2;
    const startTop = topY + Math.max(0, (availH - totalBlockH) * 0.5);

    ctx.fillStyle = imgwColor;
    ctx.font = `600 ${size1}px ${family}`;
    ctx.fillText(ellipsizeCanvasText(ctx, imgwLine, maxWidth), x, startTop + size1 * 0.85);

    ctx.fillStyle = roadColor;
    ctx.font = `400 ${size2}px ${family}`;
    ctx.fillText(ellipsizeCanvasText(ctx, roadText, maxWidth), x, startTop + size1 + lineGap + size2 * 0.85);
  } else {
    ctx.fillStyle = advisoryOnlyColor;
    drawFittedMultilineText(
      ctx,
      city.current.drivingAdvisory,
      x,
      topY,
      bottomY,
      400,
      baseSize,
      family,
      maxWidth,
      2,
      minRoadSize
    );
  }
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

interface BentoRect {
  x: number;
  y: number;
  w: number;
  h: number;
}

interface BentoHitboxes {
  hero: BentoRect | null;
  nowcast: BentoRect | null;
  hourly: BentoRect | null;
  driving: BentoRect | null;
  advisory: BentoRect | null;
  biometTile: BentoRect | null;
}

function compassToDegrees(dir: string): number | null {
  const map: Record<string, number> = {
    N: 0,
    NNE: 22.5,
    NE: 45,
    ENE: 67.5,
    E: 90,
    ESE: 112.5,
    SE: 135,
    SSE: 157.5,
    S: 180,
    SSW: 202.5,
    SW: 225,
    WSW: 247.5,
    W: 270,
    WNW: 292.5,
    NW: 315,
    NNW: 337.5,
  };
  const key = dir.trim().toUpperCase();
  return key in map ? map[key] : null;
}

function computeRelativeWind(windDirRaw: string, vehicleHeadingDeg: number | null) {
  const windFromDeg = compassToDegrees(windDirRaw);
  if (windFromDeg === null) return null;
  if (vehicleHeadingDeg !== null && Number.isFinite(vehicleHeadingDeg)) {
    const fromRel = (((windFromDeg - vehicleHeadingDeg) % 360) + 360) % 360;
    const pushDeg = (fromRel + 180) % 360;
    let shortTag: string;
    let isCrosswind = false;
    if (fromRel <= 35 || fromRel >= 325) {
      shortTag = tr('Headwind', 'Czołowy');
    } else if (fromRel >= 145 && fromRel <= 215) {
      shortTag = tr('Tailwind', 'Z tyłu');
    } else if (fromRel > 35 && fromRel < 145) {
      shortTag = tr('Cross R', 'Boczny P');
      isCrosswind = true;
    } else {
      shortTag = tr('Cross L', 'Boczny L');
      isCrosswind = true;
    }
    return { arrowDeg: pushDeg, shortTag, isRelativeToCar: true, isCrosswind };
  }
  return {
    arrowDeg: (windFromDeg + 180) % 360,
    shortTag: translateWindDir(windDirRaw),
    isRelativeToCar: false,
    isCrosswind: false,
  };
}

function drawDirectionalArrowBadge(
  ctx: CanvasRenderingContext2D,
  cx: number,
  cy: number,
  radius: number,
  angleDeg: number,
  bgColor: string,
  arrowColor: string
) {
  ctx.beginPath();
  ctx.arc(cx, cy, radius, 0, Math.PI * 2);
  ctx.fillStyle = bgColor;
  ctx.fill();

  ctx.save();
  ctx.translate(cx, cy);
  ctx.rotate((angleDeg * Math.PI) / 180);
  ctx.beginPath();
  ctx.moveTo(0, -radius * 0.58);
  ctx.lineTo(radius * 0.44, radius * 0.44);
  ctx.lineTo(0, radius * 0.2);
  ctx.lineTo(-radius * 0.44, radius * 0.44);
  ctx.closePath();
  ctx.fillStyle = arrowColor;
  ctx.fill();
  ctx.restore();
}

/** Mirrors OneUiCarSurfaceRenderer.drawOneUiBentoDashboard 1:1 on HTML5 Canvas */
function drawOneUiBento(
  ctx: CanvasRenderingContext2D,
  w: number,
  h: number,
  city: WeatherCityData,
  units: UnitSystem,
  tick: number,
  palette: CarUiPalette,
  headingDeg: number | null = 35,
  hitboxes?: BentoHitboxes
) {
  ctx.fillStyle = palette.bg;
  ctx.fillRect(0, 0, w, h);

  const m = createCarMetrics(w, h);
  const pad = clamp(m.u(6), 4, Math.min(w, h) * 0.022);
  const gap = clamp(m.u(9), 7, Math.min(w, h) * 0.028);

  const left = pad;
  const right = w - pad;
  const top = pad;
  const bottom = h - pad;
  const totalW = Math.max(160, right - left);
  const totalH = Math.max(160, bottom - top);
  const corner = clamp(m.u(20), 14, Math.min(totalW, totalH) * 0.08);

  const isUltraWideBento = totalW >= 880 && totalW / totalH >= 2.2;
  const isWide = totalW >= totalH * 1.05 && totalW >= 540;

  if (hitboxes) {
    hitboxes.advisory = null;
    hitboxes.biometTile = null;
  }

  if (isUltraWideBento) {
    // 3-Column Ultrawide Bento tailored for 1280x480 head units
    const availW = totalW - gap * 2;
    const col1W = availW * 0.305;
    const col2W = availW * 0.385;
    const col3W = availW - col1W - col2W;
    const col2Left = left + col1W + gap;
    const col3Left = col2Left + col2W + gap;
    const midTopH = (totalH - gap) * 0.51;

    if (hitboxes) {
      hitboxes.hero = { x: left, y: top, w: col1W, h: totalH };
      hitboxes.nowcast = { x: col2Left, y: top, w: col2W, h: midTopH };
      hitboxes.hourly = { x: col2Left, y: top + midTopH + gap, w: col2W, h: totalH - midTopH - gap };
      hitboxes.driving = { x: col3Left, y: top, w: col3W, h: totalH };
    }

    drawHero(ctx, left, top, col1W, totalH, corner, city, units, tick, palette, m, true, false, hitboxes);
    drawNowcast(ctx, col2Left, top, col2W, midTopH, corner, city, units, palette, m);
    drawHourly(ctx, col2Left, top + midTopH + gap, col2W, totalH - midTopH - gap, corner, city, units, palette, m, false, hitboxes);
    drawDrivingGrid(ctx, col3Left, top, col3W, totalH, corner, gap * 0.85, city, units, palette, m, headingDeg, hitboxes);
  } else if (isWide) {
    const leftColW = (totalW - gap) * 0.46;
    const topRowH = (totalH - gap) * 0.51;

    if (hitboxes) {
      hitboxes.hero = { x: left, y: top, w: leftColW, h: topRowH };
      hitboxes.nowcast = { x: left + leftColW + gap, y: top, w: totalW - leftColW - gap, h: topRowH };
      hitboxes.driving = { x: left, y: top + topRowH + gap, w: leftColW, h: totalH - topRowH - gap };
      hitboxes.hourly = { x: left + leftColW + gap, y: top + topRowH + gap, w: totalW - leftColW - gap, h: totalH - topRowH - gap };
    }

    drawHero(ctx, left, top, leftColW, topRowH, corner, city, units, tick, palette, m, false, false, hitboxes);
    drawNowcast(ctx, left + leftColW + gap, top, totalW - leftColW - gap, topRowH, corner, city, units, palette, m);
    drawDrivingGrid(ctx, left, top + topRowH + gap, leftColW, totalH - topRowH - gap, corner, gap * 0.8, city, units, palette, m, headingDeg, hitboxes);
    drawHourly(ctx, left + leftColW + gap, top + topRowH + gap, totalW - leftColW - gap, totalH - topRowH - gap, corner, city, units, palette, m, true, hitboxes);
  } else {
    const h1 = (totalH - gap * 2) * 0.37;
    const h2 = (totalH - gap * 2) * 0.33;
    if (hitboxes) {
      hitboxes.hero = { x: left, y: top, w: totalW, h: h1 };
      hitboxes.nowcast = { x: left, y: top + h1 + gap, w: totalW, h: h2 };
      hitboxes.hourly = null;
      hitboxes.driving = { x: left, y: top + h1 + h2 + gap * 2, w: totalW, h: totalH - h1 - h2 - gap * 2 };
    }
    drawHero(ctx, left, top, totalW, h1, corner, city, units, tick, palette, m, false, true, hitboxes);
    drawNowcast(ctx, left, top + h1 + gap, totalW, h2, corner, city, units, palette, m);
    drawDrivingGrid(ctx, left, top + h1 + h2 + gap * 2, totalW, totalH - h1 - h2 - gap * 2, corner, gap * 0.75, city, units, palette, m, headingDeg, hitboxes);
  }
}

function drawBiometOverlayCard(
  ctx: CanvasRenderingContext2D,
  w: number,
  h: number,
  city: WeatherCityData,
  units: UnitSystem,
  palette: CarUiPalette
) {
  const m = createCarMetrics(w, h);
  const biomet = computeDriverBiometAdvice(city, units);
  const accentColor =
    biomet.level === 2 ? '#F43F5E' : biomet.level === 1 ? '#F59E0B' : '#10B981';

  ctx.fillStyle = palette.isDark ? 'rgba(4, 8, 16, 0.85)' : 'rgba(10, 15, 28, 0.78)';
  ctx.fillRect(0, 0, w, h);

  const cardW = clamp(w * 0.84, Math.min(w - 20, 300), 700);
  const cardH = clamp(h * 0.58, Math.min(h - 24, 174), 265);
  const cardX = (w - cardW) * 0.5;
  const cardY = (h - cardH) * 0.5;
  const corner = clamp(m.u(20), 14, 26);

  ctx.save();
  ctx.shadowColor = 'rgba(0, 0, 0, 0.45)';
  ctx.shadowBlur = 24;
  ctx.shadowOffsetY = 8;
  drawRoundRect(ctx, cardX, cardY, cardW, cardH, corner);
  ctx.fillStyle = palette.isDark ? '#121824' : '#FFFFFF';
  ctx.fill();
  ctx.restore();

  drawRoundRect(ctx, cardX, cardY, cardW, cardH, corner);
  ctx.strokeStyle =
    biomet.level === 2
      ? 'rgba(244, 63, 94, 0.5)'
      : biomet.level === 1
      ? 'rgba(245, 158, 11, 0.5)'
      : 'rgba(16, 185, 129, 0.5)';
  ctx.lineWidth = 1.6;
  ctx.stroke();

  const padX = clamp(m.u(20), 14, 28);
  const padY = clamp(m.u(16), 12, 22);
  const left = cardX + padX;
  const right = cardX + cardW - padX;
  const innerW = Math.max(100, right - left);

  const titleSize = clamp(cardH * 0.092, m.sp(12.5, 12), m.sp(17, 15));
  const statusStr = `${biomet.statusLabel} · ${biomet.score}/100`;
  ctx.font = `600 ${titleSize * 1.04}px "Plus Jakarta Sans", sans-serif`;
  const statusW = ctx.measureText(statusStr).width + 12;

  const headerY = cardY + padY + titleSize * 0.85;
  ctx.textAlign = 'left';
  ctx.fillStyle = palette.textSecondary;
  drawFittedText(
    ctx,
    tr('Biomet & Driver Fatigue', 'Biomet i zmęczenie kierowcy'),
    left,
    headerY,
    400,
    titleSize,
    '"Plus Jakarta Sans", sans-serif',
    Math.max(80, innerW - statusW),
    m.sp(11, 10.5)
  );
  ctx.textAlign = 'right';
  ctx.fillStyle = accentColor;
  ctx.font = `600 ${titleSize * 1.04}px "Plus Jakarta Sans", sans-serif`;
  ctx.fillText(statusStr, right, headerY);

  const barTop = headerY + clamp(m.u(11), 8, 15);
  const barH = clamp(m.u(7), 5.5, 10);
  drawRoundRect(ctx, left, barTop, innerW, barH, barH);
  ctx.fillStyle = palette.isDark ? 'rgba(255, 255, 255, 0.14)' : 'rgba(15, 23, 42, 0.12)';
  ctx.fill();

  const fillW = Math.max(barH, innerW * clamp(biomet.score / 100, 0.08, 1));
  drawRoundRect(ctx, left, barTop, fillW, barH, barH);
  ctx.fillStyle = accentColor;
  ctx.fill();

  const footerSize = clamp(cardH * 0.07, m.sp(10, 9.5), m.sp(12.5, 11.5));
  const footerY = cardY + cardH - padY * 0.72;
  const footerTop = footerY - footerSize * 1.15;
  const closeHint = tr('Tap anywhere to close', 'Dotknij, aby zamknąć');
  ctx.font = `400 ${footerSize}px "Plus Jakarta Sans", sans-serif`;
  const closeW = ctx.measureText(closeHint).width + 10;

  ctx.textAlign = 'left';
  ctx.fillStyle = palette.textDetail;
  drawFittedText(
    ctx,
    `${city.name} · ${city.current.pressureHpa} hPa`,
    left,
    footerY,
    400,
    footerSize,
    '"Plus Jakarta Sans", sans-serif',
    Math.max(60, innerW - closeW),
    9.5
  );
  ctx.textAlign = 'right';
  ctx.fillStyle = palette.textDetail;
  ctx.font = `400 ${footerSize}px "Plus Jakarta Sans", sans-serif`;
  ctx.fillText(closeHint, right, footerY);

  const bodyTop = barTop + barH + clamp(m.u(11), 8, 15);
  const bodyH = Math.max(36, footerTop - bodyTop);
  const factorsBottom = bodyTop + bodyH * 0.44;
  const adviceTop = factorsBottom + clamp(m.u(4), 2, 8);

  ctx.textAlign = 'left';
  ctx.fillStyle = palette.textPrimary;
  drawFittedMultilineText(
    ctx,
    biomet.factorsText,
    left,
    bodyTop,
    factorsBottom,
    600,
    clamp(cardH * 0.11, m.sp(14, 13), m.sp(19, 16.5)),
    '"Outfit", sans-serif',
    innerW,
    2,
    m.sp(11.5, 11)
  );

  ctx.fillStyle = palette.textSecondary;
  drawFittedMultilineText(
    ctx,
    biomet.advice,
    left,
    adviceTop,
    footerTop - 4,
    400,
    clamp(cardH * 0.092, m.sp(12.5, 11.5), m.sp(16, 14)),
    '"Plus Jakarta Sans", sans-serif',
    innerW,
    2,
    m.sp(10.5, 10)
  );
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
  palette: CarUiPalette,
  m: CarMetrics,
  showAdvisory = false,
  compactImgwSubtitle = false,
  hitboxes?: BentoHitboxes
) {
  const { current } = city;
  const stopsDark: Record<WeatherCondition, [string, string, string]> = {
    thunderstorm: ['#17233D', '#1E3156', '#0F172A'],
    'heavy-rain': ['#162B4D', '#1E3A66', '#101E35'],
    rain: ['#1C4070', '#22518A', '#152E52'],
    drizzle: ['#27496E', '#2F5A87', '#1C3552'],
    sleet: ['#1F3654', '#2E4E73', '#17273D'],
    snow: ['#253F5E', '#365880', '#1B2E45'],
    clear: ['#1E63B8', '#2B7BD6', '#184A8C'],
    'partly-cloudy': ['#1E63B8', '#2B7BD6', '#184A8C'],
    cloudy: ['#2E435C', '#3A5270', '#203045'],
    fog: ['#3B4D5E', '#51667A', '#293746'],
  };
  const stopsLight: Record<WeatherCondition, [string, string, string]> = {
    thunderstorm: ['#243B6B', '#314E87', '#1E2F54'],
    'heavy-rain': ['#1E4B8A', '#2563B5', '#193A6B'],
    rain: ['#2563C2', '#347CE0', '#1E4E99'],
    drizzle: ['#316AA6', '#4284C9', '#28578A'],
    sleet: ['#2D5687', '#3F70A8', '#224269'],
    snow: ['#385E8A', '#4C7BB0', '#2B4A6E'],
    clear: ['#2675E0', '#3B95F7', '#1D5BB3'],
    'partly-cloudy': ['#2675E0', '#3B95F7', '#1D5BB3'],
    cloudy: ['#476282', '#587699', '#374F6B'],
    fog: ['#5A728A', '#738DA6', '#445A70'],
  };
  const isDay = current.isDay !== false;
  const [c0, c1, c2]: [string, string, string] =
    !isDay && (current.condition === 'clear' || current.condition === 'partly-cloudy' || current.condition === 'cloudy')
      ? current.condition === 'clear'
        ? ['#0B132B', '#162552', '#080D1F']
        : current.condition === 'partly-cloudy'
        ? ['#111B38', '#1C2C57', '#0D1429']
        : ['#182236', '#23324D', '#111827']
      : (palette.isDark ? stopsDark : stopsLight)[current.condition];
  const grad = ctx.createLinearGradient(x, y, x + w, y + h);
  grad.addColorStop(0, c0);
  grad.addColorStop(0.55, c1);
  grad.addColorStop(1, c2);

  drawRoundRect(ctx, x, y, w, h, r);
  ctx.fillStyle = grad;
  ctx.fill();

  const isStarryNight = !isDay && (current.condition === 'clear' || current.condition === 'partly-cloudy');
  const isRainy =
    current.condition === 'rain' ||
    current.condition === 'heavy-rain' ||
    current.condition === 'drizzle' ||
    current.condition === 'thunderstorm';
  const isSleet = current.condition === 'sleet';
  const isSnowy = current.condition === 'snow';
  const isFoggy = current.condition === 'fog';
  if (isStarryNight) {
    ctx.save();
    drawRoundRect(ctx, x, y, w, h, r);
    ctx.clip();
    const stars: Array<[number, number, number]> = [
      [0.14, 0.18, 1.8],
      [0.34, 0.14, 1.4],
      [0.58, 0.22, 1.9],
      [0.76, 0.15, 1.6],
      [0.89, 0.3, 1.7],
      [0.24, 0.44, 1.3],
      [0.68, 0.48, 1.5],
    ];
    stars.forEach(([fx, fy, fr], idx) => {
      const pulse = 0.55 + 0.45 * Math.sin(tick * 1.4 + idx * 1.1);
      ctx.fillStyle = `rgba(224, 242, 254, ${(pulse * 0.65).toFixed(2)})`;
      ctx.beginPath();
      ctx.arc(x + w * fx, y + h * fy, fr, 0, Math.PI * 2);
      ctx.fill();
    });
    ctx.restore();
  } else if (isRainy || isSleet) {
    ctx.save();
    drawRoundRect(ctx, x, y, w, h, r);
    ctx.clip();
    ctx.strokeStyle = 'rgba(224, 242, 254, 0.35)';
    ctx.lineWidth = 1.5;
    ctx.lineCap = 'round';
    const count =
      current.condition === 'heavy-rain' || current.condition === 'thunderstorm'
        ? 10
        : isSleet
        ? 5
        : 6;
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
    if (isSleet) {
      ctx.fillStyle = 'rgba(224, 242, 254, 0.48)';
      for (let i = 0; i < 6; i++) {
        const speed = 0.52 + (i % 3) * 0.18;
        const progress = ((tick * speed + i * 0.31 + 0.2) % 1.18) - 0.09;
        const sway = Math.sin(tick * 2.0 + i * 1.4) * 6;
        const sx = x + ((i + 0.35) / 6) * w + sway;
        const sy = y + progress * h;
        const flakeR = 2.0 + (i % 2) * 0.7;
        ctx.beginPath();
        ctx.arc(sx, sy, flakeR, 0, Math.PI * 2);
        ctx.fill();
      }
    }
    ctx.restore();
  } else if (isSnowy) {
    ctx.save();
    drawRoundRect(ctx, x, y, w, h, r);
    ctx.clip();
    ctx.fillStyle = 'rgba(224, 242, 254, 0.48)';
    const count = 11;
    for (let i = 0; i < count; i++) {
      const speed = 0.45 + (i % 3) * 0.18;
      const progress = ((tick * speed + i * 0.29) % 1.18) - 0.09;
      const sway = Math.sin(tick * 2.1 + i * 1.3) * 7;
      const sx = x + ((i + 0.5) / count) * w + sway;
      const sy = y + progress * h;
      const flakeR = 2.2 + (i % 3) * 0.7;
      ctx.beginPath();
      ctx.arc(sx, sy, flakeR, 0, Math.PI * 2);
      ctx.fill();
    }
    ctx.restore();
  } else if (isFoggy) {
    ctx.save();
    drawRoundRect(ctx, x, y, w, h, r);
    ctx.clip();
    const bands: Array<[number, number, number]> = [
      [0.24, 0.72, 0.14],
      [0.46, 0.84, 0.18],
      [0.68, 0.78, 0.15],
      [0.86, 0.9, 0.12],
    ];
    bands.forEach(([yFrac, widthFrac, alpha], idx) => {
      const bandW = w * widthFrac;
      const bandH = clamp(h * 0.13, 10, 24);
      const drift = Math.sin(tick * 0.65 + idx * 1.5) * w * 0.08;
      const bx = x + (w - bandW) * (idx % 2 === 0 ? 0.22 : 0.78) + drift;
      const by = y + h * yFrac - bandH * 0.5;
      const mistGrad = ctx.createLinearGradient(bx, by, bx + bandW, by);
      mistGrad.addColorStop(0, 'rgba(226, 232, 240, 0)');
      mistGrad.addColorStop(0.25, `rgba(226, 232, 240, ${alpha})`);
      mistGrad.addColorStop(0.75, `rgba(241, 245, 249, ${alpha})`);
      mistGrad.addColorStop(1, 'rgba(226, 232, 240, 0)');
      drawRoundRect(ctx, bx, by, bandW, bandH, bandH * 0.5);
      ctx.fillStyle = mistGrad;
      ctx.fill();
    });
    ctx.restore();
  }

  const p = clamp(m.u(14), 10, Math.min(w, h) * 0.08);
  const innerW = Math.max(80, w - p * 2);
  const isTallHero = showAdvisory || h > w * 0.85;
  const titleSize = clamp(h * (isTallHero ? 0.068 : 0.125), m.sp(15, 14), m.sp(22, 18));
  const subSize = clamp(h * (isTallHero ? 0.044 : 0.08), m.sp(11.5, 11), m.sp(14.5, 12.5));
  const tempSize = clamp(h * (isTallHero ? 0.2 : 0.34), m.sp(34, 30), m.sp(60, 48));

  const rateText = formatRainRate(current.rainRateMmH, units);
  ctx.font = `400 ${subSize}px "JetBrains Mono", monospace`;
  const rateW = Math.min(ctx.measureText(rateText).width, innerW * 0.36);

  ctx.fillStyle = '#FFFFFF';
  ctx.textAlign = 'left';
  drawFittedText(ctx, city.name, x + p, y + p + titleSize * 0.85, 600, titleSize, '"Outfit", sans-serif', Math.max(60, innerW - rateW - 10), m.sp(13, 12.5));

  ctx.fillStyle = '#BAE6FD';
  ctx.textAlign = 'right';
  drawFittedText(ctx, rateText, x + w - p, y + p + titleSize * 0.85, 400, subSize, '"JetBrains Mono", monospace', rateW + 4, m.sp(10.5, 10.5));

  const aq = city.airQuality ?? null;
  const iconSize = isTallHero
    ? clamp(Math.min(h * 0.3, w * 0.34), 48, m.u(104))
    : clamp(Math.min(h * 0.44, w * 0.29), 42, m.u(94));
  const leftMetaMaxW = Math.max(80, innerW - iconSize * 0.9);
  const topImgw = city.imgwWarnings?.[0] ?? null;
  const imgwCount = city.imgwWarnings?.length ?? 0;

  const subRowY = y + p + titleSize + subSize * 1.28;
  if (topImgw && compactImgwSubtitle && !isTallHero) {
    const moreTag = imgwCount > 1 ? ` +${imgwCount - 1}` : '';
    const untilLabel = topImgw.validToShort ? ` · ${tr('to', 'do')} ${topImgw.validToShort}` : '';
    const compactText = `IMGW ${topImgw.level}°: ${topImgw.event}${untilLabel}${moreTag}`;
    ctx.fillStyle = topImgw.level === 3 ? '#FCA5A5' : topImgw.level === 2 ? '#FDBA74' : '#FDE68A';
    ctx.textAlign = 'left';
    drawFittedText(ctx, compactText, x + p, subRowY, 600, subSize, '"Plus Jakarta Sans", sans-serif', leftMetaMaxW, m.sp(10.5, 10.5));
  } else {
    ctx.fillStyle = 'rgba(239, 246, 255, 0.9)';
    ctx.textAlign = 'left';
    drawFittedText(ctx, city.routeCorridor, x + p, subRowY, 400, subSize, '"Plus Jakarta Sans", sans-serif', isTallHero ? innerW : leftMetaMaxW, m.sp(10.5, 10.5));
  }

  const rawCondLbl = translateCondition(current.condition, current.conditionLabel);
  const condLbl =
    current.condition === 'partly-cloudy'
      ? tr(rawCondLbl, 'Częśc. zachm.')
      : current.condition === 'fog'
      ? tr(rawCondLbl, 'Mgła')
      : rawCondLbl;
  const tempText = formatTemp(current.tempC, units);

  const drawHeroAqRow = (baselineY: number) => {
    if (!aq) return;
    const dotColors = ['#4ADE80', '#4ADE80', '#FACC15', '#FB923C', '#F87171', '#C084FC'];
    const dotColor = dotColors[Math.max(0, Math.min(5, aq.level))] ?? '#4ADE80';
    const smogRecirc = aq.level >= 3 || (aq.pm25 ?? 0) >= 35 || (aq.pm10 ?? 0) >= 55;
    const pollenRecirc = !smogRecirc && (aq.pollenLevel ?? 0) >= 3;
    const recirculate = smogRecirc || pollenRecirc;
    const dominantPollen = aq.dominantPollenPl
      ? tr(aq.dominantPollenEn || '', aq.dominantPollenPl)
      : '';
    const labelText = smogRecirc
      ? `${tr('Air', 'Powietrze')}: ${tr(aq.labelEn, aq.labelPl)} · ${tr('Recirculate', 'Obieg zamk.')}`
      : pollenRecirc
      ? `${tr('Pollen', 'Pyłki')}: ${dominantPollen || tr('High', 'Wysokie')} · ${tr('Recirculate', 'Obieg zamk.')}`
      : (aq.pollenLevel ?? 0) >= 2 && dominantPollen
      ? `${tr('Air', 'Powietrze')}: ${tr(aq.labelEn, aq.labelPl)} · ${tr('Pollen', 'Pyłki')}: ${dominantPollen}`
      : `${tr('Air', 'Powietrze')}: ${tr(aq.labelEn, aq.labelPl)}`;
    const pmPart = aq.pm25 != null ? `PM2.5 ${Math.round(aq.pm25)}` : null;
    const metaText =
      aq.source === 'GIOŚ' && pmPart
        ? `GIOŚ · ${pmPart}`
        : aq.source === 'GIOŚ'
        ? 'GIOŚ'
        : aq.eaqi != null && pmPart
        ? `AQI ${aq.eaqi} · ${pmPart}`
        : aq.eaqi != null
        ? `AQI ${aq.eaqi}`
        : pmPart ?? aq.source;

    const labelSize = Math.max(m.sp(11, 10.5), subSize * 0.98);
    const metaSize = Math.max(m.sp(10, 9.5), subSize * 0.9);
    const dotR = clamp(labelSize * 0.28, 3, 7);
    const dotGap = dotR * 2.1;
    const metaMaxW = innerW * 0.44;

    ctx.textAlign = 'right';
    ctx.fillStyle = 'rgba(224, 242, 254, 0.85)';
    fitCanvasFontSize(ctx, metaText, 400, metaSize, '"Plus Jakarta Sans", sans-serif', metaMaxW, m.sp(8.8, 8.8));
    const finalMeta = ellipsizeCanvasText(ctx, metaText, metaMaxW);
    const metaW = ctx.measureText(finalMeta).width;
    ctx.fillText(finalMeta, x + w - p, baselineY);

    const labelStartX = x + p + dotR * 2 + dotGap * 0.72;
    const labelMaxW = Math.max(40, innerW - metaW - 10 - (dotR * 2 + dotGap * 0.72));
    ctx.textAlign = 'left';
    ctx.fillStyle = recirculate ? '#FDE68A' : '#FFFFFF';
    const fittedL1 = fitCanvasFontSize(ctx, labelText, 500, labelSize, '"Plus Jakarta Sans", sans-serif', labelMaxW, m.sp(9.5, 9.5));
    const finalLabel = ellipsizeCanvasText(ctx, labelText, labelMaxW);
    ctx.fillText(finalLabel, labelStartX, baselineY);

    ctx.beginPath();
    ctx.arc(x + p + dotR, baselineY - fittedL1 * 0.34, dotR, 0, Math.PI * 2);
    ctx.fillStyle = dotColor;
    ctx.fill();
  };

  const hasDaylight = Boolean(current.sunriseTime && current.sunsetTime);
  const drawHeroDaylightBar = (bx: number, by: number, bw: number, bh: number) => {
    const labelSize = clamp(bh * 0.78, m.sp(11, 10), m.sp(13.5, 12));
    const leftLbl = isDay ? `☀ ${current.sunriseTime}` : `☾ ${current.sunsetTime}`;
    const rightLbl = isDay ? `${current.sunsetTime} ☾` : `${current.sunriseTime} ☀`;
    const cy = by + bh * 0.5;
    const baseline = cy + labelSize * 0.34;

    ctx.font = `400 ${labelSize}px "JetBrains Mono", monospace`;
    ctx.fillStyle = isDay ? 'rgba(254, 243, 199, 0.92)' : 'rgba(199, 210, 254, 0.92)';
    ctx.textAlign = 'left';
    ctx.fillText(leftLbl, bx, baseline);
    const leftW = ctx.measureText(leftLbl).width;

    ctx.fillStyle = isDay ? 'rgba(224, 242, 254, 0.92)' : 'rgba(254, 243, 199, 0.92)';
    ctx.textAlign = 'right';
    ctx.fillText(rightLbl, bx + bw, baseline);
    const rightW = ctx.measureText(rightLbl).width;
    ctx.textAlign = 'left';

    const gapPx = clamp(m.u(8), 6, 14);
    const trackLeft = bx + leftW + gapPx;
    const trackRight = bx + bw - rightW - gapPx;
    const trackW = trackRight - trackLeft;
    if (trackW < 24) return;

    const trackH = clamp(m.u(5), 3.5, 8);
    drawRoundRect(ctx, trackLeft, cy - trackH * 0.5, trackW, trackH, trackH);
    ctx.fillStyle = 'rgba(255, 255, 255, 0.24)';
    ctx.fill();

    if (typeof current.daylightProgress === 'number') {
      const prog = clamp(current.daylightProgress, 0, 1);
      const fillW = Math.max(trackH, trackW * prog);
      const fillGrad = ctx.createLinearGradient(trackLeft, cy, trackRight, cy);
      if (isDay) {
        fillGrad.addColorStop(0, '#F59E0B');
        fillGrad.addColorStop(0.55, '#FDE047');
        fillGrad.addColorStop(1, '#FB923C');
      } else {
        fillGrad.addColorStop(0, '#6366F1');
        fillGrad.addColorStop(0.58, '#38BDF8');
        fillGrad.addColorStop(1, '#FDE68A');
      }
      drawRoundRect(ctx, trackLeft, cy - trackH * 0.5, fillW, trackH, trackH);
      ctx.fillStyle = fillGrad;
      ctx.fill();

      const dotX = clamp(trackLeft + trackW * prog, trackLeft + trackH, trackRight - trackH);
      ctx.beginPath();
      ctx.arc(dotX, cy, trackH * 1.45, 0, Math.PI * 2);
      ctx.fillStyle = isDay ? 'rgba(253, 224, 71, 0.45)' : 'rgba(125, 211, 252, 0.45)';
      ctx.fill();
      ctx.beginPath();
      ctx.arc(dotX, cy, trackH * 0.9, 0, Math.PI * 2);
      ctx.fillStyle = isDay ? '#FEF08A' : '#E0F2FE';
      ctx.fill();
    }
  };

  if (isTallHero) {
    const advBoxH = showAdvisory ? clamp(m.u(46), 38, 58) : 0;
    const dayBarH = hasDaylight ? clamp(m.u(20), 15, 34) : 0;
    const dayBarGap = hasDaylight ? clamp(m.u(13), 10, 22) : 0;
    const dayBarBottom = y + h - p - (showAdvisory ? advBoxH + m.u(8) : 0);
    const aboveBarBottom = dayBarBottom - (hasDaylight ? dayBarH + dayBarGap : 0);
    const aqRowGap = subSize * 1.48;
    const infoBottomY = aq ? aboveBarBottom - aqRowGap : aboveBarBottom;
    const condBaseline = infoBottomY - subSize * 1.38;

    const bandTop = subRowY + 6;
    const bandBottom = condBaseline - m.sp(15, 13.5) * 1.05;
    const bandH = Math.max(38, bandBottom - bandTop);
    const rowCenterY = (bandTop + bandBottom) * 0.5;

    const fittedIcon = Math.min(iconSize, bandH * 0.92);
    const tempColW = Math.max(70, innerW - fittedIcon * 1.05);
    const fittedTempSize = fitCanvasFontSize(ctx, tempText, 500, tempSize, '"Outfit", sans-serif', tempColW, m.sp(28, 26));
    ctx.fillStyle = '#FFFFFF';
    ctx.textAlign = 'left';
    ctx.font = `500 ${fittedTempSize}px "Outfit", sans-serif`;
    ctx.fillText(tempText, x + p, rowCenterY + fittedTempSize * 0.36);

    drawWeatherGlyph(ctx, x + w - p - fittedIcon * 0.5, rowCenterY, fittedIcon, current.condition, false, isDay);

    const rangeLine = `${tr('Feels', 'Odczuw.')} ${formatTemp(current.feelsLikeC, units)} · ${tr('H', 'Maks.')} ${formatTemp(current.highC, units)} / ${tr('L', 'Min.')} ${formatTemp(current.lowC, units)}`;
    ctx.fillStyle = '#FFFFFF';
    drawFittedText(ctx, condLbl, x + p, condBaseline, 500, m.sp(15, 13.5), '"Outfit", sans-serif', innerW, m.sp(12.5, 12));
    ctx.fillStyle = 'rgba(239, 246, 255, 0.92)';
    drawFittedText(ctx, rangeLine, x + p, infoBottomY, 400, subSize, '"Plus Jakarta Sans", sans-serif', innerW, m.sp(10.5, 10.5));

    if (aq) {
      drawHeroAqRow(aboveBarBottom);
    }

    if (hasDaylight) {
      drawHeroDaylightBar(x + p, dayBarBottom - dayBarH, innerW, dayBarH);
    }

    if (showAdvisory) {
      const advY = y + h - p - advBoxH;
      if (hitboxes) {
        hitboxes.advisory = { x: x + p, y: advY, w: innerW, h: advBoxH };
      }
      drawRoundRect(ctx, x + p, advY, innerW, advBoxH, clamp(m.u(10), 8, 14));
      ctx.fillStyle = 'rgba(15, 23, 42, 0.24)';
      ctx.fill();
      const advPadX = Math.max(7, m.u(9));
      const advPadY = Math.max(4, m.u(5));
      const warnColor = topImgw
        ? topImgw.level === 3
          ? '#FCA5A5'
          : topImgw.level === 2
          ? '#FDBA74'
          : '#FDE68A'
        : '#FDE68A';
      const heroBiomet = computeDriverBiometAdvice(city, units);
      const biometDotColor =
        heroBiomet.level === 2 ? '#F43F5E' : heroBiomet.level === 1 ? '#F59E0B' : '#10B981';
      const dotR = clamp(m.u(3.5), 3, 5);
      const dotReserve = dotR * 2 + 8;
      drawAdvisoryBlock(
        ctx,
        city,
        x + p + advPadX,
        advY + advPadY,
        advY + advBoxH - advPadY,
        Math.max(40, innerW - advPadX * 2 - dotReserve),
        m.sp(11.8, 11),
        m.sp(9.5, 9),
        m.sp(9.2, 8.8),
        warnColor,
        '#E2E8F0',
        '#FDE68A'
      );
      ctx.beginPath();
      ctx.arc(x + p + innerW - advPadX - dotR, advY + advBoxH * 0.5, dotR, 0, Math.PI * 2);
      ctx.fillStyle = biometDotColor;
      ctx.fill();
    }
  } else {
    const showWideDayBar = !compactImgwSubtitle && hasDaylight && h >= Math.max(208, m.u(200));
    const dayBarH = showWideDayBar ? clamp(m.u(20), 15, 34) : 0;
    const dayBarGap = showWideDayBar ? clamp(m.u(12), 10, 21) : 0;
    const barBottom = y + h - p * 0.65;
    const aboveBarBottom = showWideDayBar ? barBottom - dayBarH - dayBarGap : y + h - p * 0.85;
    const aqRowGap = subSize * 1.48;
    const bottomLineY = aq ? aboveBarBottom - aqRowGap : aboveBarBottom;

    const bandTop = subRowY + 4;
    const bandBottom = bottomLineY - subSize * 1.05;
    const bandH = Math.max(38, bandBottom - bandTop);
    const rowCenterY = (bandTop + bandBottom) * 0.5;

    const effectiveIconSize = Math.max(36, Math.min(iconSize, bandH * 0.94));
    const effectiveTempMax = Math.max(m.sp(26, 24), Math.min(tempSize, bandH * 0.88));
    const tempColW = Math.max(70, innerW - effectiveIconSize * 1.05);
    const fittedTempSize = fitCanvasFontSize(ctx, tempText, 500, effectiveTempMax, '"Outfit", sans-serif', tempColW, m.sp(26, 24));
    ctx.fillStyle = '#FFFFFF';
    ctx.textAlign = 'left';
    ctx.font = `500 ${fittedTempSize}px "Outfit", sans-serif`;
    ctx.fillText(tempText, x + p, rowCenterY + fittedTempSize * 0.36);

    drawWeatherGlyph(ctx, x + w - p - effectiveIconSize * 0.5, rowCenterY, effectiveIconSize, current.condition, false, isDay);

    const compactSunTag =
      hasDaylight && !showWideDayBar
        ? isDay
          ? ` · ${tr('Sunset', 'Zachód')} ${current.sunsetTime}`
          : ` · ${tr('Sunrise', 'Wschód')} ${current.sunriseTime}`
        : '';
    const detailLine =
      innerW < 270
        ? `${condLbl} · ${formatTemp(current.highC, units)} / ${formatTemp(current.lowC, units)}${compactSunTag}`
        : `${condLbl} · ${tr('Feels', 'Odcz.')} ${formatTemp(current.feelsLikeC, units)} · ${formatTemp(current.highC, units)} / ${formatTemp(current.lowC, units)}${compactSunTag}`;
    ctx.fillStyle = 'rgba(239, 246, 255, 0.92)';
    drawFittedText(ctx, detailLine, x + p, bottomLineY, 400, subSize, '"Plus Jakarta Sans", sans-serif', innerW, m.sp(10.5, 10.5));

    if (aq) {
      drawHeroAqRow(aboveBarBottom);
    }

    if (showWideDayBar) {
      drawHeroDaylightBar(x + p, barBottom - dayBarH, innerW, dayBarH);
    }
  }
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
  palette: CarUiPalette,
  m: CarMetrics
) {
  drawSurfaceCard(ctx, x, y, w, h, r, palette);

  const p = clamp(m.u(13), 9, h * 0.1);
  const left = x + p;
  const right = x + w - p;
  const innerW = Math.max(80, right - left);
  const titleSize = clamp(h * 0.105, m.sp(13.5, 13), m.sp(16.5, 14.5));
  const metaSize = clamp(h * 0.075, m.sp(11, 10.5), m.sp(13.5, 12));

  const peak = Math.max(...city.nowcast60m.map((pt) => pt.mmPerHour), 0);
  const peakText = `${tr('Peak', 'Maks.')} ${formatRainRate(peak, units)}`;
  ctx.font = `500 ${metaSize}px "JetBrains Mono", monospace`;
  const peakW = Math.min(ctx.measureText(peakText).width, innerW * 0.42);

  const headerY = y + p + titleSize * 0.85;
  ctx.fillStyle = palette.textPrimary;
  ctx.textAlign = 'left';
  drawFittedText(ctx, translateRainHeadline(city.current.rainSummaryHeadline), left, headerY, 400, titleSize, '"Outfit", sans-serif', Math.max(60, innerW - peakW - 10), m.sp(12, 11.5));

  ctx.fillStyle = palette.rainAccent;
  ctx.textAlign = 'right';
  drawFittedText(ctx, peakText, right, headerY, 500, metaSize, '"JetBrains Mono", monospace', peakW + 4, m.sp(10, 10));

  const showSub = h >= 150;
  const subY = headerY + metaSize * 1.25;
  if (showSub) {
    ctx.fillStyle = palette.textSecondary;
    ctx.textAlign = 'left';
    drawFittedText(ctx, tr('60-min rain intensity · 5-min intervals', 'Opady w 60 min · co 5 min'), left, subY, 400, metaSize, '"Plus Jakarta Sans", sans-serif', innerW, m.sp(10, 10));
  }

  const chartTop = (showSub ? subY : headerY) + clamp(m.u(12), 10, 16);
  const chartBottom = Math.max(chartTop + 22, y + h - p - metaSize * 1.38);
  const chartH = Math.max(20, chartBottom - chartTop);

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
  const gap = clamp(m.u(5), 3.5, 7);
  const bw = Math.max(4, (innerW - gap * (pts.length - 1)) / pts.length);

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

  const axisY = y + h - p * 0.6;
  const nowLbl = tr('Now', 'Teraz');
  const labels = innerW < 230 ? [nowLbl, '+30m', '+60m'] : [nowLbl, '+15m', '+30m', '+45m', '+60m'];
  ctx.fillStyle = palette.textSecondary;
  ctx.font = `400 ${metaSize}px "JetBrains Mono", monospace`;
  labels.forEach((lbl, idx) => {
    ctx.textAlign = idx === 0 ? 'left' : idx === labels.length - 1 ? 'right' : 'center';
    const lx = left + innerW * (idx / (labels.length - 1));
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
  palette: CarUiPalette,
  m: CarMetrics,
  headingDeg: number | null = 35,
  hitboxes?: BentoHitboxes
) {
  const { current } = city;
  const tileW = Math.max(60, (w - gap) / 2);
  const tileH = Math.max(48, (h - gap) / 2);
  const sr = clamp(r * 0.85, 11, Math.min(tileW, tileH) * 0.25);

  const roadColor =
    current.roadCondition === 'Icy' ||
    current.roadCondition === 'Standing Water' ||
    current.roadCondition === 'Slushy'
      ? palette.warnStatus
      : current.roadCondition === 'Snowy' ||
        current.roadCondition === 'Wet' ||
        current.roadCondition === 'Damp'
      ? palette.rainAccent
      : palette.dryStatus;
  const sunGlare = computeSunGlareAdvice(city, headingDeg);
  const visColor =
    current.visibilityKm < 1.5 ||
    (current.condition === 'fog' && current.visibilityKm < 4.0) ||
    Boolean(sunGlare?.isActiveGlare)
      ? palette.warnStatus
      : current.visibilityKm < 4.0 || current.condition === 'fog'
      ? palette.rainAccent
      : palette.textPrimary;
  const visStatus = sunGlare?.isActiveGlare
    ? sunGlare.shortTag
    : sunGlare?.isLowSun && current.visibilityKm >= 6
    ? sunGlare.shortTag
    : translateVisibilityStatus(current.visibilityKm);
  const wDir = translateWindDir(current.windDirection);
  const relWind = computeRelativeWind(current.windDirection, headingDeg);
  const windDirDisplay = relWind?.shortTag ?? wDir;
  const crosswindLabel =
    current.windGustKmh >= 60
      ? tr('Strong crosswind!', 'Silny wiatr boczny!')
      : current.windGustKmh >= 45
      ? tr('Crosswind gusts', 'Wiatr boczny')
      : null;
  const windColor = crosswindLabel ? palette.warnStatus : palette.textPrimary;
  const windDetail =
    crosswindLabel && relWind?.isRelativeToCar
      ? `${relWind.shortTag} · ${formatSpeed(current.windGustKmh, units)}`
      : crosswindLabel
      ? `${crosswindLabel} · ${formatSpeed(current.windGustKmh, units)}`
      : tileW < 155
      ? `${windDirDisplay} · ${tr('G', 'P')} ${formatSpeed(current.windGustKmh, units)}`
      : `${windDirDisplay} · ${tr('Gusts', 'Porywy')} ${formatSpeed(current.windGustKmh, units)}`;

  const spread = current.tempC - current.dewPointC;
  const windshield =
    current.tempC <= 1 && (current.humidity >= 85 || spread <= 2)
      ? { label: tr('Windshield frost risk', 'Ryzyko szronu szyb'), high: true }
      : spread <= 2 || (current.humidity >= 88 && current.tempC <= 14)
      ? { label: tr('Fogging risk', 'Parowanie szyb'), high: true }
      : spread <= 4 && current.humidity >= 78
      ? { label: tr('Mild fogging', 'Możliwe parowanie'), high: false }
      : null;
  const windshieldDetail = windshield
    ? windshield.high
      ? `${windshield.label} · A/C`
      : windshield.label
    : tr('Clear glass', 'Szyby czyste');
  const humidityColor = palette.textPrimary;
  const humidityDetail = `${tr('Dew pt', 'Punkt rosy')} ${formatTemp(current.dewPointC, units)}`;

  const pressureArrow =
    current.pressureTrend === 'Rising' ? '↗' : current.pressureTrend === 'Falling' ? '↘' : '→';
  const pressureTrendWord =
    current.pressureTrend === 'Rising'
      ? tr('↗ Rising', '↗ Rośnie')
      : current.pressureTrend === 'Falling'
      ? tr('↘ Falling', '↘ Spada')
      : tr('→ Steady', '→ Stabilne');
  const pressureBadgeColor =
    current.pressureTrend === 'Falling'
      ? palette.warnStatus
      : current.pressureTrend === 'Rising'
      ? palette.rainAccent
      : palette.textDetail;
  const humidityTag = `${tr('Dew', 'Rosa')} ${formatTemp(current.dewPointC, units)}`;
  const humidityTagColor = palette.textSecondary;

  const tiles = [
    { label: tr('Road Surface', 'Nawierzchnia'), value: translateRoadCondition(current.roadCondition), detail: windshieldDetail, valueColor: roadColor },
    { label: tr('Visibility', 'Widoczność'), value: formatDistance(current.visibilityKm, units), detail: visStatus, valueColor: visColor },
    { label: tr('Wind', 'Wiatr'), value: formatSpeed(current.windKmh, units), detail: windDetail, valueColor: windColor },
    { label: tr('Humidity', 'Wilgotność'), value: `${current.humidity}%`, detail: humidityDetail, valueColor: humidityColor },
  ];

  tiles.forEach((tile, idx) => {
    const col = idx % 2;
    const row = Math.floor(idx / 2);
    const tx = x + col * (tileW + gap);
    const ty = y + row * (tileH + gap);
    if (idx === 3 && hitboxes) {
      hitboxes.biometTile = { x: tx, y: ty, w: tileW, h: tileH };
    }
    drawSurfaceCard(ctx, tx, ty, tileW, tileH, sr, palette);

    const p = clamp(m.u(11), 8, Math.min(tileW, tileH) * 0.12);
    const innerW = Math.max(40, tileW - p * 2);
    const lblSize = clamp(tileH * 0.155, m.sp(11, 10.5), m.sp(13.8, 12));
    const valSize = clamp(tileH * 0.255, m.sp(15, 14), m.sp(22.5, 19));
    const detSize = clamp(tileH * 0.145, m.sp(10.5, 10), m.sp(13, 11.5));

    const labelBaseline = ty + p + lblSize * 0.85;
    if (idx === 3 && tileH >= 86) {
      const compactPad = clamp(m.u(9.5), 7, tileH * 0.095);
      const stackInnerW = Math.max(40, tileW - compactPad * 2);
      const topLblSize = clamp(tileH * 0.132, m.sp(10.5, 10), m.sp(13, 11.5));
      const tagSize = clamp(topLblSize * 0.9, m.sp(9.5, 9), m.sp(11.5, 10.5));
      const humValSize = clamp(tileH * 0.215, m.sp(14.5, 13.5), m.sp(22, 18.5));
      const pressValSize = clamp(tileH * 0.195, m.sp(13.5, 12.5), m.sp(20, 17));

      const topHeaderY = ty + compactPad + topLblSize * 0.85;
      const divY = ty + tileH * 0.53;
      const humValY = Math.min(divY - Math.max(5, tileH * 0.06), topHeaderY + humValSize * 1.15);

      const biomet = computeDriverBiometAdvice(city, units);
      const pressTitle = biomet.level >= 2 ? tr('Biomet ⚠', 'Biomet ⚠') : tr('Pressure', 'Ciśnienie');
      const trendDisplay =
        biomet.level >= 2
          ? tileW < 150
            ? `${pressureArrow} ${biomet.score}`
            : tr('Fatigue risk', 'Niekorzystny')
          : biomet.level === 1 && tileW >= 150
          ? `${pressureArrow} ${tr('Neutral', 'Obojętny')}`
          : tileW < 150
          ? pressureArrow
          : pressureTrendWord;
      const tagMaxW = stackInnerW * 0.56;
      const minTagSize = m.sp(9, 8.8);
      const fitTagSize = (txt: string) => {
        let s = tagSize;
        ctx.font = `400 ${s}px "Plus Jakarta Sans", sans-serif`;
        while (s > minTagSize && ctx.measureText(txt).width > tagMaxW) {
          s -= 0.5;
          ctx.font = `400 ${s}px "Plus Jakarta Sans", sans-serif`;
        }
        return s;
      };
      const unifiedTagSize = Math.min(fitTagSize(humidityTag), fitTagSize(trendDisplay));

      ctx.font = `400 ${unifiedTagSize}px "Plus Jakarta Sans", sans-serif`;
      const humTagW = Math.min(ctx.measureText(humidityTag).width, tagMaxW) + 6;
      ctx.textAlign = 'left';
      ctx.fillStyle = palette.textSecondary;
      drawFittedText(ctx, tile.label, tx + compactPad, topHeaderY, 400, topLblSize, '"Plus Jakarta Sans", sans-serif', Math.max(30, stackInnerW - humTagW), m.sp(9.5, 9.5));
      ctx.textAlign = 'right';
      ctx.fillStyle = humidityTagColor;
      drawFittedText(ctx, humidityTag, tx + tileW - compactPad, topHeaderY, 400, unifiedTagSize, '"Plus Jakarta Sans", sans-serif', tagMaxW, minTagSize);

      ctx.textAlign = 'left';
      ctx.fillStyle = tile.valueColor;
      drawFittedText(ctx, tile.value, tx + compactPad, humValY, 500, humValSize, '"Outfit", sans-serif', stackInnerW, m.sp(12, 11.5));

      ctx.strokeStyle = palette.divider;
      ctx.lineWidth = 1;
      ctx.beginPath();
      ctx.moveTo(tx + compactPad, divY);
      ctx.lineTo(tx + tileW - compactPad, divY);
      ctx.stroke();

      const pressLblY = divY + Math.max(5, tileH * 0.055) + topLblSize * 0.85;
      const pressValY = ty + tileH - compactPad * 0.72;
      ctx.font = `400 ${unifiedTagSize}px "Plus Jakarta Sans", sans-serif`;
      const trendW = Math.min(ctx.measureText(trendDisplay).width, tagMaxW) + 6;

      ctx.textAlign = 'left';
      ctx.fillStyle = palette.textSecondary;
      drawFittedText(ctx, pressTitle, tx + compactPad, pressLblY, 400, topLblSize, '"Plus Jakarta Sans", sans-serif', Math.max(30, stackInnerW - trendW), m.sp(9.5, 9.5));
      ctx.textAlign = 'right';
      ctx.fillStyle = biomet.level >= 2 ? palette.warnStatus : humidityTagColor;
      drawFittedText(ctx, trendDisplay, tx + tileW - compactPad, pressLblY, 400, unifiedTagSize, '"Plus Jakarta Sans", sans-serif', tagMaxW, minTagSize);

      ctx.textAlign = 'left';
      ctx.fillStyle = biomet.level >= 2 || current.pressureTrend === 'Falling' ? palette.warnStatus : palette.textPrimary;
      drawFittedText(ctx, `${current.pressureHpa ?? 1013} hPa`, tx + compactPad, pressValY, 500, pressValSize, '"Outfit", sans-serif', stackInnerW, m.sp(12, 11.5));
      return;
    }

    if (idx === 3) {
      // Ultra-short tile fallback (< 86px, e.g. 800x480 Coolwalk Split): dual titled columns
      const pressTitle = tr('Pressure', 'Ciśnienie');
      const pressVal = `${current.pressureHpa ?? 1013} hPa ${pressureArrow}`;
      ctx.textAlign = 'left';
      ctx.fillStyle = palette.textSecondary;
      drawFittedText(ctx, tile.label, tx + p, labelBaseline, 400, lblSize, '"Plus Jakarta Sans", sans-serif', innerW * 0.48, m.sp(9.5, 9.5));
      ctx.textAlign = 'right';
      drawFittedText(ctx, pressTitle, tx + tileW - p, labelBaseline, 400, lblSize, '"Plus Jakarta Sans", sans-serif', innerW * 0.48, m.sp(9.5, 9.5));

      const midY = ty + tileH * 0.58 + valSize * 0.14;
      ctx.textAlign = 'left';
      ctx.fillStyle = tile.valueColor;
      drawFittedText(ctx, tile.value, tx + p, midY, 500, valSize * 0.9, '"Outfit", sans-serif', innerW * 0.44, m.sp(12, 11.5));
      ctx.textAlign = 'right';
      ctx.fillStyle = pressureBadgeColor;
      drawFittedText(ctx, pressVal, tx + tileW - p, midY, 500, valSize * 0.72, '"Outfit", sans-serif', innerW * 0.54, m.sp(11, 10.5));

      ctx.textAlign = 'left';
      ctx.fillStyle = palette.textDetail;
      drawFittedText(ctx, tile.detail, tx + p, ty + tileH - p * 0.62, 400, detSize, '"Plus Jakarta Sans", sans-serif', innerW, m.sp(9.5, 9.5));
      return;
    }

    const labelMaxW = idx === 2 && relWind ? Math.max(36, innerW - clamp(m.u(26), 20, 34)) : innerW;
    ctx.textAlign = 'left';
    ctx.fillStyle = palette.textSecondary;
    drawFittedText(ctx, tile.label, tx + p, labelBaseline, 400, lblSize, '"Plus Jakarta Sans", sans-serif', labelMaxW, m.sp(10, 10));

    if (idx === 2 && relWind) {
      const badgeR = clamp(lblSize * 0.78, 9, 14);
      const bcx = tx + tileW - p - badgeR;
      const bcy = ty + p + badgeR * 0.92;
      const arrowColor =
        crosswindLabel || (relWind.isCrosswind && current.windGustKmh >= 40)
          ? palette.warnStatus
          : relWind.isRelativeToCar
          ? palette.rainAccent
          : palette.textSecondary;
      drawDirectionalArrowBadge(ctx, bcx, bcy, badgeR, relWind.arrowDeg, palette.slotBg, arrowColor);
    }

    ctx.fillStyle = tile.valueColor;
    drawFittedText(ctx, tile.value, tx + p, ty + tileH * 0.56 + valSize * 0.16, 500, valSize, '"Outfit", sans-serif', innerW, m.sp(12.5, 12));

    ctx.fillStyle = palette.textDetail;
    drawFittedText(ctx, tile.detail, tx + p, ty + tileH - p * 0.92, 400, detSize, '"Plus Jakarta Sans", sans-serif', innerW, m.sp(10, 10));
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
  palette: CarUiPalette,
  m: CarMetrics,
  showAdvisory = true,
  hitboxes?: BentoHitboxes
) {
  drawSurfaceCard(ctx, x, y, w, h, r, palette);

  const p = clamp(m.u(13), 9, h * 0.1);
  const left = x + p;
  const right = x + w - p;
  const innerW = Math.max(80, right - left);
  const titleSize = clamp(h * 0.105, m.sp(13.5, 13), m.sp(16.5, 14.5));
  const metaSize = clamp(h * 0.075, m.sp(11, 10.5), m.sp(13, 11.5));

  const slotCount = innerW < 305 ? 4 : 5;
  const slots = city.hourly.slice(0, slotCount);
  const headerY = y + p + titleSize * 0.85;

  ctx.fillStyle = palette.textPrimary;
  ctx.textAlign = 'left';
  drawFittedText(ctx, tr(`Next ${slots.length} Hours`, `Kolejne ${slots.length} godz.`), left, headerY, 400, titleSize, '"Outfit", sans-serif', innerW * 0.6, m.sp(12, 11.5));

  ctx.fillStyle = palette.textSecondary;
  ctx.textAlign = 'right';
  drawFittedText(ctx, tr('Temp · Rain %', 'Temp. · Deszcz %'), right, headerY, 400, metaSize, '"Plus Jakarta Sans", sans-serif', innerW * 0.38, m.sp(10, 10));

  const slotGap = clamp(m.u(6.5), 5, 9);
  const slotW = Math.max(36, (innerW - slotGap * (slots.length - 1)) / Math.max(1, slots.length));
  const slotTop = headerY + titleSize * 0.28 + clamp(m.u(6), 5, 10);
  const hasImgw = (city.imgwWarnings?.length ?? 0) > 0;
  const advisoryH = showAdvisory ? clamp(h * (hasImgw ? 0.255 : 0.225), m.sp(30, 26), m.sp(52, 42)) : 0;
  const slotBottom = Math.max(slotTop + 44, y + h - p * 0.65 - advisoryH);
  const slotH = Math.max(44, slotBottom - slotTop);
  const slotR = clamp(m.u(13), 10, 16);

  const narrowSlots = slotW < 62;
  const timeSize = clamp(slotH * 0.165, m.sp(12, 11.5), m.sp(14.5, 13));
  const tempSlotSize = clamp(slotH * 0.235, m.sp(16, 15), m.sp(20, 17.5));
  const rainSlotSize = clamp(slotH * 0.165, m.sp(12, 11.5), m.sp(14.5, 13));

  const innerPadY = clamp(slotH * 0.08, 6, 12);
  const timeY = slotTop + innerPadY + timeSize * 0.84;
  const chanceY = slotBottom - innerPadY - rainSlotSize * 0.08;
  const tempGap = Math.max(4, slotH * 0.055);
  const tempY = Math.max(timeY + tempSlotSize * 1.15, chanceY - rainSlotSize * 0.92 - tempGap);
  const iconBandTop = timeY + timeSize * 0.16;
  const iconBandBottom = tempY - tempSlotSize * 0.78;
  const iconBandH = Math.max(16, iconBandBottom - iconBandTop);
  const gSize = clamp(Math.min(slotH * 0.3, slotW * 0.54, iconBandH * 0.84), 16, 36);
  const baseGlyphCy = (iconBandTop + iconBandBottom) * 0.5;

  slots.forEach((slot, idx) => {
    const sx = left + idx * (slotW + slotGap);
    drawRoundRect(ctx, sx, slotTop, slotW, slotH, slotR);
    ctx.fillStyle = palette.slotBg;
    ctx.fill();

    const cx = sx + slotW / 2;
    ctx.textAlign = 'center';
    ctx.fillStyle = palette.textSecondary;
    drawFittedText(ctx, compactHourLabel(translateHourLabel(slot.time), narrowSlots), cx, timeY, 400, timeSize, '"JetBrains Mono", monospace', slotW - 6, 10.5);

    const glyphOffset = slot.condition === 'cloudy' ? gSize * 0.06 : 0;
    drawWeatherGlyph(ctx, cx, baseGlyphCy + glyphOffset, gSize, slot.condition, !palette.isDark);

    ctx.fillStyle = palette.textPrimary;
    drawFittedText(ctx, formatTemp(slot.tempC, units), cx, tempY, 500, tempSlotSize, '"Outfit", sans-serif', slotW - 6, 13);

    ctx.fillStyle = palette.rainAccent;
    drawFittedText(ctx, `${slot.rainChance}%`, cx, chanceY, 400, rainSlotSize, '"JetBrains Mono", monospace', slotW - 6, 10.5);
  });

  if (showAdvisory) {
    const topImgw = city.imgwWarnings?.[0] ?? null;
    const warnColor = topImgw
      ? topImgw.level === 3
        ? palette.isDark
          ? '#FCA5A5'
          : '#B91C1C'
        : topImgw.level === 2
        ? palette.isDark
          ? '#FDBA74'
          : '#C2410C'
        : palette.advisoryText
      : palette.advisoryText;
    const advTop = slotBottom + Math.max(4, m.u(5));
    const advBottom = Math.max(advTop + 16, y + h - p * 0.45);
    if (hitboxes) {
      hitboxes.advisory = {
        x: x + p * 0.5,
        y: advTop - 3,
        w: w - p,
        h: Math.max(20, y + h - advTop + 3),
      };
    }
    const hourlyBiomet = computeDriverBiometAdvice(city, units);
    const biometDotColor =
      hourlyBiomet.level === 2 ? '#F43F5E' : hourlyBiomet.level === 1 ? '#F59E0B' : '#10B981';
    const dotR = clamp(m.u(3.5), 3, 5);
    const dotReserve = dotR * 2 + 8;
    drawAdvisoryBlock(
      ctx,
      city,
      left,
      advTop,
      advBottom,
      Math.max(40, innerW - dotReserve),
      clamp(h * 0.095, m.sp(12, 11.5), m.sp(14.5, 13)),
      m.sp(9.5, 9),
      m.sp(9.2, 8.8),
      warnColor,
      palette.textSecondary,
      palette.advisoryText
    );
    ctx.beginPath();
    ctx.arc(left + innerW - dotR, (advTop + advBottom) * 0.5, dotR, 0, Math.PI * 2);
    ctx.fillStyle = biometDotColor;
    ctx.fill();
  }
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
  openWeatherConfigured: boolean,
  imgwManifest?: ImgwRadarManifest | null,
  headingDeg = 35,
  isPlaying = true
) {
  ctx.fillStyle = palette.radarBg;
  ctx.fillRect(0, 0, w, h);

  const m = createCarMetrics(w, h);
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
    openWeatherConfigured,
    undefined,
    imgwManifest
  );

  if (!tileResult.drewBasemap) {
    ctx.strokeStyle = palette.radarGrid;
    ctx.lineWidth = 1;
    const step = Math.max(28, m.u(42));
    for (let gx = 0; gx < w; gx += step) {
      ctx.beginPath();
      ctx.moveTo(gx, 0);
      ctx.lineTo(gx, h);
      ctx.stroke();
    }
    for (let gy = 0; gy < h; gy += step) {
      ctx.beginPath();
      ctx.moveTo(0, gy);
      ctx.lineTo(w, gy);
      ctx.stroke();
    }

    ctx.strokeStyle = palette.radarRoadPrimary;
    ctx.lineWidth = Math.max(2, m.u(3));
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

  // Vehicle Heading-Up Driving Cone + Rotated Chevron
  const vr = clamp(m.u(13), 10, 16);
  const headingRad = (headingDeg * Math.PI) / 180;
  ctx.save();
  ctx.translate(cx, cy);
  ctx.rotate(headingRad);

  const coneLen = Math.min(radius * 0.78, 125);
  const coneGrad = ctx.createRadialGradient(0, 0, vr * 0.5, 0, -coneLen * 0.45, coneLen);
  coneGrad.addColorStop(0, 'rgba(56, 189, 248, 0.36)');
  coneGrad.addColorStop(0.65, 'rgba(37, 99, 235, 0.16)');
  coneGrad.addColorStop(1, 'rgba(37, 99, 235, 0)');
  ctx.fillStyle = coneGrad;
  ctx.beginPath();
  ctx.moveTo(0, 0);
  ctx.arc(0, 0, coneLen, -Math.PI * 0.67, -Math.PI * 0.33);
  ctx.closePath();
  ctx.fill();

  ctx.beginPath();
  ctx.arc(0, 0, vr, 0, Math.PI * 2);
  ctx.fillStyle = palette.vehicleDiscBg;
  ctx.fill();
  ctx.lineWidth = clamp(m.u(2.6), 2, 3.2);
  ctx.strokeStyle = '#2563EB';
  ctx.stroke();

  ctx.beginPath();
  ctx.moveTo(0, -vr * 0.52);
  ctx.lineTo(vr * 0.42, vr * 0.38);
  ctx.lineTo(0, vr * 0.18);
  ctx.lineTo(-vr * 0.42, vr * 0.38);
  ctx.closePath();
  ctx.fillStyle = '#2563EB';
  ctx.fill();
  ctx.restore();

  // Top-left Heading & Rain-Ahead Badge
  const compass = bearingToCompass(headingDeg);
  const nextRain = city.nowcast60m.find((pt) => pt.mmPerHour >= 0.3);
  const aheadLabel =
    city.current.rainRateMmH >= 0.3
      ? tr('Rain ahead', 'Opady na trasie')
      : nextRain
      ? tr(`Rain in ~${nextRain.minuteOffset}m`, `Deszcz za ~${nextRain.minuteOffset}m`)
      : tr('Dry ahead', 'Sucho przed Tobą');
  const badgeText = `${tr('Heading', 'Kurs')} ${compass} · ${aheadLabel} · ${isPlaying ? '▶' : '❚❚'}`;
  const badgePad = clamp(m.u(12), 8, 16);
  const badgeH = clamp(m.u(32), 28, 38);
  const badgeSize = m.sp(12, 11);
  ctx.font = `400 ${badgeSize}px "Outfit", sans-serif`;
  const badgeW = Math.min(w * 0.55, ctx.measureText(badgeText).width + 24);
  drawRoundRect(ctx, badgePad, badgePad, badgeW, badgeH, clamp(m.u(12), 10, 14));
  ctx.fillStyle = palette.hudBg;
  ctx.fill();
  ctx.strokeStyle = palette.hudStroke;
  ctx.lineWidth = 1;
  ctx.stroke();
  ctx.textAlign = 'left';
  ctx.fillStyle = palette.rainAccent;
  drawFittedText(
    ctx,
    badgeText,
    badgePad + 12,
    badgePad + badgeH / 2 + badgeSize * 0.34,
    400,
    badgeSize,
    '"Outfit", sans-serif',
    badgeW - 24,
    10.5
  );

  // Rain Front / Storm Movement Direction Pill (below Heading badge)
  const windFromDeg = compassToDegrees(city.current.windDirection);
  if (windFromDeg !== null) {
    const moveDeg = (windFromDeg + 180) % 360;
    const fromLabel = translateWindDir(city.current.windDirection);
    const incomingSlot = city.nowcast60m.find((pt) => pt.minuteOffset > 0 && pt.mmPerHour >= 0.3);
    const firstAvg =
      city.nowcast60m.slice(0, 6).reduce((s, p) => s + p.mmPerHour, 0) /
      Math.max(1, Math.min(6, city.nowcast60m.length));
    const secondAvg =
      city.nowcast60m.slice(6).reduce((s, p) => s + p.mmPerHour, 0) /
      Math.max(1, city.nowcast60m.slice(6).length);

    let frontText: string;
    let isApproaching = false;
    if (city.current.rainRateMmH >= 0.3 && secondAvg < firstAvg * 0.55) {
      frontText = tr(`Easing · from ${fromLabel}`, `Opady słabną · od ${fromLabel}`);
    } else if (city.current.rainRateMmH >= 0.3) {
      frontText = tr(`Rain moving from ${fromLabel}`, `Front od ${fromLabel}`);
      isApproaching = true;
    } else if (incomingSlot) {
      frontText = tr(
        `Rain from ${fromLabel} · ~${incomingSlot.minuteOffset}m`,
        `Opady od ${fromLabel} · ~${incomingSlot.minuteOffset}m`
      );
      isApproaching = true;
    } else {
      frontText = tr(`Flow from ${fromLabel} · dry`, `Ruch od ${fromLabel} · sucho`);
    }

    const frontY = badgePad + badgeH + 6;
    const frontH = clamp(m.u(30), 26, 34);
    const arrowR = clamp(frontH * 0.35, 8, 12);
    ctx.font = `${isApproaching ? 500 : 400} ${badgeSize}px "Outfit", sans-serif`;
    const frontW = Math.min(w * 0.52, ctx.measureText(frontText).width + arrowR * 2 + 28);
    drawRoundRect(ctx, badgePad, frontY, frontW, frontH, frontH * 0.5);
    ctx.fillStyle = palette.hudBg;
    ctx.fill();
    ctx.strokeStyle = palette.hudStroke;
    ctx.lineWidth = 1;
    ctx.stroke();

    drawDirectionalArrowBadge(
      ctx,
      badgePad + 8 + arrowR,
      frontY + frontH * 0.5,
      arrowR,
      moveDeg,
      palette.slotBg,
      isApproaching ? palette.rainAccent : palette.textSecondary
    );

    const fTextX = badgePad + 8 + arrowR * 2 + 7;
    ctx.textAlign = 'left';
    ctx.fillStyle = isApproaching ? palette.rainAccent : palette.textPrimary;
    drawFittedText(
      ctx,
      frontText,
      fTextX,
      frontY + frontH * 0.5 + badgeSize * 0.34,
      isApproaching ? 500 : 400,
      badgeSize,
      '"Outfit", sans-serif',
      Math.max(40, badgePad + frontW - 10 - fTextX),
      10
    );

    // Storm & Hail Zone warning pill + dashed storm ring when active
    const stormHail = computeStormHailAdvice(city);
    if (stormHail) {
      const isSevere = stormHail.level >= 2;
      const pulse = 0.72 + 0.28 * Math.sin(tick * 2.4);
      const zoneRadius = clamp(Math.min(w, h) * 0.24, 58, 125);
      ctx.save();
      ctx.setLineDash([12, 8]);
      ctx.strokeStyle = isSevere
        ? `rgba(248, 113, 113, ${(0.7 * pulse).toFixed(2)})`
        : `rgba(251, 191, 36, ${(0.65 * pulse).toFixed(2)})`;
      ctx.lineWidth = isSevere ? 2.6 : 2.0;
      ctx.beginPath();
      ctx.arc(w * 0.5, h * 0.5, zoneRadius, 0, Math.PI * 2);
      ctx.stroke();
      ctx.restore();

      const stormY = frontY + frontH + 6;
      const stormH = clamp(m.u(28), 24, 32);
      ctx.font = `600 ${badgeSize}px "Outfit", sans-serif`;
      const stormW = Math.min(w * 0.52, ctx.measureText(stormHail.radarTag).width + 32);
      drawRoundRect(ctx, badgePad, stormY, stormW, stormH, stormH * 0.5);
      ctx.fillStyle = isSevere ? 'rgba(127, 29, 29, 0.90)' : 'rgba(120, 53, 15, 0.88)';
      ctx.fill();
      ctx.strokeStyle = isSevere ? '#F87171' : '#FBBF24';
      ctx.lineWidth = 1.25;
      ctx.stroke();

      ctx.beginPath();
      ctx.arc(badgePad + 13, stormY + stormH * 0.5, 4, 0, Math.PI * 2);
      ctx.fillStyle = isSevere ? '#FCA5A5' : '#FDE68A';
      ctx.fill();

      ctx.textAlign = 'left';
      ctx.fillStyle = '#FFFFFF';
      drawFittedText(
        ctx,
        stormHail.radarTag,
        badgePad + 23,
        stormY + stormH * 0.5 + badgeSize * 0.34,
        600,
        badgeSize,
        '"Outfit", sans-serif',
        Math.max(40, stormW - 30),
        10
      );
    }
  }

  // Floating One UI Radar HUD (centered compact pill on ultrawide 1280x480)
  const hudPad = clamp(m.u(12), 8, 16);
  const hudH = clamp(m.u(46), 40, 56);
  const hudCorner = clamp(m.u(16), 12, 20);
  const fullHudW = Math.max(160, w - hudPad * 2);
  const hudW = m.isUltraWide ? Math.min(fullHudW, clamp(m.u(820), 660, 860)) : fullHudW;
  const hudLeft = (w - hudW) * 0.5;
  drawRoundRect(ctx, hudLeft, h - hudPad - hudH, hudW, hudH, hudCorner);
  ctx.fillStyle = palette.hudBg;
  ctx.fill();
  ctx.strokeStyle = palette.hudStroke;
  ctx.lineWidth = 1;
  ctx.stroke();

  const offsetText =
    tileResult.activeFrameTimeLabel ??
    (offsetMin >= -2 && offsetMin <= 2
      ? tr('Now', 'Teraz')
      : offsetMin > 0
      ? `+${offsetMin} min`
      : `${offsetMin} min`);

  const sourceTag =
    provider === 'open-meteo' || provider === 'google-weather'
      ? 'RainViewer'
      : provider === 'imgw'
      ? 'IMGW RainGRS'
      : 'OpenWeather';
  const hudInnerPad = clamp(m.u(14), 10, 18);
  const hudInnerW = Math.max(100, hudW - hudInnerPad * 2);
  const titleSize = m.sp(14, 12.5);
  const subSize = m.sp(13, 11.5);
  const leftText = `${sourceTag} · ${city.name} (${translateRainHeadline(city.current.rainSummaryHeadline)})`;
  const rightText = `${offsetText} · ${formatRainRate(city.current.rainRateMmH, units)}`;

  ctx.font = `500 ${subSize}px "JetBrains Mono", monospace`;
  const rightMaxW = Math.min(ctx.measureText(rightText).width, hudInnerW * 0.44);
  const leftMaxW = Math.max(60, hudInnerW - rightMaxW - 12);
  const textY = h - hudPad - hudH / 2 + titleSize * 0.34;

  ctx.textAlign = 'left';
  ctx.fillStyle = palette.textPrimary;
  drawFittedText(ctx, leftText, hudLeft + hudInnerPad, textY, 600, titleSize, '"Outfit", sans-serif', leftMaxW, m.sp(11.5, 11));

  ctx.textAlign = 'right';
  ctx.fillStyle = palette.rainAccent;
  drawFittedText(ctx, rightText, hudLeft + hudW - hudInnerPad, textY, 500, subSize, '"JetBrains Mono", monospace', rightMaxW + 4, m.sp(10.5, 10.5));
}

/** Mirrors OneUiCarSurfaceRenderer.drawHighwayNightHud 1:1 on HTML5 Canvas */
function drawHighwayHudCanvas(
  ctx: CanvasRenderingContext2D,
  w: number,
  h: number,
  city: WeatherCityData,
  units: UnitSystem,
  headingDeg: number | null
) {
  const hudBg = '#05070B';
  const hudCard = '#0D121B';
  const hudStroke = 'rgba(255, 255, 255, 0.12)';
  const hudPrimary = '#E2E8F0';
  const hudSecondary = '#94A3B8';
  const hudAccent = '#38BDF8';
  const hudWarn = '#FBBF24';
  const hudDanger = '#F87171';
  const hudGood = '#34D399';

  ctx.fillStyle = hudBg;
  ctx.fillRect(0, 0, w, h);

  const m = createCarMetrics(w, h);
  const pad = clamp(m.u(12), 8, Math.min(w, h) * 0.035);
  const gap = clamp(m.u(10), 8, Math.min(w, h) * 0.03);
  const left = pad;
  const top = m.contentTop;
  const totalW = Math.max(180, w - pad * 2);
  const totalH = Math.max(150, h - pad - top);
  const corner = clamp(m.u(22), 14, 24);

  const current = city.current;
  const sunGlare = computeSunGlareAdvice(city, headingDeg);
  const stormHail = computeStormHailAdvice(city);
  const biomet = computeDriverBiometAdvice(city, units);
  const relWind = computeRelativeWind(current.windDirection, headingDeg);

  // Dimmed header row
  const headerSize = m.sp(15.5, 13.5);
  const headerY = top * 0.5 + headerSize * 0.34;
  const availHeaderW = Math.max(120, totalW - m.actionStripWidth - 10);
  const modeLabel = `${tr('Highway HUD', 'Tryb Autostrada · Noc')} · ${city.name}`;
  ctx.textAlign = 'left';
  ctx.fillStyle = hudSecondary;
  drawFittedText(ctx, modeLabel, left + 4, headerY, 500, headerSize, '"Outfit", sans-serif', availHeaderW, m.sp(11.5, 11));

  // Optional bottom critical hazard bar
  const hazardText = stormHail
    ? `${stormHail.headline} · ${stormHail.detail}`
    : sunGlare?.isActiveGlare
    ? `${sunGlare.shortTag} · ${sunGlare.detail}`
    : current.roadCondition === 'Icy' ||
      current.roadCondition === 'Standing Water' ||
      current.roadCondition === 'Slushy'
    ? `${tr('Road', 'Droga')}: ${translateRoadCondition(current.roadCondition)} · ${current.drivingAdvisory}`
    : current.visibilityKm < 2.0
    ? `${tr('Low visibility', 'Słaba widoczność')} ${formatDistance(current.visibilityKm, units)}`
    : biomet.level >= 2
    ? `${biomet.shortTag} · ${biomet.factorsText}`
    : null;
  const hasHazard = hazardText !== null;
  const hazardH = hasHazard ? clamp(m.u(42), 34, 48) : 0;
  const mainBottom = hasHazard ? h - pad - hazardH - gap : h - pad;
  const mainH = Math.max(120, mainBottom - top);

  const leftHeroW = clamp(totalW * 0.38, 180, 380);
  const rightX = left + leftHeroW + gap;
  const rightW = Math.max(140, totalW - leftHeroW - gap);

  // Left giant Hero card (Temp + Condition + 60m Rain Countdown)
  drawRoundRect(ctx, left, top, leftHeroW, mainH, corner);
  ctx.fillStyle = hudCard;
  ctx.fill();
  ctx.strokeStyle = hudStroke;
  ctx.lineWidth = 1;
  ctx.stroke();

  const heroPad = clamp(m.u(16), 12, 24);
  const heroInnerW = Math.max(80, leftHeroW - heroPad * 2);
  const tempSize = clamp(mainH * 0.34, 34, 72);
  const condSize = clamp(mainH * 0.095, 13, 21);
  const rainSize = clamp(mainH * 0.11, 14, 24);
  const subSize = clamp(mainH * 0.078, 11, 16);

  const tempStr = formatTemp(current.tempC, units);
  const tempY = top + heroPad + tempSize * 0.92;
  ctx.textAlign = 'left';
  ctx.fillStyle = hudPrimary;
  drawFittedText(ctx, tempStr, left + heroPad, tempY, 500, tempSize, '"Outfit", sans-serif', heroInnerW, 28);

  const condY = tempY + condSize * 1.25;
  ctx.fillStyle = hudSecondary;
  drawFittedText(
    ctx,
    `${translateCondition(current.condition, current.conditionLabel)} · ${tr('Feels', 'Odcz.')} ${formatTemp(current.feelsLikeC, units)}`,
    left + heroPad,
    condY,
    400,
    condSize,
    '"Plus Jakarta Sans", sans-serif',
    heroInnerW,
    11
  );

  // 60m rain countdown block at bottom of hero card
  const incoming = city.nowcast60m.find((pt) => pt.minuteOffset > 0 && pt.mmPerHour >= 0.3);
  const isRainingNow = current.rainRateMmH >= 0.25;
  const rainMain = isRainingNow
    ? `${tr('Rain now', 'Opady teraz')} · ${formatRainRate(current.rainRateMmH, units)}`
    : incoming
    ? tr(`Rain in ~${incoming.minuteOffset} min`, `Opady za ~${incoming.minuteOffset} min`)
    : tr('Dry next 60 min', 'Sucho przez 60 min');
  const rainColor = isRainingNow || incoming ? hudAccent : hudGood;
  const rainY = top + mainH - heroPad - subSize * 1.3;
  ctx.fillStyle = rainColor;
  drawFittedText(ctx, rainMain, left + heroPad, rainY, 500, rainSize, '"Outfit", sans-serif', heroInnerW, 12);

  ctx.fillStyle = hudSecondary;
  drawFittedText(
    ctx,
    tr('Tap anywhere to exit HUD', 'Dotknij ekran, aby wrócić'),
    left + heroPad,
    top + mainH - heroPad,
    400,
    subSize,
    '"Plus Jakarta Sans", sans-serif',
    heroInnerW,
    10
  );

  // Right 3 oversized driver telemetry cards
  const cardGap = clamp(m.u(9), 7, 14);
  const cardH = (mainH - cardGap * 2) / 3;
  const cardR = clamp(m.u(16), 12, 20);
  const cardPad = clamp(m.u(14), 10, 20);
  const cardInnerW = Math.max(80, rightW - cardPad * 2);

  const roadAccent =
    current.roadCondition === 'Icy' ||
    current.roadCondition === 'Standing Water' ||
    current.roadCondition === 'Slushy'
      ? hudDanger
      : current.roadCondition === 'Wet' ||
        current.roadCondition === 'Damp' ||
        current.roadCondition === 'Snowy'
      ? hudAccent
      : hudGood;

  const visAccent =
    current.visibilityKm < 1.5 || Boolean(sunGlare?.isActiveGlare)
      ? hudWarn
      : current.visibilityKm < 4.0
      ? hudAccent
      : hudPrimary;
  const visDetail = sunGlare
    ? sunGlare.shortTag
    : translateVisibilityStatus(current.visibilityKm);

  const windAccent = current.windGustKmh >= 50 ? hudWarn : hudPrimary;
  const windValue = `${formatSpeed(current.windKmh, units)} · ${relWind?.shortTag ?? translateWindDir(current.windDirection)}`;
  const windDetail = `${tr('Gusts', 'Porywy')} ${formatSpeed(current.windGustKmh, units)}`;

  const cards = [
    {
      label: tr('Road Surface', 'Nawierzchnia'),
      value: translateRoadCondition(current.roadCondition),
      detail: `${tr('Wipers', 'Wycieraczki')}: ${translateWiper(current.wiperRecommendation)}`,
      valueColor: roadAccent,
      showArrow: false,
    },
    {
      label: sunGlare?.isActiveGlare ? tr('Sun Glare · Visibility', 'Oślepianie · Widoczność') : tr('Visibility', 'Widoczność'),
      value: formatDistance(current.visibilityKm, units),
      detail: visDetail,
      valueColor: visAccent,
      showArrow: false,
    },
    {
      label: tr('Wind & Crosswind', 'Wiatr i porywy'),
      value: windValue,
      detail: windDetail,
      valueColor: windAccent,
      showArrow: true,
    },
  ];

  cards.forEach((card, idx) => {
    const cy = top + idx * (cardH + cardGap);
    drawRoundRect(ctx, rightX, cy, rightW, cardH, cardR);
    ctx.fillStyle = hudCard;
    ctx.fill();
    ctx.strokeStyle = hudStroke;
    ctx.lineWidth = 1;
    ctx.stroke();

    const lblSz = clamp(cardH * 0.18, 11, 15);
    const valSz = clamp(cardH * 0.34, 17, 30);
    const detSz = clamp(cardH * 0.17, 10.5, 14.5);

    const arrowSpace = card.showArrow ? clamp(cardH * 0.44, 24, 38) + 12 : 0;
    const textW = Math.max(60, cardInnerW - arrowSpace);

    ctx.textAlign = 'left';
    ctx.fillStyle = hudSecondary;
    drawFittedText(ctx, card.label, rightX + cardPad, cy + cardPad + lblSz * 0.85, 400, lblSz, '"Plus Jakarta Sans", sans-serif', textW, 10);

    ctx.fillStyle = card.valueColor;
    drawFittedText(ctx, card.value, rightX + cardPad, cy + cardH * 0.62, 500, valSz, '"Outfit", sans-serif', textW, 13);

    ctx.fillStyle = hudSecondary;
    drawFittedText(ctx, card.detail, rightX + cardPad, cy + cardH - cardPad * 0.65, 400, detSz, '"Plus Jakarta Sans", sans-serif', textW, 10);

    if (card.showArrow) {
      const arrowR = clamp(cardH * 0.24, 13, 21);
      const ax = rightX + rightW - cardPad - arrowR;
      const ay = cy + cardH * 0.5;
      const windBlowTo = (current.windDeg + 180) % 360;
      const relDeg = headingDeg != null ? (windBlowTo - headingDeg + 360) % 360 : windBlowTo;
      drawDirectionalArrowBadge(ctx, ax, ay, arrowR, relDeg, '#141B29', windAccent);
    }
  });

  // Optional bottom critical hazard strip
  if (hasHazard && hazardText) {
    const hy = h - pad - hazardH;
    const isCritical = (stormHail?.level ?? 0) >= 2 || current.roadCondition === 'Icy';
    drawRoundRect(ctx, left, hy, totalW, hazardH, clamp(hazardH * 0.38, 10, 16));
    ctx.fillStyle = isCritical ? 'rgba(127, 29, 29, 0.78)' : 'rgba(120, 53, 15, 0.72)';
    ctx.fill();
    ctx.strokeStyle = isCritical ? hudDanger : hudWarn;
    ctx.lineWidth = 1.25;
    ctx.stroke();

    ctx.beginPath();
    ctx.arc(left + 16, hy + hazardH * 0.5, 4.5, 0, Math.PI * 2);
    ctx.fillStyle = isCritical ? hudDanger : hudWarn;
    ctx.fill();

    const hSz = clamp(hazardH * 0.36, 12, 16);
    ctx.textAlign = 'left';
    ctx.fillStyle = '#FFFFFF';
    drawFittedText(
      ctx,
      hazardText,
      left + 29,
      hy + hazardH * 0.5 + hSz * 0.34,
      500,
      hSz,
      '"Plus Jakarta Sans", sans-serif',
      Math.max(80, totalW - 42),
      11
    );
  }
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

  const m = createCarMetrics(w, h);
  const pad = clamp(m.u(6), 4, Math.min(w, h) * 0.022);
  const gap = clamp(m.u(9), 7, Math.min(w, h) * 0.028);

  const left = pad;
  const right = w - pad;
  const top = m.contentTop;
  const bottom = h - pad;
  const totalW = Math.max(160, right - left);
  const totalH = Math.max(160, bottom - top);
  const corner = clamp(m.u(20), 14, Math.min(totalW, totalH) * 0.08);

  const titleSize = m.sp(16.5, 14);
  const subSize = m.sp(12, 11);
  const headerY = top * 0.5 + titleSize * 0.34;
  const availHeaderW = Math.max(110, totalW - m.actionStripWidth - 10);
  const title = m.isUltraCompact
    ? `${city.name} · ${tr('7-Day', '7 dni')}`
    : `${city.name} · ${tr('7-Day Outlook', 'Prognoza 7-dniowa')}`;
  ctx.textAlign = 'left';
  ctx.fillStyle = palette.textPrimary;
  ctx.font = `600 ${titleSize}px "Outfit", sans-serif`;
  const titleW = Math.min(ctx.measureText(title).width, availHeaderW);
  drawFittedText(ctx, title, left + 4, headerY, 600, titleSize, '"Outfit", sans-serif', availHeaderW, m.sp(12.5, 12));

  const subAvailW = availHeaderW - titleW - 14;
  if (subAvailW > 90) {
    ctx.fillStyle = palette.textSecondary;
    drawFittedText(ctx, city.routeCorridor, left + 4 + titleW + 12, headerY, 400, subSize, '"Plus Jakarta Sans", sans-serif', subAvailW, m.sp(10.5, 10));
  }

  const isUltraWideOutlook = totalW >= 880 && totalW / totalH >= 2.2;
  const isWide = totalW >= totalH * 1.12 && totalW >= 540;
  if (isWide) {
    const leftColW = (totalW - gap) * (isUltraWideOutlook ? 0.52 : 0.58);
    const rightTopH = (totalH - gap) * 0.56;

    drawSevenDayTempCard(ctx, left, top, leftColW, totalH, corner, city, units, 7, palette, m);
    drawRainfallVolumeCard(
      ctx,
      left + leftColW + gap,
      top,
      totalW - leftColW - gap,
      rightTopH,
      corner,
      city,
      units,
      palette,
      m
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
      palette,
      m
    );
  } else {
    const topH = (totalH - gap) * 0.4;
    drawRainfallVolumeCard(ctx, left, top, totalW, topH, corner, city, units, palette, m);
    drawSevenDayTempCard(ctx, left, top + topH + gap, totalW, totalH - topH - gap, corner, city, units, 5, palette, m);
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
  palette: CarUiPalette,
  m: CarMetrics
) {
  drawSurfaceCard(ctx, x, y, w, h, r, palette);

  const days = city.daily.slice(0, maxRows);
  if (days.length === 0) return;

  const p = clamp(m.u(12), 8, h * 0.06);
  const left = x + p;
  const right = x + w - p;
  const innerW = Math.max(100, right - left);

  const weekLow = Math.min(...days.map((d) => d.lowC));
  const weekHigh = Math.max(...days.map((d) => d.highC));
  const weekSpan = Math.max(1, weekHigh - weekLow);

  const titleSize = clamp(h * 0.052, m.sp(13, 12.5), m.sp(16.5, 14.5));
  const metaSize = clamp(h * 0.038, m.sp(11, 10.5), m.sp(13, 11.5));

  const headerY = y + p + titleSize * 0.86;
  const rangeText = `${formatTempValue(weekLow, units)}° – ${formatTempValue(weekHigh, units)}°`;
  ctx.font = `400 ${metaSize}px "JetBrains Mono", monospace`;
  const rangeW = Math.min(ctx.measureText(rangeText).width, innerW * 0.36);

  ctx.textAlign = 'left';
  ctx.fillStyle = palette.textPrimary;
  drawFittedText(ctx, tr('Daily Forecast', 'Prognoza dzienna'), left, headerY, 600, titleSize, '"Outfit", sans-serif', Math.max(60, innerW - rangeW - 8), m.sp(11.5, 11));

  ctx.textAlign = 'right';
  ctx.fillStyle = palette.textSecondary;
  drawFittedText(ctx, rangeText, right, headerY, 400, metaSize, '"JetBrains Mono", monospace', rangeW + 4, m.sp(10, 10));

  const rowsTop = headerY + m.u(8);
  const rowsBottom = y + h - p * 0.65;
  const rowH = Math.max(22, (rowsBottom - rowsTop) / days.length);
  const showDateSecondLine = rowH >= Math.max(36, m.u(40));

  const daySize = clamp(rowH * (showDateSecondLine ? 0.36 : 0.44), m.sp(12.5, 12), m.sp(15.5, 14));
  const subSize = clamp(rowH * 0.26, m.sp(10.5, 10), m.sp(12, 11));
  const rainSize = clamp(rowH * 0.36, m.sp(11.5, 11), m.sp(14, 12.5));
  const lowSize = clamp(rowH * 0.37, m.sp(12, 11.5), m.sp(14.5, 13));
  const highSize = clamp(rowH * 0.39, m.sp(12.5, 12), m.sp(15, 13.5));

  const gSize = clamp(rowH * 0.64, 16, m.u(26));
  ctx.font = `500 ${highSize}px "JetBrains Mono", monospace`;
  const highColW = ctx.measureText('-20°').width + 4;
  ctx.font = `400 ${lowSize}px "JetBrains Mono", monospace`;
  const lowColW = ctx.measureText('-20°').width + 4;
  ctx.font = `400 ${rainSize}px "JetBrains Mono", monospace`;
  const rainColW = ctx.measureText('100%').width + 4;

  const dayColW = clamp(innerW * 0.24, m.u(58), m.u(106));
  const iconColX = left + dayColW + gSize * 0.55;
  const rainColRight = iconColX + gSize * 0.55 + rainColW + 4;
  const lowColRight = rainColRight + 8 + lowColW;
  const barLeft = lowColRight + 7;
  const highColRight = right;
  const barRight = Math.max(barLeft + 26, highColRight - highColW - 6);
  const barTrackW = Math.max(20, barRight - barLeft);
  const barH = clamp(m.u(6.5), 4.5, rowH * 0.24);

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

    ctx.textAlign = 'left';
    ctx.fillStyle = palette.textPrimary;
    const locDay = translateDayName(day.day);
    if (showDateSecondLine) {
      drawFittedText(ctx, locDay, left, cy - 1.5, 500, daySize, '"Outfit", sans-serif', dayColW, m.sp(11, 10.5));
      ctx.fillStyle = palette.textSecondary;
      drawFittedText(ctx, day.date, left, cy + subSize * 1.08, 400, subSize, '"Plus Jakarta Sans", sans-serif', dayColW, m.sp(9.5, 9.5));
    } else {
      const shortDay = day.day === 'Today' ? tr('Today', 'Dziś') : locDay.slice(0, 3);
      drawFittedText(ctx, shortDay, left, cy + daySize * 0.35, 500, daySize, '"Outfit", sans-serif', dayColW, m.sp(11, 10.5));
    }

    drawWeatherGlyph(ctx, iconColX, cy, gSize, day.condition, !palette.isDark);

    ctx.textAlign = 'right';
    ctx.fillStyle = day.rainChance >= 60 ? palette.rainAccent : palette.rainMuted;
    ctx.font = `400 ${rainSize}px "JetBrains Mono", monospace`;
    ctx.fillText(`${day.rainChance}%`, rainColRight, cy + rainSize * 0.35);

    ctx.fillStyle = palette.textSecondary;
    ctx.font = `400 ${lowSize}px "JetBrains Mono", monospace`;
    ctx.fillText(`${formatTempValue(day.lowC, units)}°`, lowColRight, cy + lowSize * 0.35);

    drawRoundRect(ctx, barLeft, cy - barH / 2, barTrackW, barH, barH / 2);
    ctx.fillStyle = palette.trackBg;
    ctx.fill();

    const segStart = barLeft + ((day.lowC - weekLow) / weekSpan) * barTrackW;
    const segEnd = Math.min(
      barRight,
      Math.max(segStart + barTrackW * 0.14, barLeft + ((day.highC - weekLow) / weekSpan) * barTrackW)
    );
    const barGrad = ctx.createLinearGradient(barLeft, cy, Math.max(barLeft + 1, barRight), cy);
    barGrad.addColorStop(0, '#38BDF8');
    barGrad.addColorStop(0.52, '#2563EB');
    barGrad.addColorStop(1, '#F59E0B');
    drawRoundRect(ctx, segStart, cy - barH / 2, segEnd - segStart, barH, barH / 2);
    ctx.fillStyle = barGrad;
    ctx.fill();

    ctx.textAlign = 'right';
    ctx.fillStyle = palette.textPrimary;
    ctx.font = `500 ${highSize}px "JetBrains Mono", monospace`;
    ctx.fillText(`${formatTempValue(day.highC, units)}°`, highColRight, cy + highSize * 0.35);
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
  palette: CarUiPalette,
  m: CarMetrics
) {
  drawSurfaceCard(ctx, x, y, w, h, r, palette);

  const days = city.daily.slice(0, 7);
  if (days.length === 0) return;

  const p = clamp(m.u(12), 8, h * 0.1);
  const left = x + p;
  const right = x + w - p;
  const innerW = Math.max(80, right - left);
  const totalMm = days.reduce((acc, d) => acc + d.rainTotalMm, 0);
  const maxMm = Math.max(12, ...days.map((d) => d.rainTotalMm));

  const titleSize = clamp(h * 0.1, m.sp(13, 12.5), m.sp(16.5, 14.5));
  const metaSize = clamp(h * 0.078, m.sp(11, 10.5), m.sp(13, 11.5));

  const headerY = y + p + titleSize * 0.86;
  const totalText = `${tr('Total', 'Razem')} ${formatRainAmount(totalMm, units)}`;
  ctx.font = `500 ${metaSize}px "JetBrains Mono", monospace`;
  const totalW = Math.min(ctx.measureText(totalText).width, innerW * 0.4);

  ctx.textAlign = 'left';
  ctx.fillStyle = palette.textPrimary;
  drawFittedText(ctx, tr('Rain each day', 'Ile spadnie każdego dnia'), left, headerY, 600, titleSize, '"Outfit", sans-serif', Math.max(50, innerW - totalW - 8), m.sp(11.5, 11));

  ctx.textAlign = 'right';
  ctx.fillStyle = palette.rainAccent;
  drawFittedText(ctx, totalText, right, headerY, 500, metaSize, '"JetBrains Mono", monospace', totalW + 4, m.sp(10, 10));

  const valSize = clamp(h * 0.072, m.sp(10.5, 10), m.sp(12, 11));
  // Room for the amount above the tallest bar, clear of the header
  const chartTop = headerY + titleSize * 0.3 + valSize + Math.max(6, m.u(8));
  const chartBottom = Math.max(chartTop + 22, y + h - p - metaSize * 1.45);
  const chartH = Math.max(20, chartBottom - chartTop);

  ctx.strokeStyle = palette.guideLine;
  ctx.setLineDash([4, 4]);
  ctx.beginPath();
  ctx.moveTo(left, chartTop + chartH * 0.25);
  ctx.lineTo(right, chartTop + chartH * 0.25);
  ctx.moveTo(left, chartTop + chartH * 0.65);
  ctx.lineTo(right, chartTop + chartH * 0.65);
  ctx.stroke();
  ctx.setLineDash([]);

  const gap = clamp(m.u(6), 4, 10);
  const bw = Math.max(8, (innerW - gap * (days.length - 1)) / days.length);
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

    const amount = formatRainBar(day.rainTotalMm, units);
    if (amount) {
      ctx.textAlign = 'center';
      ctx.fillStyle = palette.textDetail;
      drawFittedText(ctx, amount, bx + bw / 2, barTop - 4, 400, valSize, '"JetBrains Mono", monospace', bw + gap * 0.8, 8.5);
    }

    const locDay = translateDayName(day.day);
    const shortDay = day.day === 'Today' ? tr('Tod', 'Dziś') : locDay.slice(0, 3);
    ctx.textAlign = 'center';
    ctx.fillStyle = palette.textSecondary;
    drawFittedText(ctx, shortDay, bx + bw / 2, y + h - p * 0.6, 400, metaSize, '"JetBrains Mono", monospace', bw + gap * 0.8, 9.5);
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
  palette: CarUiPalette,
  m: CarMetrics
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

  const tileW = Math.max(60, (w - gap) / 2);
  const subR = clamp(r * 0.88, 12, Math.min(tileW, h) * 0.25);

  const wetGrad = ctx.createLinearGradient(x, y, x + tileW, y + h);
  wetGrad.addColorStop(0, palette.isDark ? '#1B3B6F' : '#1E56A0');
  wetGrad.addColorStop(1, palette.isDark ? '#13274A' : '#163E75');
  drawRoundRect(ctx, x, y, tileW, h, subR);
  ctx.fillStyle = wetGrad;
  ctx.fill();

  const rx = x + tileW + gap;
  drawSurfaceCard(ctx, rx, y, tileW, h, subR, palette);

  const p = clamp(m.u(10), 7, h * 0.13);
  const innerW = Math.max(40, tileW - p * 2);
  const lblSize = clamp(h * 0.135, m.sp(11, 10.5), m.sp(13, 12));
  const bigSize = clamp(h * 0.23, m.sp(15, 14), m.sp(21, 18));
  const detSize = clamp(h * 0.13, m.sp(10.5, 10), m.sp(12.5, 11.5));

  const wetLocDay = translateDayName(wettest.day);
  const dryLocDay = translateDayName(driest.day);
  const wetShortDay = wettest.day === 'Today' ? tr('Today', 'Dziś') : wetLocDay.slice(0, 3);
  const dryShortDay = driest.day === 'Today' ? tr('Today', 'Dziś') : dryLocDay.slice(0, 3);

  ctx.textAlign = 'left';
  ctx.fillStyle = '#BFDBFE';
  drawFittedText(ctx, tr('Wettest Day', 'Najbardziej deszczowo'), x + p, y + p + lblSize * 0.85, 400, lblSize, '"Plus Jakarta Sans", sans-serif', innerW, m.sp(10, 10));

  ctx.fillStyle = '#FFFFFF';
  drawFittedText(ctx, `${wetShortDay} · ${formatRainAmount(wettest.rainTotalMm, units)}`, x + p, y + h * 0.55 + bigSize * 0.16, 500, bigSize, '"Outfit", sans-serif', innerW, m.sp(12.5, 12));

  ctx.fillStyle = '#E0F2FE';
  drawFittedText(ctx, `${wettest.rainChance}% · ${translateRainWindow(wettest.rainWindow)}`, x + p, y + h - p * 0.92, 400, detSize, '"Plus Jakarta Sans", sans-serif', innerW, m.sp(10, 10));

  ctx.fillStyle = palette.dryStatus;
  drawFittedText(ctx, tr('Best Dry Day', 'Najbardziej sucho'), rx + p, y + p + lblSize * 0.85, 400, lblSize, '"Plus Jakarta Sans", sans-serif', innerW, m.sp(10, 10));

  ctx.fillStyle = palette.textPrimary;
  drawFittedText(ctx, `${dryShortDay} · ${driest.rainChance}%`, rx + p, y + h * 0.55 + bigSize * 0.16, 500, bigSize, '"Outfit", sans-serif', innerW, m.sp(12.5, 12));

  ctx.fillStyle = palette.textDetail;
  drawFittedText(ctx, `${translateCondition(driest.condition, driest.conditionLabel)} · ${translateRainWindow(driest.rainWindow)}`, rx + p, y + h - p * 0.92, 400, detSize, '"Plus Jakarta Sans", sans-serif', innerW, m.sp(10, 10));
}

function buildDayRainTimeline(day: DailyForecastItem): DayRainSlot[] {
  if (day.dayRainSlots && day.dayRainSlots.length >= 6) {
    if (day.dayRainSlots.length === 8 && day.dayRainSlots[7].hourLabel !== '00:00') {
      return [...day.dayRainSlots, { ...day.dayRainSlots[7], hourLabel: '00:00' }];
    }
    return day.dayRainSlots;
  }
  const hours = [0, 3, 6, 9, 12, 15, 18, 21, 24];
  const labels = ['00:00', '03:00', '06:00', '09:00', '12:00', '15:00', '18:00', '21:00', '00:00'];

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
  if (timeline.length === 0) return;

  const m = createCarMetrics(w, h);
  const pad = clamp(m.u(6), 4, Math.min(w, h) * 0.022);
  const gap = clamp(m.u(9), 7, Math.min(w, h) * 0.028);

  const left = pad;
  const right = w - pad;
  const top = m.contentTop;
  const bottom = h - pad;
  const totalW = Math.max(160, right - left);
  const totalH = Math.max(160, bottom - top);
  const corner = clamp(m.u(20), 14, Math.min(totalW, totalH) * 0.08);

  const headerTitleSize = m.sp(16.5, 14);
  const headerSubSize = m.sp(12.5, 11);
  const headerY = top * 0.5 + headerTitleSize * 0.34;
  const availHeaderW = Math.max(110, totalW - m.actionStripWidth - 10);
  const locDayName = translateDayName(day.day);
  const title = m.isUltraCompact
    ? `${city.name} · ${locDayName} ${tr('Rain', 'Deszcz')}`
    : `${city.name} · ${locDayName} (${day.date}) ${tr('Rain', 'Deszcz')}`;
  ctx.textAlign = 'left';
  ctx.fillStyle = palette.textPrimary;
  ctx.font = `600 ${headerTitleSize}px "Outfit", sans-serif`;
  const titleW = Math.min(ctx.measureText(title).width, availHeaderW);
  drawFittedText(ctx, title, left + 4, headerY, 600, headerTitleSize, '"Outfit", sans-serif', availHeaderW, m.sp(12.5, 12));

  const subAvailW = availHeaderW - titleW - 14;
  if (subAvailW > 78) {
    ctx.fillStyle = palette.rainAccent;
    drawFittedText(ctx, `${tr('Day', 'Dzień')} ${safeIdx + 1}/${days.length}`, left + 4 + titleW + 10, headerY, 400, headerSubSize, '"JetBrains Mono", monospace', subAvailW, m.sp(10.5, 10));
  }

  // 1) Compact 7-Day Selector Strip
  const stripH = clamp(m.u(58), 45, totalH * 0.175);
  const chipGap = clamp(m.u(5.5), 4, 8);
  const chipW = Math.max(32, (totalW - chipGap * (days.length - 1)) / days.length);
  const chipR = clamp(m.u(11), 8, stripH * 0.35);
  const chipLabelSize = clamp(stripH * 0.40, m.sp(12.2, 11.8), m.sp(14.8, 13.2));
  const chipRainSize = clamp(stripH * 0.31, m.sp(11, 10.5), m.sp(12.5, 11.2));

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
    const locChip = translateDayName(d.day);
    const shortName = d.day === 'Today' ? (chipW < 62 ? tr('Tod', 'Dziś') : tr('Today', 'Dziś')) : locChip.slice(0, 3);
    drawFittedText(ctx, shortName, cx + chipW / 2, top + stripH * 0.45, 500, chipLabelSize, '"Outfit", sans-serif', chipW - 6, 10);

    ctx.fillStyle = isSelected ? '#DBEAFE' : d.rainChance >= 50 ? palette.rainAccent : palette.rainMuted;
    drawFittedText(ctx, `${d.rainChance}%`, cx + chipW / 2, top + stripH - stripH * 0.15, 400, chipRainSize, '"JetBrains Mono", monospace', chipW - 6, 9.5);
  });

  // 2) Full-Width or Ultrawide Side-by-Side Hourly Rain Bar Chart Card
  const remainTop = top + stripH + gap;
  const remainH = Math.max(120, bottom - remainTop);
  const isSideBySide = totalW >= 880 && totalW / totalH >= 2.2;
  const isWideTiles = !isSideBySide && totalW >= 540 && totalW >= totalH * 1.1;
  const chartX = left;
  const chartY = remainTop;
  const chartWCard = isSideBySide ? (totalW - gap) * 0.65 : totalW;
  const chartHCard = isSideBySide ? remainH : (remainH - gap) * (isWideTiles ? 0.61 : 0.54);
  const metricsX = isSideBySide ? chartX + chartWCard + gap : left;
  const metricsY = isSideBySide ? remainTop : chartY + chartHCard + gap;
  const metricsW = isSideBySide ? right - metricsX : totalW;
  const metricsH = isSideBySide ? remainH : bottom - metricsY;

  drawSurfaceCard(ctx, chartX, chartY, chartWCard, chartHCard, corner, palette);

  const p = clamp(m.u(12), 8, chartHCard * 0.09);
  const cLeft = chartX + p;
  const cRight = chartX + chartWCard - p;
  const chartInnerW = Math.max(100, cRight - cLeft);
  const peakSlot = timeline.reduce(
    (best, s) => (s.mmPerHour > best.mmPerHour ? s : best),
    timeline[0]
  );
  const peakRate = peakSlot?.mmPerHour ?? 0;
  const maxScale = peakRate >= 0.15 ? Math.max(2.5, peakRate * 1.25) : 6;

  const titleSize = clamp(chartHCard * 0.1, m.sp(13.5, 13), m.sp(16.5, 14.5));
  const metaSize = clamp(chartHCard * 0.072, m.sp(11, 10.5), m.sp(13, 11.5));
  const peakSize = clamp(chartHCard * 0.078, m.sp(11.5, 11), m.sp(14, 12.5));
  const headerY2 = chartY + p + titleSize * 0.85;

  const rainHeadline =
    day.rainTotalMm < 0.1 && day.rainChance <= 20
      ? tr('No Significant Rain Expected', 'Brak istotnych opadów')
      : `${translateCondition(day.condition, day.conditionLabel)} · ${translateRainWindow(day.rainWindow)}`;
  const peakText = `${tr('Peak', 'Maks.')} ${formatRainRate(peakRate, units)} · ${formatRainAmount(day.rainTotalMm, units)}`;
  ctx.font = `500 ${peakSize}px "JetBrains Mono", monospace`;
  const peakW = Math.min(ctx.measureText(peakText).width, chartInnerW * 0.44);

  ctx.textAlign = 'left';
  ctx.fillStyle = palette.textPrimary;
  drawFittedText(ctx, rainHeadline, cLeft, headerY2, 600, titleSize, '"Outfit", sans-serif', Math.max(60, chartInnerW - peakW - 10), m.sp(12, 11.5));

  ctx.textAlign = 'right';
  ctx.fillStyle = palette.rainAccent;
  drawFittedText(ctx, peakText, cRight, headerY2, 500, peakSize, '"JetBrains Mono", monospace', peakW + 4, m.sp(10.5, 10));

  const subY = headerY2 + metaSize * 1.28;
  const showChartSub = chartHCard >= 170;
  if (showChartSub) {
    ctx.textAlign = 'left';
    ctx.fillStyle = palette.textSecondary;
    drawFittedText(ctx, tr('24-hour rain intensity & probability · 3-hour blocks', 'Opady i szansa w ciągu 24 godz. · co 3 godz.'), cLeft, subY, 400, metaSize, '"Plus Jakarta Sans", sans-serif', chartInnerW, m.sp(10, 10));
  }

  const barsTop = (showChartSub ? subY : headerY2) + Math.max(13, m.u(16));
  const axisBlockH = metaSize * 2.45;
  const barsBottom = Math.max(barsTop + 22, chartY + chartHCard - p - axisBlockH);
  const barsH = Math.max(20, barsBottom - barsTop);

  ctx.strokeStyle = palette.guideLine;
  ctx.setLineDash([4, 4]);
  ctx.beginPath();
  ctx.moveTo(cLeft, barsTop + barsH * 0.22);
  ctx.lineTo(cRight, barsTop + barsH * 0.22);
  ctx.moveTo(cLeft, barsTop + barsH * 0.62);
  ctx.lineTo(cRight, barsTop + barsH * 0.62);
  ctx.stroke();
  ctx.setLineDash([]);

  const barGap = clamp(m.u(8), 5, 12);
  const bw = Math.max(12, (chartInnerW - barGap * (timeline.length - 1)) / timeline.length);
  const br = Math.min(7, bw * 0.35);
  const narrowBars = bw < 54;
  const rateTopSize = clamp(chartHCard * 0.068, m.sp(10.5, 10), m.sp(12.5, 11));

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
      ctx.font = `400 ${rateTopSize}px "JetBrains Mono", monospace`;
      ctx.fillText(shortRate, bx + bw / 2, barTop - 4);
    }

    ctx.textAlign = 'center';
    ctx.fillStyle = palette.textSecondary;
    drawFittedText(ctx, compactHourLabel(slot.hourLabel, narrowBars), bx + bw / 2, barsBottom + metaSize * 1.15, 400, metaSize, '"JetBrains Mono", monospace', bw + barGap * 0.7, 9.5);

    ctx.fillStyle = slot.rainChance >= 50 ? palette.rainAccent : palette.rainMuted;
    drawFittedText(ctx, `${slot.rainChance}%`, bx + bw / 2, barsBottom + metaSize * 2.28, 400, rateTopSize, '"JetBrains Mono", monospace', bw + barGap * 0.7, 9.5);
  });

  // 3) 4 Dedicated Rain Metric Tiles (2x2 on ultrawide right column or 4x1 bottom row)
  const cols = isWideTiles ? 4 : 2;
  const rows = isWideTiles ? 1 : 2;
  const mGap = gap * 0.85;
  const tileW = Math.max(60, (metricsW - mGap * (cols - 1)) / cols);
  const tileH = Math.max(48, (metricsH - mGap * (rows - 1)) / rows);
  const subR = clamp(corner * 0.85, 12, Math.min(tileW, tileH) * 0.25);

  const roadStatus =
    day.condition === 'sleet'
      ? tr('Sleet & Slush', 'Śnieg z deszczem')
      : day.condition === 'snow'
      ? tr('Snowy Roads', 'Zaśnieżona droga')
      : day.lowC <= 0 && day.rainTotalMm >= 0.3
      ? tr('Icy Risk', 'Ryzyko oblodzenia')
      : day.rainTotalMm >= 20
      ? tr('Standing Water', 'Kałuże')
      : day.rainTotalMm >= 4
      ? tr('Wet Roads', 'Mokra droga')
      : day.rainTotalMm >= 0.3
      ? tr('Damp Roads', 'Wilgotna droga')
      : day.condition === 'fog'
      ? tr('Fog · Low Vis.', 'Mgła · słaba wid.')
      : tr('Dry Roads', 'Sucha droga');
  const dayGlassRisk =
    day.lowC <= 1 && (day.rainChance >= 50 || day.condition === 'fog')
      ? tr('Windshield frost risk', 'Ryzyko szronu szyb')
      : day.rainChance >= 60 || day.condition === 'fog'
      ? tr('Fogging risk', 'Parowanie szyb')
      : day.rainChance >= 35 && day.highC <= 14
      ? tr('Mild fogging', 'Możliwe parowanie')
      : tr('Clear glass', 'Szyby czyste');
  const peakHourText =
    peakRate >= 0.15 && peakSlot ? `${tr('Peak at', 'Maks. o')} ${peakSlot.hourLabel}` : tr('Clear all day', 'Bez opadów');
  const probDesc =
    day.rainChance >= 75
      ? tr('High rain risk', 'Duże ryzyko opadów')
      : day.rainChance >= 40
      ? tr('Scattered showers', 'Przelotne opady')
      : tr('Low rain risk', 'Małe ryzyko opadów');
  const roadTileColor =
    day.condition === 'sleet' || day.condition === 'snow' || (day.lowC <= 0 && day.rainTotalMm >= 0.3) || day.rainTotalMm >= 20
      ? palette.warnStatus
      : day.rainTotalMm >= 0.3 || day.condition === 'fog'
      ? palette.rainAccent
      : palette.dryStatus;

  const tiles = [
    {
      label: tr('Expected rain', 'Ile spadnie'),
      value: formatRainAmount(day.rainTotalMm, units),
      detail: rainAmountWord(day.rainTotalMm),
      valColor: '#FFFFFF',
      hero: true,
    },
    {
      label: tr('Rain Chance', 'Szansa opadów'),
      value: `${day.rainChance}%`,
      detail: probDesc,
      valColor: palette.rainAccent,
      hero: false,
    },
    {
      label: tr('Rain Window', 'Godziny opadów'),
      value: translateRainWindow(day.rainWindow).replace(/\s*[–-]\s*/g, '–'),
      detail: peakHourText,
      valColor: palette.textPrimary,
      hero: false,
    },
    {
      label: tr('Road Surface', 'Nawierzchnia'),
      value: roadStatus,
      detail: dayGlassRisk,
      valColor: roadTileColor,
      hero: false,
    },
  ];

  tiles.forEach((tile, idx) => {
    const col = idx % cols;
    const row = Math.floor(idx / cols);
    const tx = metricsX + col * (tileW + mGap);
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

    const tp = clamp(m.u(9), 6, Math.min(tileW, tileH) * 0.11);
    const innerW = Math.max(40, tileW - tp * 2);
    const lblSize = clamp(tileH * 0.185, m.sp(11.8, 11.2), m.sp(14.2, 13));
    const valSize = clamp(tileH * 0.295, m.sp(16, 14.8), m.sp(23.5, 20));
    const detSize = clamp(tileH * 0.168, m.sp(11.2, 10.8), m.sp(13.5, 12.2));

    ctx.textAlign = 'left';
    ctx.fillStyle = tile.hero ? '#BFDBFE' : palette.textSecondary;
    drawFittedText(ctx, tile.label, tx + tp, ty + tp + lblSize * 0.85, 400, lblSize, '"Plus Jakarta Sans", sans-serif', innerW, m.sp(9.5, 9.5));

    ctx.fillStyle = tile.valColor;
    drawFittedText(ctx, tile.value, tx + tp, ty + tileH * 0.56 + valSize * 0.16, 500, valSize, '"Outfit", sans-serif', innerW, m.sp(9.5, 9.5));

    ctx.fillStyle = tile.hero ? '#E0F2FE' : palette.textDetail;
    drawFittedText(ctx, tile.detail, tx + tp, ty + tileH - tp * 0.95, 400, detSize, '"Plus Jakarta Sans", sans-serif', innerW, m.sp(9.5, 9.5));
  });
}

function buildDayTempTimeline(day: DailyForecastItem): DayTempSlot[] {
  if (day.dayTempSlots && day.dayTempSlots.length >= 6) {
    if (day.dayTempSlots.length === 8 && day.dayTempSlots[7].hourLabel !== '00:00') {
      return [...day.dayTempSlots, { ...day.dayTempSlots[7], hourLabel: '00:00' }];
    }
    return day.dayTempSlots;
  }
  const labels = ['00:00', '03:00', '06:00', '09:00', '12:00', '15:00', '18:00', '21:00', '00:00'];
  const weights = [0.22, 0.08, 0.0, 0.36, 0.78, 1.0, 0.72, 0.4, 0.24];
  const span = day.highC - day.lowC;
  const chillOffset =
    day.rainChance >= 70
      ? -2
      : day.condition === 'cloudy' || day.condition === 'fog' || day.rainChance >= 35
      ? -1
      : 0;

  return labels.map((lbl, i) => {
    const temp = Math.round(day.lowC + span * weights[i]);
    const nightExtra = i <= 2 || i >= 7 ? -1 : 0;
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
  if (timeline.length === 0) return;

  const m = createCarMetrics(w, h);
  const pad = clamp(m.u(6), 4, Math.min(w, h) * 0.022);
  const gap = clamp(m.u(9), 7, Math.min(w, h) * 0.028);

  const left = pad;
  const right = w - pad;
  const top = m.contentTop;
  const bottom = h - pad;
  const totalW = Math.max(160, right - left);
  const totalH = Math.max(160, bottom - top);
  const corner = clamp(m.u(20), 14, Math.min(totalW, totalH) * 0.08);

  const headerTitleSize = m.sp(16.5, 14);
  const headerSubSize = m.sp(12.5, 11);
  const headerY = top * 0.5 + headerTitleSize * 0.34;
  const availHeaderW = Math.max(110, totalW - m.actionStripWidth - 10);
  const locDayName = translateDayName(day.day);
  const title = m.isUltraCompact
    ? `${city.name} · ${locDayName} ${tr('Temp', 'Temp.')}`
    : `${city.name} · ${locDayName} (${day.date}) ${tr('Temp', 'Temp.')}`;
  ctx.textAlign = 'left';
  ctx.fillStyle = palette.textPrimary;
  ctx.font = `600 ${headerTitleSize}px "Outfit", sans-serif`;
  const titleW = Math.min(ctx.measureText(title).width, availHeaderW);
  drawFittedText(ctx, title, left + 4, headerY, 600, headerTitleSize, '"Outfit", sans-serif', availHeaderW, m.sp(12.5, 12));

  const subAvailW = availHeaderW - titleW - 14;
  if (subAvailW > 78) {
    ctx.fillStyle = palette.warmAccent;
    drawFittedText(ctx, `${tr('Day', 'Dzień')} ${safeIdx + 1}/${days.length}`, left + 4 + titleW + 10, headerY, 400, headerSubSize, '"JetBrains Mono", monospace', subAvailW, m.sp(10.5, 10));
  }

  // 1) Compact 7-Day Selector Strip with High / Low
  const stripH = clamp(m.u(58), 45, totalH * 0.175);
  const chipGap = clamp(m.u(5.5), 4, 8);
  const chipW = Math.max(32, (totalW - chipGap * (days.length - 1)) / days.length);
  const chipR = clamp(m.u(11), 8, stripH * 0.35);
  const chipLabelSize = clamp(stripH * 0.40, m.sp(12.2, 11.8), m.sp(14.8, 13.2));
  const chipTempSize = clamp(stripH * 0.31, m.sp(11, 10.5), m.sp(12.5, 11.2));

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
    const locChip = translateDayName(d.day);
    const shortName = d.day === 'Today' ? (chipW < 62 ? tr('Tod', 'Dziś') : tr('Today', 'Dziś')) : locChip.slice(0, 3);
    drawFittedText(ctx, shortName, cx + chipW / 2, top + stripH * 0.45, 500, chipLabelSize, '"Outfit", sans-serif', chipW - 6, 10);

    ctx.fillStyle = isSelected ? '#FEF3C7' : palette.warmAccent;
    drawFittedText(
      ctx,
      `${formatTempValue(d.highC, units)}°/${formatTempValue(d.lowC, units)}°`,
      cx + chipW / 2,
      top + stripH - stripH * 0.15,
      400,
      chipTempSize,
      '"JetBrains Mono", monospace',
      chipW - 6,
      9.5
    );
  });

  // 2) Full-Width or Ultrawide Side-by-Side 24-Hour Smooth Temperature Curve Card
  const remainTop = top + stripH + gap;
  const remainH = Math.max(120, bottom - remainTop);
  const isSideBySide = totalW >= 880 && totalW / totalH >= 2.2;
  const isWideTiles = !isSideBySide && totalW >= 540 && totalW >= totalH * 1.1;
  const chartX = left;
  const chartY = remainTop;
  const chartWCard = isSideBySide ? (totalW - gap) * 0.65 : totalW;
  const chartHCard = isSideBySide ? remainH : (remainH - gap) * (isWideTiles ? 0.61 : 0.54);
  const metricsX = isSideBySide ? chartX + chartWCard + gap : left;
  const metricsY = isSideBySide ? remainTop : chartY + chartHCard + gap;
  const metricsW = isSideBySide ? right - metricsX : totalW;
  const metricsH = isSideBySide ? remainH : bottom - metricsY;

  drawSurfaceCard(ctx, chartX, chartY, chartWCard, chartHCard, corner, palette);

  const p = clamp(m.u(12), 8, chartHCard * 0.09);
  const cLeft = chartX + p;
  const cRight = chartX + chartWCard - p;
  const chartInnerW = Math.max(100, cRight - cLeft);

  const feelsMin = Math.min(...timeline.map((s) => s.feelsLikeC));
  const feelsMax = Math.max(...timeline.map((s) => s.feelsLikeC));
  const swingDisplay =
    units === 'imperial' ? Math.round(((day.highC - day.lowC) * 9) / 5) : day.highC - day.lowC;

  const titleSize = clamp(chartHCard * 0.1, m.sp(13.5, 13), m.sp(16.5, 14.5));
  const metaSize = clamp(chartHCard * 0.072, m.sp(11, 10.5), m.sp(13, 11.5));
  const rangeSize = clamp(chartHCard * 0.078, m.sp(11.5, 11), m.sp(14, 12.5));
  const headerY2 = chartY + p + titleSize * 0.85;

  const leftHeader = `${tr('Temp · H', 'Temp. · Maks.')} ${formatTempValue(day.highC, units)}° / ${tr('L', 'Min.')} ${formatTempValue(day.lowC, units)}°`;
  const rightHeader = `${tr('Feels', 'Odcz.')} ${formatTempValue(feelsMin, units)}°–${formatTempValue(feelsMax, units)}° · Δ${swingDisplay}°`;
  ctx.font = `500 ${rangeSize}px "JetBrains Mono", monospace`;
  const rightHeaderW = Math.min(ctx.measureText(rightHeader).width, chartInnerW * 0.45);

  ctx.textAlign = 'left';
  ctx.fillStyle = palette.textPrimary;
  drawFittedText(ctx, leftHeader, cLeft, headerY2, 600, titleSize, '"Outfit", sans-serif', Math.max(60, chartInnerW - rightHeaderW - 10), m.sp(12, 11.5));

  ctx.textAlign = 'right';
  ctx.fillStyle = palette.warmAccent;
  drawFittedText(ctx, rightHeader, cRight, headerY2, 500, rangeSize, '"JetBrains Mono", monospace', rightHeaderW + 4, m.sp(10.5, 10));

  const subY = headerY2 + metaSize * 1.28;
  const showChartSub = chartHCard >= 170;
  if (showChartSub) {
    ctx.textAlign = 'left';
    ctx.fillStyle = palette.textSecondary;
    drawFittedText(ctx, tr('24-hour temperature curve & feels-like · 3-hour blocks', 'Wykres temp. i odczuwalnej (24 godz.) · co 3 godz.'), cLeft, subY, 400, metaSize, '"Plus Jakarta Sans", sans-serif', chartInnerW, m.sp(10, 10));
  }

  const plotTop = (showChartSub ? subY : headerY2) + Math.max(16, m.u(20));
  const axisBlockH = metaSize * 2.45;
  const plotBottom = Math.max(plotTop + 24, chartY + chartHCard - p - axisBlockH);
  const plotH = Math.max(22, plotBottom - plotTop);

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
  const insetX = clamp(m.u(18), 14, 24);
  const usableW = Math.max(40, chartInnerW - insetX * 2);
  const stepX = usableW / Math.max(1, timeline.length - 1);

  const pts = timeline.map((slot, idx) => {
    const px = cLeft + insetX + idx * stepX;
    const norm = Math.max(0, Math.min(1, (slot.tempC - minT) / spanT));
    const py = plotBottom - norm * plotH;
    return { x: px, y: py, slot };
  });

  const isColdDay = day.highC <= 6;
  const lineColor = isColdDay ? '#0284C7' : '#EA580C';
  const fillGrad = ctx.createLinearGradient(0, plotTop, 0, Math.max(plotTop + 1, plotBottom));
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
  ctx.lineWidth = clamp(m.u(3), 2.4, 3.8);
  ctx.lineCap = 'round';
  ctx.lineJoin = 'round';
  ctx.stroke();

  const narrowSteps = stepX < 56;
  const veryNarrowSteps = stepX < 48;
  const nodeR = clamp(m.u(4.6), 3.6, 5.5);
  const tempValSize = clamp(chartHCard * 0.074, m.sp(11, 10.5), m.sp(13.5, 12));
  const feelsValSize = clamp(chartHCard * 0.066, m.sp(10.5, 10), m.sp(12, 11));

  pts.forEach(({ x: px, y: py, slot }) => {
    ctx.beginPath();
    ctx.arc(px, py, nodeR, 0, Math.PI * 2);
    ctx.fillStyle = lineColor;
    ctx.fill();

    ctx.beginPath();
    ctx.arc(px, py, nodeR * 0.46, 0, Math.PI * 2);
    ctx.fillStyle = palette.cardBg;
    ctx.fill();

    ctx.textAlign = 'center';
    ctx.fillStyle = palette.textPrimary;
    ctx.font = `500 ${tempValSize}px "JetBrains Mono", monospace`;
    ctx.fillText(`${formatTempValue(slot.tempC, units)}°`, px, py - Math.max(6, m.u(7.5)));

    ctx.fillStyle = palette.textSecondary;
    drawFittedText(ctx, compactHourLabel(slot.hourLabel, narrowSteps), px, plotBottom + metaSize * 1.18, 400, metaSize, '"JetBrains Mono", monospace', stepX * 0.94, 9.5);

    ctx.fillStyle = palette.feelsAccent;
    const flText = veryNarrowSteps
      ? `${formatTempValue(slot.feelsLikeC, units)}°`
      : `FL ${formatTempValue(slot.feelsLikeC, units)}°`;
    drawFittedText(ctx, flText, px, plotBottom + metaSize * 2.28, 400, feelsValSize, '"JetBrains Mono", monospace', stepX * 0.94, 9.5);
  });

  // 3) 4 Dedicated Temperature Metric Tiles (2x2 on ultrawide right column or 4x1 bottom row)
  const cols = isWideTiles ? 4 : 2;
  const rows = isWideTiles ? 1 : 2;
  const mGap = gap * 0.85;
  const tileW = Math.max(60, (metricsW - mGap * (cols - 1)) / cols);
  const tileH = Math.max(48, (metricsH - mGap * (rows - 1)) / rows);
  const subR = clamp(corner * 0.85, 12, Math.min(tileW, tileH) * 0.25);

  const frost =
    day.lowC <= 1
      ? { title: tr('Freeze Risk', 'Ryzyko mrozu'), detail: tr('Watch for black ice', 'Uwaga na gołoledź'), color: palette.rainAccent }
      : day.lowC <= 4
      ? { title: tr('Cold Bridges', 'Zimne mosty'), detail: tr('Near-frost at dawn', 'Przymrozki o świcie'), color: palette.rainAccent }
      : day.highC >= 26
      ? { title: tr('High Heat', 'Upał'), detail: tr('Heavy cabin AC load', 'Wysoka temp. kabiny'), color: palette.warnStatus }
      : { title: tr('No Frost Risk', 'Bez przymrozków'), detail: tr('Normal tire grip', 'Dobra przyczepność'), color: palette.dryStatus };

  const tiles = [
    {
      label: tr('Day High', 'Maks. w dzień'),
      value: formatTemp(day.highC, units),
      detail: tr('Peak at 15:00', 'Szczyt o 15:00'),
      valColor: '#FFFFFF',
      hero: true,
    },
    {
      label: tr('Overnight Low', 'Min. w nocy'),
      value: formatTemp(day.lowC, units),
      detail: tr('Coldest at 06:00', 'Najzimniej o 06:00'),
      valColor: palette.rainAccent,
      hero: false,
    },
    {
      label: tr('Feels Like', 'Odczuwalna'),
      value: `${formatTempValue(feelsMin, units)}° – ${formatTempValue(feelsMax, units)}°`,
      detail: day.rainChance >= 60 ? tr('Damp chill factor', 'Chłód od wilgoci') : tr('Steady comfort', 'Stabilny komfort'),
      valColor: palette.textPrimary,
      hero: false,
    },
    {
      label: tr('Road & Frost', 'Droga i mróz'),
      value: frost.title,
      detail: frost.detail,
      valColor: frost.color,
      hero: false,
    },
  ];

  tiles.forEach((tile, idx) => {
    const col = idx % cols;
    const row = Math.floor(idx / cols);
    const tx = metricsX + col * (tileW + mGap);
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

    const tp = clamp(m.u(10), 7, Math.min(tileW, tileH) * 0.12);
    const innerW = Math.max(40, tileW - tp * 2);
    const lblSize = clamp(tileH * 0.185, m.sp(11.8, 11.2), m.sp(14.2, 13));
    const valSize = clamp(tileH * 0.295, m.sp(16, 14.8), m.sp(23.5, 20));
    const detSize = clamp(tileH * 0.168, m.sp(11.2, 10.8), m.sp(13.5, 12.2));

    ctx.textAlign = 'left';
    ctx.fillStyle = tile.hero ? '#FEF3C7' : palette.textSecondary;
    drawFittedText(ctx, tile.label, tx + tp, ty + tp + lblSize * 0.85, 400, lblSize, '"Plus Jakarta Sans", sans-serif', innerW, m.sp(10, 10));

    ctx.fillStyle = tile.valColor;
    drawFittedText(ctx, tile.value, tx + tp, ty + tileH * 0.56 + valSize * 0.16, 500, valSize, '"Outfit", sans-serif', innerW, m.sp(12.5, 12));

    ctx.fillStyle = tile.hero ? '#FEF3C7' : palette.textDetail;
    drawFittedText(ctx, tile.detail, tx + tp, ty + tileH - tp * 0.95, 400, detSize, '"Plus Jakarta Sans", sans-serif', innerW, m.sp(10, 10));
  });
}
