import { OPEN_METEO_HOURLY_FIELDS } from '../data/openMeteoFields';
import { fetchImgwWarningsDirect } from './imgwWarnings';
import { readOpenMeteoPressure } from '../utils/pressure';
import type {
  AirQualityInfo,
  DailyForecastItem,
  DayRainSlot,
  DayTempSlot,
  HourlyForecastItem,
  ImgwRadarManifest,
  ImgwWarning,
  ProviderAvailability,
  RainMinutePoint,
  RainViewerManifest,
  RoadCondition,
  WeatherCityData,
  WeatherCondition,
  WeatherProvider,
  WiperSpeed,
} from '../types/weather';
import { classifyRainIntensity, getWiperForRain } from '../data/weatherData';
import {
  cleanRegionName,
  deriveLocalizedDrivingAdvisory,
  deriveLocalizedRainHeadline,
  getApiLang,
  getLocaleTag,
  isPolishLocale,
  tr,
  translateCondition,
} from '../i18n/translations';

export interface GeocodedPlace {
  name: string;
  region: string;
  country: string;
  lat: number;
  lng: number;
  placeType?: string;
}

export interface LiveWeatherFetchResult {
  city: WeatherCityData;
  provider: WeatherProvider;
  apiVersion: string;
}

export class WeatherProviderError extends Error {
  code: string;
  constructor(code: string, message: string) {
    super(message);
    this.code = code;
  }
}

const COMPASS_DIRS = [
  'N', 'NNE', 'NE', 'ENE', 'E', 'ESE', 'SE', 'SSE',
  'S', 'SSW', 'SW', 'WSW', 'W', 'WNW', 'NW', 'NNW',
];

function degToCompass(deg: number): string {
  const norm = ((deg % 360) + 360) % 360;
  return COMPASS_DIRS[Math.round(norm / 22.5) % 16];
}

function computeDewPointC(tempC: number, humidityPct: number): number {
  const rh = Math.max(5, Math.min(100, humidityPct));
  const a = 17.27;
  const b = 237.7;
  const alpha = (a * tempC) / (b + tempC) + Math.log(rh / 100);
  return Math.round((b * alpha) / (a - alpha));
}

function mapWmoCode(code: number): { condition: WeatherCondition; label: string } {
  let condition: WeatherCondition = 'cloudy';
  let fallback = 'Cloudy';
  if (code === 0) { condition = 'clear'; fallback = 'Clear Skies'; }
  else if (code === 1 || code === 2) { condition = 'partly-cloudy'; fallback = 'Partly Cloudy'; }
  else if (code === 3) { condition = 'cloudy'; fallback = 'Overcast'; }
  else if (code === 45 || code === 48) { condition = 'fog'; fallback = 'Fog & Mist'; }
  else if (code === 56 || code === 57) {
    return { condition: 'sleet', label: tr('Freezing Drizzle', 'Marznąca mżawka') };
  }
  else if (code >= 51 && code <= 55) { condition = 'drizzle'; fallback = 'Light Drizzle'; }
  else if (code === 61 || code === 63 || code === 80 || code === 81) { condition = 'rain'; fallback = 'Steady Rain'; }
  else if (code === 66 || code === 67) {
    return { condition: 'sleet', label: tr('Freezing Rain', 'Marznący deszcz') };
  }
  else if (code === 65 || code === 82) { condition = 'heavy-rain'; fallback = 'Heavy Rain'; }
  else if (code === 71) {
    return { condition: 'snow', label: tr('Light Snow', 'Lekki śnieg') };
  }
  else if (code === 73 || code === 77 || code === 85) {
    return { condition: 'snow', label: tr('Snowfall', 'Opady śniegu') };
  }
  else if (code === 75 || code === 86) {
    return { condition: 'snow', label: tr('Heavy Snow', 'Silny śnieg') };
  } else if (code >= 95) { condition = 'thunderstorm'; fallback = 'Thunderstorm'; }
  return { condition, label: translateCondition(condition, fallback) };
}

function mapOwmCode(id: number, rawDesc?: string): { condition: WeatherCondition; label: string } {
  const pretty = rawDesc
    ? rawDesc.charAt(0).toUpperCase() + rawDesc.slice(1)
    : '';
  let condition: WeatherCondition = 'cloudy';
  let fallback = 'Overcast';
  if (id >= 200 && id < 300) { condition = 'thunderstorm'; fallback = 'Thunderstorm'; }
  else if (id >= 300 && id < 400) { condition = 'drizzle'; fallback = 'Light Drizzle'; }
  else if (id === 511 || (id >= 611 && id <= 616)) {
    return { condition: 'sleet', label: pretty || tr('Rain & Snow', 'Śnieg z deszczem') };
  }
  else if (id === 500 || id === 501 || id === 520 || id === 521) { condition = 'rain'; fallback = 'Rain Showers'; }
  else if (id >= 502 && id < 600) { condition = 'heavy-rain'; fallback = 'Heavy Rain'; }
  else if (id >= 600 && id < 700) {
    return { condition: 'snow', label: pretty || tr('Snowfall', 'Opady śniegu') };
  }
  else if (id >= 700 && id < 800) { condition = 'fog'; fallback = 'Fog & Haze'; }
  else if (id === 800) { condition = 'clear'; fallback = 'Clear Skies'; }
  else if (id === 801 || id === 802) { condition = 'partly-cloudy'; fallback = 'Partly Cloudy'; }
  return { condition, label: pretty || translateCondition(condition, fallback) };
}

function mapGoogleWeatherType(
  rawType?: string,
  rawDesc?: string
): { condition: WeatherCondition; label: string } {
  const type = (rawType || '').toUpperCase();
  const pretty = rawDesc ? rawDesc.charAt(0).toUpperCase() + rawDesc.slice(1) : '';
  let condition: WeatherCondition = 'cloudy';
  let fallback = 'Overcast';

  if (type.includes('THUNDER') || type.includes('HAIL')) {
    condition = 'thunderstorm';
    fallback = 'Thunderstorm';
  } else if (
    (type.includes('RAIN') && type.includes('SNOW')) ||
    type.includes('SLEET') ||
    type.includes('FREEZING') ||
    type.includes('ICE_PELLET') ||
    type.includes('MIXED')
  ) {
    condition = 'sleet';
    fallback = 'Rain & Snow';
  } else if (type.includes('SNOW') || type.includes('BLIZZARD') || type.includes('FLURR')) {
    condition = 'snow';
    fallback = 'Snowfall';
  } else if (type.includes('HEAVY_RAIN') || type.includes('MODERATE_TO_HEAVY_RAIN') || type.includes('PERIODICALLY_HEAVY')) {
    condition = 'heavy-rain';
    fallback = 'Heavy Rain';
  } else if (type.includes('LIGHT_RAIN') || type.includes('DRIZZLE') || type.includes('CHANCE_OF_SHOWERS')) {
    condition = 'drizzle';
    fallback = 'Light Rain';
  } else if (type.includes('RAIN') || type.includes('SHOWER')) {
    condition = 'rain';
    fallback = 'Rain Showers';
  } else if (type.includes('FOG') || type.includes('MIST') || type.includes('HAZE')) {
    condition = 'fog';
    fallback = 'Fog & Mist';
  } else if (type === 'CLEAR' || type === 'MOSTLY_CLEAR') {
    condition = 'clear';
    fallback = 'Clear Skies';
  } else if (type === 'PARTLY_CLOUDY' || type === 'MOSTLY_CLOUDY') {
    condition = 'partly-cloudy';
    fallback = 'Partly Cloudy';
  }

  return { condition, label: pretty || translateCondition(condition, fallback) };
}

/** Reads a number the provider may leave out, without turning a gap into 0. */
function optionalNumber(value: unknown, convert: (n: number) => number): number | undefined {
  return typeof value === 'number' && Number.isFinite(value) ? convert(value) : undefined;
}

function computeHourlyEvapMm(
  tempC: number,
  humidity: number,
  dewPointC: number,
  windKmh: number,
  isDay: boolean,
  weatherCode: number
): number {
  let tempFactor: number;
  if (tempC <= 0) tempFactor = 0.02;
  else if (tempC <= 5) tempFactor = 0.02 + tempC * 0.014;
  else if (tempC <= 15) tempFactor = 0.09 + (tempC - 5) * 0.026;
  else tempFactor = Math.min(0.95, 0.35 + (tempC - 15) * 0.045);

  const spread = Math.max(0, tempC - dewPointC);
  const clampedRh = Math.min(100, Math.max(10, humidity));
  const baseRhFactor = Math.min(1.35, Math.max(0.12, (100 - clampedRh) / 45));
  let rhFactor = baseRhFactor;
  if (humidity >= 95 || spread <= 1.0) rhFactor = 0.1;
  else if (spread <= 2.0) rhFactor = baseRhFactor * 0.45;
  else if (spread <= 4.0) rhFactor = baseRhFactor * 0.75;

  const sunFactor = !isDay
    ? 0.35
    : weatherCode === 0
    ? 1.65
    : weatherCode === 1 || weatherCode === 2
    ? 1.25
    : 0.7;

  const windFactor = Math.min(1.6, Math.max(0.65, 0.65 + Math.max(0, windKmh) * 0.025));
  return tempFactor * rhFactor * sunFactor * windFactor;
}

function deriveRoadCondition(
  rainMmH: number,
  peak60m: number,
  tempC = 10,
  condition: WeatherCondition = 'cloudy',
  surfaceFilmMm = 0,
  humidity = 70,
  dewPointC = tempC - 5,
  isDay = true
): RoadCondition {
  const eff = Math.max(rainMmH, peak60m * 0.75);
  const isLiquidPrecip =
    condition === 'drizzle' ||
    condition === 'rain' ||
    condition === 'heavy-rain' ||
    condition === 'thunderstorm';
  const dewSpread = tempC - dewPointC;
  const nightCondensation = !isDay && humidity >= 92 && dewSpread <= 1 && tempC <= 6;
  const residualWet = surfaceFilmMm >= 0.45;
  const residualDamp = surfaceFilmMm >= 0.06;
  if (condition === 'sleet') return tempC <= 0 ? 'Icy' : 'Slushy';
  if (condition === 'snow') return 'Snowy';
  if (condition === 'fog' && tempC <= 0) return 'Icy';
  if (tempC <= 0 && (eff >= 0.08 || isLiquidPrecip || residualWet || residualDamp || nightCondensation)) return 'Icy';
  if (eff >= 7.0) return 'Standing Water';
  if (eff >= 1.8 || condition === 'heavy-rain' || condition === 'thunderstorm') return 'Wet';
  if (eff >= 0.8 && condition === 'rain') return 'Wet';
  if (residualWet) return 'Wet';
  if (eff >= 0.08 || condition === 'drizzle' || condition === 'rain') return 'Damp';
  if (residualDamp || nightCondensation) return 'Damp';
  if (condition === 'fog' && tempC <= 2) return 'Damp';
  return 'Dry';
}

function deriveRainHeadline(
  nowcast: RainMinutePoint[],
  cityName: string,
  condition: WeatherCondition = 'cloudy',
  visibilityKm = 10
): {
  headline: string;
  subtext: string;
} {
  return deriveLocalizedRainHeadline(nowcast, cityName, condition, visibilityKm);
}

function deriveDrivingAdvisory(
  road: RoadCondition,
  visKm: number,
  gustKmh: number,
  tempC: number,
  condition: WeatherCondition = 'cloudy'
): string {
  return deriveLocalizedDrivingAdvisory(road, visKm, gustKmh, tempC, condition);
}

function derivePressureTrend(currentHpa: number, earlierHpa: number): 'Rising' | 'Falling' | 'Steady' {
  const delta = currentHpa - earlierHpa;
  if (delta >= 1.4) return 'Rising';
  if (delta <= -1.4) return 'Falling';
  return 'Steady';
}

function parseHhMmToMinutes(hhmm: string): number | null {
  const parts = hhmm.trim().split(':');
  if (parts.length < 2) return null;
  const h = Number(parts[0]);
  const m = Number(parts[1]);
  if (!Number.isFinite(h) || !Number.isFinite(m) || h < 0 || h > 23 || m < 0 || m > 59) return null;
  return h * 60 + m;
}

function computeDaylightStats(
  curHhMm: string,
  sunriseHhMm: string,
  sunsetHhMm: string,
  isDay: boolean
): { daylightMinutesLeft: number | null; daylightProgress: number | null } {
  const sr = parseHhMmToMinutes(sunriseHhMm);
  const ss = parseHhMmToMinutes(sunsetHhMm);
  const cur = parseHhMmToMinutes(curHhMm);
  if (sr === null || ss === null || cur === null) {
    return { daylightMinutesLeft: null, daylightProgress: null };
  }
  const daySpan = Math.max(60, ss - sr);
  if (isDay && cur >= sr && cur <= ss) {
    return {
      daylightMinutesLeft: Math.max(0, ss - cur),
      daylightProgress: Math.min(1, Math.max(0, (cur - sr) / daySpan)),
    };
  }
  const nightSpan = Math.max(60, 24 * 60 - (ss - sr));
  const leftUntilSunrise =
    cur < sr ? sr - cur : cur >= ss ? 24 * 60 - cur + sr : 0;
  const elapsedNight =
    cur >= ss ? cur - ss : cur < sr ? 24 * 60 - ss + cur : cur - sr < ss - cur ? nightSpan : 0;
  return {
    daylightMinutesLeft: leftUntilSunrise,
    daylightProgress: Math.min(1, Math.max(0, elapsedNight / nightSpan)),
  };
}

function formatUtcOffsetHhMm(epochSec: number, tzOffsetSec: number): string {
  if (!epochSec || !Number.isFinite(epochSec)) return '';
  const d = new Date((epochSec + tzOffsetSec) * 1000);
  const hh = String(d.getUTCHours()).padStart(2, '0');
  const mm = String(d.getUTCMinutes()).padStart(2, '0');
  return `${hh}:${mm}`;
}

function formatDayShort(isoDateStr: string, idx: number): { day: string; date: string } {
  const parts = isoDateStr.split('-').map(Number);
  const dt =
    parts.length === 3
      ? new Date(parts[0], parts[1] - 1, parts[2])
      : new Date(Date.now() + idx * 86400000);
  const locale = getLocaleTag();
  let day =
    idx === 0
      ? tr('Today', 'Dziś')
      : dt.toLocaleDateString(locale, { weekday: 'short' }).replace(/\.$/, '');
  if (isPolishLocale() && idx > 0 && day.length > 0) {
    day = day.charAt(0).toUpperCase() + day.slice(1);
  }
  const date = dt.toLocaleDateString(locale, { month: 'short', day: 'numeric' }).replace(/\.$/, '');
  return { day, date };
}

function computeRainWindow(slots: DayRainSlot[]): string {
  const wet = slots.filter((s) => s.mmPerHour >= 0.12 || s.rainChance >= 45);
  if (wet.length === 0) return tr('Dry all day', 'Sucho cały dzień');
  if (wet.length >= 7) return tr('Most of day', 'Większość dnia');
  if (wet.length === 1) return tr(`Around ${wet[0].hourLabel}`, `Około ${wet[0].hourLabel}`);
  if (wet[0].hourLabel === '00:00' && wet[wet.length - 1].hourLabel === '00:00') return '00:00 – 24:00';
  return `${wet[0].hourLabel} – ${wet[wet.length - 1].hourLabel}`;
}

function buildRadarCellsFromRain(rainRate: number, peak60m: number, windDeg: number, baseCity: WeatherCityData) {
  const eff = Math.max(rainRate, peak60m);
  if (eff < 0.1) {
    // Subtle distant weather system off-screen
    return [
      {
        id: `${baseCity.id}-live-0`,
        x: -0.95,
        y: -0.6,
        vx: 0.35,
        vy: 0.18,
        radiusX: 0.3,
        radiusY: 0.22,
        rotation: 0.2,
        intensity: 0.35,
      },
    ];
  }
  const rad = ((windDeg + 180) * Math.PI) / 180;
  const vx = Math.cos(rad) * 0.65;
  const vy = Math.sin(rad) * 0.65;
  const peakInt = Math.min(1.0, Math.max(0.4, eff / 10));
  return [
    {
      id: `${baseCity.id}-live-1`,
      x: -vx * 0.35,
      y: -vy * 0.35,
      vx,
      vy,
      radiusX: 0.44,
      radiusY: 0.3,
      rotation: rad * 0.5,
      intensity: peakInt,
    },
    {
      id: `${baseCity.id}-live-2`,
      x: -vx * 0.75 + 0.18,
      y: -vy * 0.75 - 0.12,
      vx: vx * 0.95,
      vy: vy * 0.95,
      radiusX: 0.38,
      radiusY: 0.25,
      rotation: rad * 0.4,
      intensity: Math.max(0.35, peakInt * 0.75),
    },
  ];
}

// ---------------------------------------------------------------------------
// Open-Meteo Normalizer
// ---------------------------------------------------------------------------
function normalizeOpenMeteo(
  raw: Record<string, unknown>,
  baseCity: WeatherCityData
): WeatherCityData {
  const cur = (raw.current || {}) as Record<string, number | string | undefined>;
  const min15 = (raw.minutely_15 || {}) as {
    time?: string[];
    precipitation?: number[];
  };
  const hr = (raw.hourly || {}) as {
    time?: string[];
    temperature_2m?: number[];
    apparent_temperature?: number[];
    relative_humidity_2m?: number[];
    dew_point_2m?: number[];
    precipitation_probability?: number[];
    precipitation?: number[];
    weather_code?: number[];
    wind_speed_10m?: number[];
    is_day?: number[];
    wind_gusts_10m?: number[];
    visibility?: number[];
  };
  const dy = (raw.daily || {}) as {
    time?: string[];
    weather_code?: number[];
    temperature_2m_max?: number[];
    temperature_2m_min?: number[];
    precipitation_sum?: number[];
    precipitation_probability_max?: number[];
    wind_speed_10m_max?: number[];
    sunrise?: string[];
    sunset?: string[];
  };

  const tempC = Math.round(Number(cur.temperature_2m ?? baseCity.current.tempC));
  const feelsLikeC = Math.round(Number(cur.apparent_temperature ?? tempC));
  const humidity = Math.round(Number(cur.relative_humidity_2m ?? 70));
  const dewPointC = Math.round(Number(cur.dew_point_2m ?? computeDewPointC(tempC, humidity)));
  const windKmh = Math.round(Number(cur.wind_speed_10m ?? 12));
  const windGustKmh = Math.round(Number(cur.wind_gusts_10m ?? Math.max(windKmh + 8, windKmh * 1.35)));
  const windDeg = Math.round(Number(cur.wind_direction_10m ?? 225));
  const visibilityKm = Number((Number(cur.visibility ?? 10000) / 1000).toFixed(1));
  const uvIndex = Math.round(Number(cur.uv_index ?? 1));
  const isDay = Number(cur.is_day ?? 1) === 1;
  const wmo = mapWmoCode(Number(cur.weather_code ?? 3));

  // Build 13 points (0..60m in 5-min steps) by linearly interpolating 15-minute precipitation
  const intervalSec = Math.min(3600, Math.max(60, Number(cur.interval ?? 900)));
  const curPrecipMmH = Math.max(0, Number(cur.precipitation ?? 0)) * (3600 / intervalSec);
  const p15 = (min15.precipitation || []).map((v) => Math.max(0, Number(v || 0) * 4)); // mm per 15m -> mm/h
  const nowcast60m: RainMinutePoint[] = [];
  for (let i = 0; i <= 12; i++) {
    const minOff = i * 5;
    const fIdx = minOff / 15;
    const i0 = Math.floor(fIdx);
    const i1 = Math.min(Math.max(p15.length - 1, 0), i0 + 1);
    const frac = fIdx - i0;
    const v0 = p15[i0] ?? curPrecipMmH;
    const v1 = p15[i1] ?? v0;
    const mmPerHour = Number((v0 + (v1 - v0) * frac).toFixed(2));
    const prob = mmPerHour >= 0.08 ? Math.min(98, Math.round(45 + mmPerHour * 10)) : Math.min(25, Math.round(Number(hr.precipitation_probability?.[0] ?? 10) * 0.5));
    nowcast60m.push({
      minuteOffset: minOff,
      label: minOff === 0 ? 'Now' : `+${minOff}m`,
      mmPerHour,
      probability: prob,
      intensity: classifyRainIntensity(mmPerHour),
    });
  }

  const currentRainMmH = Number(Math.max(curPrecipMmH, nowcast60m[0]?.mmPerHour ?? 0).toFixed(2));
  const peak60m = Math.max(...nowcast60m.map((p) => p.mmPerHour), 0);

  // Locate current hour index in hourly array
  const curTimeStr = typeof cur.time === 'string' ? cur.time.slice(0, 13) : '';
  const hourlyTimes = hr.time || [];
  let startHrIdx = hourlyTimes.findIndex((t) => t.slice(0, 13) >= curTimeStr);
  if (startHrIdx < 0) startHrIdx = 0;

  const hourly: HourlyForecastItem[] = [];
  for (let i = 0; i < 12 && startHrIdx + i < hourlyTimes.length; i++) {
    const idx = startHrIdx + i;
    const tStr = hourlyTimes[idx] || '';
    const hhmm = i === 0 ? 'Now' : tStr.slice(11, 16) || `+${i}h`;
    const code = mapWmoCode(Number(hr.weather_code?.[idx] ?? 3));
    hourly.push({
      time: hhmm,
      tempC: Math.round(Number(hr.temperature_2m?.[idx] ?? tempC)),
      condition: code.condition,
      rainChance: Math.round(Number(hr.precipitation_probability?.[idx] ?? 0)),
      rainMm: Number(Number(hr.precipitation?.[idx] ?? 0).toFixed(1)),
      windKmh: Math.round(Number(hr.wind_speed_10m?.[idx] ?? windKmh)),
      gustKmh: optionalNumber(hr.wind_gusts_10m?.[idx], Math.round),
      visibilityKm: optionalNumber(hr.visibility?.[idx], (m) => Math.round(m / 100) / 10),
    });
  }

  // Group all 168 hourly points by date YYYY-MM-DD for real per-day Day Rain & Day Temp slots
  const hourlyByDate = new Map<string, number[]>();
  hourlyTimes.forEach((t, idx) => {
    const dKey = t.slice(0, 10);
    const list = hourlyByDate.get(dKey);
    if (list) list.push(idx);
    else hourlyByDate.set(dKey, [idx]);
  });

  const dailyTimes = dy.time || [];
  const daily: DailyForecastItem[] = dailyTimes.slice(0, 7).map((dKey, idx) => {
    const { day, date } = formatDayShort(dKey, idx);
    const w = mapWmoCode(Number(dy.weather_code?.[idx] ?? 3));
    const indices = hourlyByDate.get(dKey) || [];
    const nextDayKey = dailyTimes[idx + 1] || '';
    const nextDayIndices = nextDayKey ? hourlyByDate.get(nextDayKey) || [] : [];

    // Build 9 real 3-hour slots (00:00, 03:00, ..., 21:00, 00:00) from Open-Meteo's 168-hour dataset
    const targetHours = [0, 3, 6, 9, 12, 15, 18, 21];
    const dayRainSlots: DayRainSlot[] = [];
    const dayTempSlots: DayTempSlot[] = [];

    if (indices.length >= 8) {
      for (const targetH of targetHours) {
        const slotIdxList = indices.filter((hi) => {
          const hVal = Number((hourlyTimes[hi] || '').slice(11, 13));
          return hVal >= targetH && hVal < targetH + 3;
        });
        const label = `${String(targetH).padStart(2, '0')}:00`;
        if (slotIdxList.length > 0) {
          const maxMm = Math.max(...slotIdxList.map((hi) => Number(hr.precipitation?.[hi] ?? 0)));
          const avgMm = slotIdxList.reduce((s, hi) => s + Number(hr.precipitation?.[hi] ?? 0), 0) / slotIdxList.length;
          const maxProb = Math.max(...slotIdxList.map((hi) => Number(hr.precipitation_probability?.[hi] ?? 0)));
          const midIdx = slotIdxList[Math.floor(slotIdxList.length / 2)];
          dayRainSlots.push({
            hourLabel: label,
            mmPerHour: Number(Math.max(avgMm, maxMm * 0.75).toFixed(2)),
            rainChance: Math.round(maxProb),
          });
          dayTempSlots.push({
            hourLabel: label,
            tempC: Math.round(Number(hr.temperature_2m?.[midIdx] ?? tempC)),
            feelsLikeC: Math.round(Number(hr.apparent_temperature?.[midIdx] ?? hr.temperature_2m?.[midIdx] ?? tempC)),
          });
        }
      }
      if (dayRainSlots.length === 8 && dayTempSlots.length === 8) {
        const nextMidnightIdx =
          nextDayIndices.find((hi) => Number((hourlyTimes[hi] || '').slice(11, 13)) === 0) ??
          indices[indices.length - 1];
        if (nextMidnightIdx !== undefined) {
          dayRainSlots.push({
            hourLabel: '00:00',
            mmPerHour: Number(Math.max(0, Number(hr.precipitation?.[nextMidnightIdx] ?? dayRainSlots[7].mmPerHour)).toFixed(2)),
            rainChance: Math.round(Number(hr.precipitation_probability?.[nextMidnightIdx] ?? dayRainSlots[7].rainChance)),
          });
          const t00 = Math.round(Number(hr.temperature_2m?.[nextMidnightIdx] ?? dayTempSlots[7].tempC));
          dayTempSlots.push({
            hourLabel: '00:00',
            tempC: t00,
            feelsLikeC: Math.round(Number(hr.apparent_temperature?.[nextMidnightIdx] ?? t00)),
          });
        } else {
          dayRainSlots.push({ ...dayRainSlots[7], hourLabel: '00:00' });
          dayTempSlots.push({ ...dayTempSlots[7], hourLabel: '00:00' });
        }
      }
    }

    const lowC = Math.round(Number(dy.temperature_2m_min?.[idx] ?? tempC - 3));
    const highC = Math.round(Number(dy.temperature_2m_max?.[idx] ?? tempC + 3));
    const rainChance = Math.round(Number(dy.precipitation_probability_max?.[idx] ?? 0));
    const rainTotalMm = Number(Number(dy.precipitation_sum?.[idx] ?? 0).toFixed(1));

    return {
      day,
      date,
      condition: w.condition,
      conditionLabel: w.label,
      lowC,
      highC,
      rainChance,
      rainTotalMm,
      rainWindow: dayRainSlots.length >= 8 ? computeRainWindow(dayRainSlots) : rainTotalMm > 0.2 ? tr('Showers likely', 'Możliwe opady') : tr('Dry all day', 'Sucho cały dzień'),
      windKmh: Math.round(Number(dy.wind_speed_10m_max?.[idx] ?? windKmh)),
      dayRainSlots: dayRainSlots.length >= 8 ? dayRainSlots : undefined,
      dayTempSlots: dayTempSlots.length >= 8 ? dayTempSlots : undefined,
    };
  });

  /** Water left on the road after one more hour of rain and drying, and whether it is damp. */
  const advanceRoadFilm = (filmMm: number, idx: number): { filmMm: number; damp: boolean } => {
    const precipMm = Math.max(0, Number(hr.precipitation?.[idx] ?? 0));
    const hTemp = Number(hr.temperature_2m?.[idx] ?? tempC);
    const hRh = Number(hr.relative_humidity_2m?.[idx] ?? humidity);
    const hDew = Number(hr.dew_point_2m?.[idx] ?? computeDewPointC(Math.round(hTemp), Math.round(hRh)));
    const hWind = Number(hr.wind_speed_10m?.[idx] ?? windKmh);
    const hIsDay = Number(hr.is_day?.[idx] ?? (isDay ? 1 : 0)) === 1;
    const hCode = Number(hr.weather_code?.[idx] ?? 3);

    const wetted = precipMm > 0 ? Math.min(2.5, filmMm + precipMm) : filmMm;
    const condensation = !hIsDay && hRh >= 92 && hTemp - hDew <= 1 && hTemp <= 6;
    const evapMm = computeHourlyEvapMm(hTemp, hRh, hDew, hWind, hIsDay, hCode);
    return { filmMm: Math.max(0, wetted - evapMm), damp: wetted >= 0.06 || condensation };
  };

  let surfaceFilmMm = 0;
  const pastStart = Math.max(0, startHrIdx - 12);
  for (let pIdx = pastStart; pIdx < startHrIdx; pIdx++) {
    if (pIdx >= (hr.precipitation?.length ?? 0)) break;
    surfaceFilmMm = advanceRoadFilm(surfaceFilmMm, pIdx).filmMm;
  }
  let futureFilmMm = surfaceFilmMm;
  hourly.forEach((item, i) => {
    const next = advanceRoadFilm(futureFilmMm, startHrIdx + i);
    futureFilmMm = next.filmMm;
    item.roadWet = next.damp;
  });

  const roadCondition = deriveRoadCondition(
    currentRainMmH,
    peak60m,
    tempC,
    wmo.condition,
    surfaceFilmMm,
    humidity,
    dewPointC,
    isDay
  );
  const { headline, subtext } = deriveRainHeadline(nowcast60m, baseCity.name, wmo.condition, visibilityKm);
  const localTime = typeof cur.time === 'string' && cur.time.length >= 16 ? cur.time.slice(11, 16) : baseCity.localTimeLabel;
  const { hpa: pressureHpa, delta3h: pressureDelta3h } = readOpenMeteoPressure(
    cur,
    (hr as { pressure_msl?: number[] }).pressure_msl,
    startHrIdx
  );
  const pressureTrend = derivePressureTrend(pressureDelta3h, 0);
  const sunriseTime = typeof dy.sunrise?.[0] === 'string' && dy.sunrise[0].length >= 16 ? dy.sunrise[0].slice(11, 16) : '';
  const sunsetTime = typeof dy.sunset?.[0] === 'string' && dy.sunset[0].length >= 16 ? dy.sunset[0].slice(11, 16) : '';
  const { daylightMinutesLeft, daylightProgress } = computeDaylightStats(localTime, sunriseTime, sunsetTime, isDay);
  const hrCape = (hr as { cape?: number[] }).cape;
  let capeJkg = 0;
  if (Array.isArray(hrCape)) {
    const capeEnd = Math.min(hrCape.length, startHrIdx + 4);
    for (let cIdx = startHrIdx; cIdx < capeEnd; cIdx++) {
      const val = Math.round(Number(hrCape[cIdx] ?? 0));
      if (Number.isFinite(val) && val > capeJkg) capeJkg = val;
    }
  }

  return {
    ...baseCity,
    localTimeLabel: localTime,
    dataSource: 'open-meteo',
    apiVersion: 'Open-Meteo + RainViewer',
    lastUpdatedIso: new Date().toISOString(),
    current: {
      tempC,
      feelsLikeC,
      highC: daily[0]?.highC ?? tempC + 2,
      lowC: daily[0]?.lowC ?? tempC - 2,
      condition: wmo.condition,
      conditionLabel: wmo.label,
      humidity,
      dewPointC,
      windKmh,
      windGustKmh,
      windDirection: degToCompass(windDeg),
      windDeg,
      visibilityKm,
      pressureHpa,
      pressureTrend,
      pressureDelta3h,
      uvIndex,
      rainRateMmH: currentRainMmH,
      rainSummaryHeadline: headline,
      rainSummarySubtext: subtext,
      roadCondition,
      wiperRecommendation: getWiperForRain(Math.max(currentRainMmH, peak60m * 0.65), wmo.condition),
      drivingAdvisory: deriveDrivingAdvisory(roadCondition, visibilityKm, windGustKmh, tempC, wmo.condition),
      isDay,
      sunriseTime,
      sunsetTime,
      daylightMinutesLeft,
      daylightProgress,
      capeJkg,
    },
    nowcast60m,
    hourly: hourly.length > 0 ? hourly : baseCity.hourly,
    daily: daily.length > 0 ? daily : baseCity.daily,
    radarCells: buildRadarCellsFromRain(currentRainMmH, peak60m, windDeg, baseCity),
  };
}

// ---------------------------------------------------------------------------
// OpenWeatherMap Normalizer (supports both One Call 3.0 and Free 2.5)
// ---------------------------------------------------------------------------
function normalizeOpenWeatherOneCall(
  raw: Record<string, unknown>,
  baseCity: WeatherCityData
): WeatherCityData {
  const cur = (raw.current || {}) as Record<string, unknown>;
  const weatherArr = (cur.weather as Array<{ id: number; description?: string }>) || [];
  const owmCond = mapOwmCode(weatherArr[0]?.id ?? 803, weatherArr[0]?.description);

  const tempC = Math.round(Number(cur.temp ?? baseCity.current.tempC));
  const feelsLikeC = Math.round(Number(cur.feels_like ?? tempC));
  const humidity = Math.round(Number(cur.humidity ?? 70));
  const dewPointC = Math.round(Number(cur.dew_point ?? computeDewPointC(tempC, humidity)));
  const windKmh = Math.round(Number(cur.wind_speed ?? 3) * 3.6);
  const windGustKmh = Math.round(Number(cur.wind_gust ?? Number(cur.wind_speed ?? 3) * 1.35) * 3.6);
  const windDeg = Math.round(Number(cur.wind_deg ?? 225));
  const visibilityKm = Number((Number(cur.visibility ?? 10000) / 1000).toFixed(1));
  const pressureHpa = Math.round(Number(cur.pressure ?? 1013));
  const uvIndex = Math.round(Number(cur.uvi ?? 1));
  const rainObj = cur.rain as { '1h'?: number } | undefined;
  const snowObj = cur.snow as { '1h'?: number } | undefined;
  const curRain1h = Number(rainObj?.['1h'] ?? 0) + Number(snowObj?.['1h'] ?? 0);

  // True 1-minute rain array -> 13 points (0..60m in 5-min steps)
  const minutely = (raw.minutely as Array<{ dt: number; precipitation: number }>) || [];
  const nowcast60m: RainMinutePoint[] = [];
  for (let i = 0; i <= 12; i++) {
    const minOff = i * 5;
    let mmPerHour = curRain1h;
    if (minutely.length > 0) {
      const start = Math.min(minutely.length - 1, minOff);
      const end = Math.min(minutely.length, start + 5);
      const slice = minutely.slice(start, Math.max(start + 1, end));
      const avg = slice.reduce((s, p) => s + Number(p.precipitation || 0), 0) / slice.length;
      mmPerHour = Number(avg.toFixed(2));
    }
    nowcast60m.push({
      minuteOffset: minOff,
      label: minOff === 0 ? 'Now' : `+${minOff}m`,
      mmPerHour,
      probability: mmPerHour >= 0.1 ? Math.min(99, Math.round(50 + mmPerHour * 10)) : 10,
      intensity: classifyRainIntensity(mmPerHour),
    });
  }

  const peak60m = Math.max(...nowcast60m.map((p) => p.mmPerHour), 0);
  const tzOffsetSec = Number(raw.timezone_offset ?? 0);

  const rawHourly = (raw.hourly as Array<Record<string, unknown>>) || [];
  const hourly: HourlyForecastItem[] = rawHourly.slice(0, 12).map((h, i) => {
    const dtMs = (Number(h.dt ?? 0) + tzOffsetSec) * 1000;
    const d = new Date(dtMs);
    const hh = String(d.getUTCHours()).padStart(2, '0');
    const wArr = (h.weather as Array<{ id: number; description?: string }>) || [];
    const wc = mapOwmCode(wArr[0]?.id ?? 803, wArr[0]?.description);
    const rObj = h.rain as { '1h'?: number } | undefined;
    const sObj = h.snow as { '1h'?: number } | undefined;
    return {
      time: i === 0 ? 'Now' : `${hh}:00`,
      tempC: Math.round(Number(h.temp ?? tempC)),
      condition: wc.condition,
      rainChance: Math.round(Number(h.pop ?? 0) * 100),
      rainMm: Number((Number(rObj?.['1h'] ?? 0) + Number(sObj?.['1h'] ?? 0)).toFixed(1)),
      windKmh: Math.round(Number(h.wind_speed ?? 3) * 3.6),
      gustKmh: optionalNumber(h.wind_gust, (ms) => Math.round(ms * 3.6)),
      visibilityKm: optionalNumber(h.visibility, (m) => Math.round(m / 100) / 10),
    };
  });

  // Group 48h hourly items by local date for real Day 1 & Day 2 timelines
  const hourlyByDate = new Map<string, Array<Record<string, unknown>>>();
  rawHourly.forEach((h) => {
    const dtMs = (Number(h.dt ?? 0) + tzOffsetSec) * 1000;
    const dKey = new Date(dtMs).toISOString().slice(0, 10);
    const list = hourlyByDate.get(dKey);
    if (list) list.push(h);
    else hourlyByDate.set(dKey, [h]);
  });

  const rawDaily = (raw.daily as Array<Record<string, unknown>>) || [];
  const daily: DailyForecastItem[] = rawDaily.slice(0, 7).map((d, idx) => {
    const dtMs = (Number(d.dt ?? 0) + tzOffsetSec) * 1000;
    const dKey = new Date(dtMs).toISOString().slice(0, 10);
    const { day, date } = formatDayShort(dKey, idx);
    const wArr = (d.weather as Array<{ id: number; description?: string }>) || [];
    const wc = mapOwmCode(wArr[0]?.id ?? 803, wArr[0]?.description);
    const tObj = (d.temp || {}) as { min?: number; max?: number };
    const rainTotalMm = Number((Number(d.rain ?? 0) + Number(d.snow ?? 0)).toFixed(1));
    const rainChance = Math.round(Number(d.pop ?? 0) * 100);

    // If we have hourly coverage for this day (days 1-2 in One Call 3.0), build real 00:00–00:00 slots
    const dayHours = hourlyByDate.get(dKey);
    const nextDayDate = rawDaily[idx + 1]
      ? new Date((Number(rawDaily[idx + 1].dt ?? 0) + tzOffsetSec) * 1000).toISOString().slice(0, 10)
      : '';
    const nextDayHours = nextDayDate ? hourlyByDate.get(nextDayDate) : undefined;
    let dayRainSlots: DayRainSlot[] | undefined;
    let dayTempSlots: DayTempSlot[] | undefined;
    if (dayHours && dayHours.length >= 16) {
      const rSlots: DayRainSlot[] = [];
      const tSlots: DayTempSlot[] = [];
      for (const targetH of [0, 3, 6, 9, 12, 15, 18, 21]) {
        const match = dayHours.find((h) => {
          const hrNum = new Date((Number(h.dt ?? 0) + tzOffsetSec) * 1000).getUTCHours();
          return hrNum >= targetH && hrNum < targetH + 3;
        }) ?? dayHours[0];
        const rObj = match.rain as { '1h'?: number } | undefined;
        const sObj = match.snow as { '1h'?: number } | undefined;
        const lbl = `${String(targetH).padStart(2, '0')}:00`;
        rSlots.push({
          hourLabel: lbl,
          mmPerHour: Number((Number(rObj?.['1h'] ?? 0) + Number(sObj?.['1h'] ?? 0)).toFixed(2)),
          rainChance: Math.round(Number(match.pop ?? 0) * 100),
        });
        tSlots.push({
          hourLabel: lbl,
          tempC: Math.round(Number(match.temp ?? tempC)),
          feelsLikeC: Math.round(Number(match.feels_like ?? match.temp ?? tempC)),
        });
      }
      const midnightMatch =
        nextDayHours?.find((h) => new Date((Number(h.dt ?? 0) + tzOffsetSec) * 1000).getUTCHours() === 0) ??
        dayHours[dayHours.length - 1];
      if (midnightMatch) {
        const rObj = midnightMatch.rain as { '1h'?: number } | undefined;
        const sObj = midnightMatch.snow as { '1h'?: number } | undefined;
        rSlots.push({
          hourLabel: '00:00',
          mmPerHour: Number((Number(rObj?.['1h'] ?? 0) + Number(sObj?.['1h'] ?? 0)).toFixed(2)),
          rainChance: Math.round(Number(midnightMatch.pop ?? 0) * 100),
        });
        tSlots.push({
          hourLabel: '00:00',
          tempC: Math.round(Number(midnightMatch.temp ?? tempC)),
          feelsLikeC: Math.round(Number(midnightMatch.feels_like ?? midnightMatch.temp ?? tempC)),
        });
      }
      dayRainSlots = rSlots;
      dayTempSlots = tSlots;
    }

    return {
      day,
      date,
      condition: wc.condition,
      conditionLabel: wc.label,
      lowC: Math.round(Number(tObj.min ?? tempC - 3)),
      highC: Math.round(Number(tObj.max ?? tempC + 3)),
      rainChance,
      rainTotalMm,
      rainWindow: dayRainSlots ? computeRainWindow(dayRainSlots) : rainTotalMm > 0.2 ? tr('Intermittent showers', 'Przelotne opady') : tr('Dry all day', 'Sucho cały dzień'),
      windKmh: Math.round(Number(d.wind_speed ?? 3) * 3.6),
      dayRainSlots,
      dayTempSlots,
    };
  });

  const roadCondition = deriveRoadCondition(curRain1h, peak60m, tempC, owmCond.condition);
  const { headline, subtext } = deriveRainHeadline(nowcast60m, baseCity.name, owmCond.condition, visibilityKm);
  const localNow = new Date((Number(cur.dt ?? Date.now() / 1000) + tzOffsetSec) * 1000);
  const localTimeLabel = `${String(localNow.getUTCHours()).padStart(2, '0')}:${String(localNow.getUTCMinutes()).padStart(2, '0')}`;

  return {
    ...baseCity,
    localTimeLabel,
    dataSource: 'openweathermap',
    apiVersion: 'OpenWeatherMap One Call 3.0',
    lastUpdatedIso: new Date().toISOString(),
    current: {
      tempC,
      feelsLikeC,
      highC: daily[0]?.highC ?? tempC + 2,
      lowC: daily[0]?.lowC ?? tempC - 2,
      condition: owmCond.condition,
      conditionLabel: owmCond.label,
      humidity,
      dewPointC,
      windKmh,
      windGustKmh,
      windDirection: degToCompass(windDeg),
      windDeg,
      visibilityKm,
      pressureHpa,
      pressureTrend: (() => {
        const owmHr = (raw.hourly as Array<{ pressure?: number }>) || [];
        const nextP = Number(owmHr[Math.min(3, Math.max(0, owmHr.length - 1))]?.pressure ?? pressureHpa);
        return derivePressureTrend(nextP, pressureHpa);
      })(),
      uvIndex,
      rainRateMmH: Number(Math.max(curRain1h, nowcast60m[0]?.mmPerHour ?? 0).toFixed(1)),
      rainSummaryHeadline: headline,
      rainSummarySubtext: subtext,
      roadCondition,
      wiperRecommendation: getWiperForRain(Math.max(curRain1h, peak60m * 0.65), owmCond.condition),
      drivingAdvisory: deriveDrivingAdvisory(roadCondition, visibilityKm, windGustKmh, tempC, owmCond.condition),
      ...(() => {
        const dt = Number(cur.dt ?? 0);
        const sr = Number(cur.sunrise ?? 0);
        const ss = Number(cur.sunset ?? 0);
        const tz = Number(raw.timezone_offset ?? 0);
        const isDay = sr > 0 && ss > sr ? dt >= sr && dt < ss : true;
        const sunriseTime = formatUtcOffsetHhMm(sr, tz);
        const sunsetTime = formatUtcOffsetHhMm(ss, tz);
        const curHhMm = formatUtcOffsetHhMm(dt, tz);
        return {
          isDay,
          sunriseTime,
          sunsetTime,
          ...computeDaylightStats(curHhMm, sunriseTime, sunsetTime, isDay),
        };
      })(),
    },
    nowcast60m,
    hourly: hourly.length > 0 ? hourly : baseCity.hourly,
    daily: daily.length > 0 ? daily : baseCity.daily,
    radarCells: buildRadarCellsFromRain(curRain1h, peak60m, windDeg, baseCity),
  };
}

function normalizeOpenWeather25(
  raw: { current: Record<string, unknown>; forecast: Record<string, unknown> },
  baseCity: WeatherCityData
): WeatherCityData {
  const cur = raw.current || {};
  const fc = raw.forecast || {};
  const main = (cur.main || {}) as Record<string, number>;
  const wind = (cur.wind || {}) as Record<string, number>;
  const weatherArr = (cur.weather as Array<{ id: number; description?: string }>) || [];
  const owmCond = mapOwmCode(weatherArr[0]?.id ?? 803, weatherArr[0]?.description);

  const tempC = Math.round(Number(main.temp ?? baseCity.current.tempC));
  const feelsLikeC = Math.round(Number(main.feels_like ?? tempC));
  const humidity = Math.round(Number(main.humidity ?? 70));
  const dewPointC = computeDewPointC(tempC, humidity);
  const windKmh = Math.round(Number(wind.speed ?? 3) * 3.6);
  const windGustKmh = Math.round(Number(wind.gust ?? Number(wind.speed ?? 3) * 1.35) * 3.6);
  const windDeg = Math.round(Number(wind.deg ?? 225));
  const visibilityKm = Number((Number(cur.visibility ?? 10000) / 1000).toFixed(1));
  const pressureHpa = Math.round(Number(main.pressure ?? 1013));
  const rainObj = cur.rain as { '1h'?: number } | undefined;
  const snowObj = cur.snow as { '1h'?: number } | undefined;
  const curRain1h = Number(rainObj?.['1h'] ?? 0) + Number(snowObj?.['1h'] ?? 0);

  const list = (fc.list as Array<Record<string, unknown>>) || [];
  const firstFcRain = Number(
    (Number((list[0]?.rain as { '3h'?: number } | undefined)?.['3h'] ?? 0) +
      Number((list[0]?.snow as { '3h'?: number } | undefined)?.['3h'] ?? 0)) /
      3
  );

  const nowcast60m: RainMinutePoint[] = [];
  for (let i = 0; i <= 12; i++) {
    const t = i / 12;
    const rate = Number((curRain1h * (1 - t * 0.6) + firstFcRain * (t * 0.6)).toFixed(2));
    nowcast60m.push({
      minuteOffset: i * 5,
      label: i === 0 ? 'Now' : `+${i * 5}m`,
      mmPerHour: rate,
      probability: rate >= 0.1 ? Math.min(95, Math.round(45 + rate * 10)) : Math.round(Number(list[0]?.pop ?? 0) * 60),
      intensity: classifyRainIntensity(rate),
    });
  }

  const peak60m = Math.max(...nowcast60m.map((p) => p.mmPerHour), 0);
  const tzOffsetSec = Number(cur.timezone ?? 0);

  const hourly: HourlyForecastItem[] = list.slice(0, 10).map((item, i) => {
    const dtMs = (Number(item.dt ?? 0) + tzOffsetSec) * 1000;
    const d = new Date(dtMs);
    const hh = String(d.getUTCHours()).padStart(2, '0');
    const m = (item.main || {}) as Record<string, number>;
    const w = (item.wind || {}) as Record<string, number>;
    const wArr = (item.weather as Array<{ id: number; description?: string }>) || [];
    const wc = mapOwmCode(wArr[0]?.id ?? 803, wArr[0]?.description);
    const r3h =
      Number((item.rain as { '3h'?: number } | undefined)?.['3h'] ?? 0) +
      Number((item.snow as { '3h'?: number } | undefined)?.['3h'] ?? 0);
    return {
      time: i === 0 ? 'Now' : `${hh}:00`,
      tempC: Math.round(Number(m.temp ?? tempC)),
      condition: wc.condition,
      rainChance: Math.round(Number(item.pop ?? 0) * 100),
      rainMm: Number((r3h / 3).toFixed(1)),
      windKmh: Math.round(Number(w.speed ?? 3) * 3.6),
    };
  });

  // Group 5-day/3h entries into daily cards with real 3h DayRain/DayTemp slots
  const byDate = new Map<string, Array<Record<string, unknown>>>();
  list.forEach((item) => {
    const dtMs = (Number(item.dt ?? 0) + tzOffsetSec) * 1000;
    const dKey = new Date(dtMs).toISOString().slice(0, 10);
    const arr = byDate.get(dKey);
    if (arr) arr.push(item);
    else byDate.set(dKey, [item]);
  });

  const dayEntries = Array.from(byDate.entries()).slice(0, 7);
  const daily: DailyForecastItem[] = dayEntries
    .map(([dKey, entries], idx) => {
      const { day, date } = formatDayShort(dKey, idx);
      const temps = entries.map((e) => Number((e.main as Record<string, number>)?.temp ?? tempC));
      const lowC = Math.round(Math.min(...temps));
      const highC = Math.round(Math.max(...temps));
      const rainTotalMm = Number(
        entries
          .reduce(
            (s, e) =>
              s +
              Number((e.rain as { '3h'?: number } | undefined)?.['3h'] ?? 0) +
              Number((e.snow as { '3h'?: number } | undefined)?.['3h'] ?? 0),
            0
          )
          .toFixed(1)
      );
      const rainChance = Math.round(Math.max(...entries.map((e) => Number(e.pop ?? 0))) * 100);
      const maxWind = Math.round(
        Math.max(...entries.map((e) => Number((e.wind as Record<string, number>)?.speed ?? 3))) * 3.6
      );
      const midEntry = entries[Math.floor(entries.length / 2)] || entries[0];
      const wArr = (midEntry.weather as Array<{ id: number; description?: string }>) || [];
      const wc = mapOwmCode(wArr[0]?.id ?? 803, wArr[0]?.description);
      const nextFirst = dayEntries[idx + 1]?.[1]?.[0];

      let dayRainSlots: DayRainSlot[] | undefined;
      let dayTempSlots: DayTempSlot[] | undefined;
      if (entries.length >= 8) {
        dayRainSlots = entries.slice(0, 8).map((e) => {
          const dt = new Date((Number(e.dt ?? 0) + tzOffsetSec) * 1000);
          const lbl = `${String(dt.getUTCHours()).padStart(2, '0')}:00`;
          const r3h =
            Number((e.rain as { '3h'?: number } | undefined)?.['3h'] ?? 0) +
            Number((e.snow as { '3h'?: number } | undefined)?.['3h'] ?? 0);
          return {
            hourLabel: lbl,
            mmPerHour: Number((r3h / 3).toFixed(2)),
            rainChance: Math.round(Number(e.pop ?? 0) * 100),
          };
        });
        if (nextFirst) {
          const r3h =
            Number((nextFirst.rain as { '3h'?: number } | undefined)?.['3h'] ?? 0) +
            Number((nextFirst.snow as { '3h'?: number } | undefined)?.['3h'] ?? 0);
          dayRainSlots.push({
            hourLabel: '00:00',
            mmPerHour: Number((r3h / 3).toFixed(2)),
            rainChance: Math.round(Number(nextFirst.pop ?? 0) * 100),
          });
        } else {
          dayRainSlots.push({ ...dayRainSlots[dayRainSlots.length - 1], hourLabel: '00:00' });
        }
        dayTempSlots = entries.slice(0, 8).map((e) => {
          const dt = new Date((Number(e.dt ?? 0) + tzOffsetSec) * 1000);
          const lbl = `${String(dt.getUTCHours()).padStart(2, '0')}:00`;
          const m = (e.main || {}) as Record<string, number>;
          return {
            hourLabel: lbl,
            tempC: Math.round(Number(m.temp ?? tempC)),
            feelsLikeC: Math.round(Number(m.feels_like ?? m.temp ?? tempC)),
          };
        });
        if (nextFirst) {
          const m = (nextFirst.main || {}) as Record<string, number>;
          dayTempSlots.push({
            hourLabel: '00:00',
            tempC: Math.round(Number(m.temp ?? tempC)),
            feelsLikeC: Math.round(Number(m.feels_like ?? m.temp ?? tempC)),
          });
        } else {
          dayTempSlots.push({ ...dayTempSlots[dayTempSlots.length - 1], hourLabel: '00:00' });
        }
      }

      return {
        day,
        date,
        condition: wc.condition,
        conditionLabel: wc.label,
        lowC,
        highC,
        rainChance,
        rainTotalMm,
        rainWindow: dayRainSlots ? computeRainWindow(dayRainSlots) : rainTotalMm > 0.2 ? tr('Showers likely', 'Możliwe opady') : tr('Dry all day', 'Sucho cały dzień'),
        windKmh: maxWind,
        dayRainSlots,
        dayTempSlots,
      };
    });

  const roadCondition = deriveRoadCondition(curRain1h, peak60m, tempC, owmCond.condition);
  const { headline, subtext } = deriveRainHeadline(nowcast60m, baseCity.name, owmCond.condition, visibilityKm);
  const localNow = new Date((Number(cur.dt ?? Date.now() / 1000) + tzOffsetSec) * 1000);
  const localTimeLabel = `${String(localNow.getUTCHours()).padStart(2, '0')}:${String(localNow.getUTCMinutes()).padStart(2, '0')}`;

  return {
    ...baseCity,
    localTimeLabel,
    dataSource: 'openweathermap',
    apiVersion: 'OpenWeatherMap 2.5',
    lastUpdatedIso: new Date().toISOString(),
    current: {
      tempC,
      feelsLikeC,
      highC: daily[0]?.highC ?? Math.round(Number(main.temp_max ?? tempC + 2)),
      lowC: daily[0]?.lowC ?? Math.round(Number(main.temp_min ?? tempC - 2)),
      condition: owmCond.condition,
      conditionLabel: owmCond.label,
      humidity,
      dewPointC,
      windKmh,
      windGustKmh,
      windDirection: degToCompass(windDeg),
      windDeg,
      visibilityKm,
      pressureHpa,
      pressureTrend: (() => {
        const nextP = Number((list[1]?.main as { pressure?: number } | undefined)?.pressure ?? pressureHpa);
        return derivePressureTrend(nextP, pressureHpa);
      })(),
      uvIndex: 1,
      rainRateMmH: Number(Math.max(curRain1h, nowcast60m[0]?.mmPerHour ?? 0).toFixed(1)),
      rainSummaryHeadline: headline,
      rainSummarySubtext: subtext,
      roadCondition,
      wiperRecommendation: getWiperForRain(Math.max(curRain1h, peak60m * 0.65), owmCond.condition),
      drivingAdvisory: deriveDrivingAdvisory(roadCondition, visibilityKm, windGustKmh, tempC, owmCond.condition),
      ...(() => {
        const sys = (cur.sys || {}) as { sunrise?: number; sunset?: number };
        const dt = Number(cur.dt ?? 0);
        const sr = Number(sys.sunrise ?? 0);
        const ss = Number(sys.sunset ?? 0);
        const tz = Number(cur.timezone ?? 0);
        const isDay = sr > 0 && ss > sr ? dt >= sr && dt < ss : true;
        const sunriseTime = formatUtcOffsetHhMm(sr, tz);
        const sunsetTime = formatUtcOffsetHhMm(ss, tz);
        const curHhMm = formatUtcOffsetHhMm(dt, tz);
        return {
          isDay,
          sunriseTime,
          sunsetTime,
          ...computeDaylightStats(curHhMm, sunriseTime, sunsetTime, isDay),
        };
      })(),
    },
    nowcast60m,
    hourly: hourly.length > 0 ? hourly : baseCity.hourly,
    daily: daily.length > 0 ? daily : baseCity.daily,
    radarCells: buildRadarCellsFromRain(curRain1h, peak60m, windDeg, baseCity),
  };
}

// ---------------------------------------------------------------------------
// Google Maps Platform Weather API Normalizer
// ---------------------------------------------------------------------------
function normalizeGoogleWeather(
  raw: {
    current?: Record<string, unknown>;
    hours?: Record<string, unknown>;
    days?: Record<string, unknown>;
  },
  baseCity: WeatherCityData
): WeatherCityData {
  const cur = (raw.current || {}) as Record<string, unknown>;
  const hoursRoot = (raw.hours || {}) as Record<string, unknown>;
  const daysRoot = (raw.days || {}) as Record<string, unknown>;

  const curCondObj = (cur.weatherCondition || {}) as {
    type?: string;
    description?: { text?: string };
  };
  const gCond = mapGoogleWeatherType(curCondObj.type, curCondObj.description?.text);

  const tempC = Math.round(
    Number((cur.temperature as { degrees?: number } | undefined)?.degrees ?? baseCity.current.tempC)
  );
  const feelsLikeC = Math.round(
    Number((cur.feelsLikeTemperature as { degrees?: number } | undefined)?.degrees ?? tempC)
  );
  const humidity = Math.round(Number(cur.relativeHumidity ?? 70));
  const dewPointC = Math.round(
    Number(
      (cur.dewPoint as { degrees?: number } | undefined)?.degrees ??
        computeDewPointC(tempC, humidity)
    )
  );

  const windObj = (cur.wind || {}) as {
    direction?: { degrees?: number };
    speed?: { value?: number };
    gust?: { value?: number };
  };
  const windKmh = Math.round(Number(windObj.speed?.value ?? 12));
  const windGustKmh = Math.round(
    Number(windObj.gust?.value ?? Math.max(windKmh + 8, windKmh * 1.35))
  );
  const windDeg = Math.round(Number(windObj.direction?.degrees ?? 225));
  const visibilityKm = Number(
    Number((cur.visibility as { distance?: number } | undefined)?.distance ?? 10).toFixed(1)
  );
  const pressureHpa = Math.round(
    Number(
      (cur.airPressure as { meanSeaLevelMillibars?: number } | undefined)?.meanSeaLevelMillibars ??
        1013
    )
  );
  const uvIndex = Math.round(Number(cur.uvIndex ?? 1));

  const curPrecip = (cur.precipitation || {}) as {
    probability?: { percent?: number; type?: string };
    qpf?: { quantity?: number };
    snowQpf?: { quantity?: number };
  };
  const curRain1h = Number(
    Math.max(
      Number(curPrecip.qpf?.quantity ?? 0),
      Number(curPrecip.snowQpf?.quantity ?? 0)
    ).toFixed(2)
  );
  const curProb = Math.round(Number(curPrecip.probability?.percent ?? 0));

  const forecastHours = Array.isArray(hoursRoot.forecastHours)
    ? (hoursRoot.forecastHours as Array<Record<string, unknown>>)
    : [];

  const nextHrPrecip = (forecastHours[0]?.precipitation || {}) as {
    probability?: { percent?: number };
    qpf?: { quantity?: number };
    snowQpf?: { quantity?: number };
  };
  const nextHrRate = Math.max(
    Number(nextHrPrecip.qpf?.quantity ?? curRain1h),
    Number(nextHrPrecip.snowQpf?.quantity ?? 0)
  );
  const nextHrProb = Math.round(Number(nextHrPrecip.probability?.percent ?? curProb));

  const nowcast60m: RainMinutePoint[] = [];
  for (let i = 0; i <= 12; i++) {
    const t = i / 12;
    const rate = Number((curRain1h * (1 - t * 0.65) + nextHrRate * (t * 0.65)).toFixed(2));
    const prob = Math.round(curProb * (1 - t) + nextHrProb * t);
    nowcast60m.push({
      minuteOffset: i * 5,
      label: i === 0 ? 'Now' : `+${i * 5}m`,
      mmPerHour: rate,
      probability: rate >= 0.1 ? Math.max(prob, Math.min(98, Math.round(45 + rate * 10))) : prob,
      intensity: classifyRainIntensity(rate),
    });
  }
  const peak60m = Math.max(...nowcast60m.map((p) => p.mmPerHour), 0);

  const hourly: HourlyForecastItem[] = forecastHours.slice(0, 12).map((h, i) => {
    const ddt = (h.displayDateTime || {}) as { hours?: number };
    const hh = String(Number(ddt.hours ?? i)).padStart(2, '0');
    const hc = (h.weatherCondition || {}) as { type?: string; description?: { text?: string } };
    const mapped = mapGoogleWeatherType(hc.type, hc.description?.text);
    const hp = (h.precipitation || {}) as {
      probability?: { percent?: number };
      qpf?: { quantity?: number };
      snowQpf?: { quantity?: number };
    };
    const hw = (h.wind || {}) as { speed?: { value?: number }; gust?: { value?: number } };
    const hv = (h.visibility || {}) as { distance?: number };
    const mm = Math.max(Number(hp.qpf?.quantity ?? 0), Number(hp.snowQpf?.quantity ?? 0));
    return {
      time: i === 0 ? 'Now' : `${hh}:00`,
      tempC: Math.round(Number((h.temperature as { degrees?: number } | undefined)?.degrees ?? tempC)),
      condition: mapped.condition,
      rainChance: Math.round(Number(hp.probability?.percent ?? 0)),
      rainMm: Number(mm.toFixed(1)),
      windKmh: Math.round(Number(hw.speed?.value ?? windKmh)),
      gustKmh: optionalNumber(hw.gust?.value, Math.round),
      visibilityKm: optionalNumber(hv.distance, (km) => Math.round(km * 10) / 10),
    };
  });

  // Group hourly points by local YYYY-MM-DD for Day Rain / Day Temp slots
  const hourlyByDate = new Map<string, Array<Record<string, unknown>>>();
  forecastHours.forEach((h) => {
    const ddt = (h.displayDateTime || {}) as { year?: number; month?: number; day?: number };
    if (ddt.year && ddt.month && ddt.day) {
      const dKey = `${ddt.year}-${String(ddt.month).padStart(2, '0')}-${String(ddt.day).padStart(2, '0')}`;
      const list = hourlyByDate.get(dKey);
      if (list) list.push(h);
      else hourlyByDate.set(dKey, [h]);
    }
  });

  const forecastDays = Array.isArray(daysRoot.forecastDays)
    ? (daysRoot.forecastDays as Array<Record<string, unknown>>)
    : [];

  const daily: DailyForecastItem[] = forecastDays.slice(0, 7).map((d, idx) => {
    const dd = (d.displayDate || {}) as { year?: number; month?: number; day?: number };
    const dKey =
      dd.year && dd.month && dd.day
        ? `${dd.year}-${String(dd.month).padStart(2, '0')}-${String(dd.day).padStart(2, '0')}`
        : new Date(Date.now() + idx * 86400000).toISOString().slice(0, 10);
    const { day, date } = formatDayShort(dKey, idx);

    const dayPart = (d.daytimeForecast || {}) as Record<string, unknown>;
    const nightPart = (d.nighttimeForecast || {}) as Record<string, unknown>;
    const primaryPart = Object.keys(dayPart).length > 0 ? dayPart : nightPart;

    const dc = (primaryPart.weatherCondition || {}) as {
      type?: string;
      description?: { text?: string };
    };
    const mapped = mapGoogleWeatherType(dc.type, dc.description?.text);

    const dayPrecip = (dayPart.precipitation || {}) as {
      probability?: { percent?: number };
      qpf?: { quantity?: number };
      snowQpf?: { quantity?: number };
    };
    const nightPrecip = (nightPart.precipitation || {}) as {
      probability?: { percent?: number };
      qpf?: { quantity?: number };
      snowQpf?: { quantity?: number };
    };
    const rainChance = Math.round(
      Math.max(
        Number(dayPrecip.probability?.percent ?? 0),
        Number(nightPrecip.probability?.percent ?? 0)
      )
    );
    const rainTotalMm = Number(
      (
        Math.max(Number(dayPrecip.qpf?.quantity ?? 0), Number(dayPrecip.snowQpf?.quantity ?? 0)) +
        Math.max(Number(nightPrecip.qpf?.quantity ?? 0), Number(nightPrecip.snowQpf?.quantity ?? 0))
      ).toFixed(1)
    );

    const dayWind = Number(
      ((dayPart.wind as { speed?: { value?: number } } | undefined)?.speed?.value) ?? 0
    );
    const nightWind = Number(
      ((nightPart.wind as { speed?: { value?: number } } | undefined)?.speed?.value) ?? 0
    );

    const dayHours = hourlyByDate.get(dKey);
    const nextDateIso = new Date(new Date(`${dKey}T12:00:00Z`).getTime() + 86_400_000)
      .toISOString()
      .slice(0, 10);
    const nextDayHours = hourlyByDate.get(nextDateIso);
    let dayRainSlots: DayRainSlot[] | undefined;
    let dayTempSlots: DayTempSlot[] | undefined;
    if (dayHours && dayHours.length >= 10) {
      const rSlots: DayRainSlot[] = [];
      const tSlots: DayTempSlot[] = [];
      for (const targetH of [0, 3, 6, 9, 12, 15, 18, 21]) {
        const match =
          dayHours.find((h) => {
            const hrNum = Number((h.displayDateTime as { hours?: number } | undefined)?.hours ?? -1);
            return hrNum >= targetH && hrNum < targetH + 3;
          }) ?? dayHours[0];
        const mp = (match.precipitation || {}) as {
          probability?: { percent?: number };
          qpf?: { quantity?: number };
          snowQpf?: { quantity?: number };
        };
        const lbl = `${String(targetH).padStart(2, '0')}:00`;
        const mm = Math.max(Number(mp.qpf?.quantity ?? 0), Number(mp.snowQpf?.quantity ?? 0));
        rSlots.push({
          hourLabel: lbl,
          mmPerHour: Number(mm.toFixed(2)),
          rainChance: Math.round(Number(mp.probability?.percent ?? 0)),
        });
        const tVal = Math.round(
          Number((match.temperature as { degrees?: number } | undefined)?.degrees ?? tempC)
        );
        const fVal = Math.round(
          Number((match.feelsLikeTemperature as { degrees?: number } | undefined)?.degrees ?? tVal)
        );
        tSlots.push({
          hourLabel: lbl,
          tempC: tVal,
          feelsLikeC: fVal,
        });
      }
      const midnightMatch =
        nextDayHours?.find((h) => Number((h.displayDateTime as { hours?: number } | undefined)?.hours ?? -1) === 0) ??
        dayHours[dayHours.length - 1];
      if (midnightMatch) {
        const mp = (midnightMatch.precipitation || {}) as {
          probability?: { percent?: number };
          qpf?: { quantity?: number };
          snowQpf?: { quantity?: number };
        };
        const mm = Math.max(Number(mp.qpf?.quantity ?? 0), Number(mp.snowQpf?.quantity ?? 0));
        rSlots.push({
          hourLabel: '00:00',
          mmPerHour: Number(mm.toFixed(2)),
          rainChance: Math.round(Number(mp.probability?.percent ?? 0)),
        });
        const tVal = Math.round(
          Number((midnightMatch.temperature as { degrees?: number } | undefined)?.degrees ?? tempC)
        );
        const fVal = Math.round(
          Number((midnightMatch.feelsLikeTemperature as { degrees?: number } | undefined)?.degrees ?? tVal)
        );
        tSlots.push({
          hourLabel: '00:00',
          tempC: tVal,
          feelsLikeC: fVal,
        });
      }
      dayRainSlots = rSlots;
      dayTempSlots = tSlots;
    }

    return {
      day,
      date,
      condition: mapped.condition,
      conditionLabel: mapped.label,
      lowC: Math.round(
        Number((d.minTemperature as { degrees?: number } | undefined)?.degrees ?? tempC - 3)
      ),
      highC: Math.round(
        Number((d.maxTemperature as { degrees?: number } | undefined)?.degrees ?? tempC + 3)
      ),
      rainChance,
      rainTotalMm,
      rainWindow: dayRainSlots
        ? computeRainWindow(dayRainSlots)
        : rainTotalMm > 0.2
        ? tr('Showers likely', 'Możliwe opady')
        : tr('Dry all day', 'Sucho cały dzień'),
      windKmh: Math.round(Math.max(dayWind, nightWind, windKmh)),
      dayRainSlots,
      dayTempSlots,
    };
  });

  const roadCondition = deriveRoadCondition(curRain1h, peak60m, tempC, gCond.condition);
  const { headline, subtext } = deriveRainHeadline(
    nowcast60m,
    baseCity.name,
    gCond.condition,
    visibilityKm
  );

  let localTimeLabel = baseCity.localTimeLabel;
  const tzId = (cur.timeZone as { id?: string } | undefined)?.id;
  if (typeof cur.currentTime === 'string') {
    try {
      const dt = new Date(cur.currentTime);
      if (!Number.isNaN(dt.getTime())) {
        localTimeLabel = dt.toLocaleTimeString('en-GB', {
          hour: '2-digit',
          minute: '2-digit',
          hour12: false,
          ...(tzId ? { timeZone: tzId } : {}),
        });
      }
    } catch {
      // keep fallback label
    }
  }

  return {
    ...baseCity,
    localTimeLabel,
    dataSource: 'google-weather',
    apiVersion: 'Google Maps Weather',
    lastUpdatedIso: new Date().toISOString(),
    current: {
      tempC,
      feelsLikeC,
      highC: daily[0]?.highC ?? tempC + 2,
      lowC: daily[0]?.lowC ?? tempC - 2,
      condition: gCond.condition,
      conditionLabel: gCond.label,
      humidity,
      dewPointC,
      windKmh,
      windGustKmh,
      windDirection: degToCompass(windDeg),
      windDeg,
      visibilityKm,
      pressureHpa,
      pressureTrend: (() => {
        const nextP = Number(
          (forecastHours[Math.min(3, Math.max(0, forecastHours.length - 1))]?.airPressure as
            | { meanSeaLevelMillibars?: number }
            | undefined)?.meanSeaLevelMillibars ?? pressureHpa
        );
        return derivePressureTrend(nextP, pressureHpa);
      })(),
      uvIndex,
      rainRateMmH: Number(Math.max(curRain1h, nowcast60m[0]?.mmPerHour ?? 0).toFixed(1)),
      rainSummaryHeadline: headline,
      rainSummarySubtext: subtext,
      roadCondition,
      wiperRecommendation: getWiperForRain(Math.max(curRain1h, peak60m * 0.65), gCond.condition),
      drivingAdvisory: deriveDrivingAdvisory(roadCondition, visibilityKm, windGustKmh, tempC, gCond.condition),
      isDay: typeof cur.isDaytime === 'boolean' ? cur.isDaytime : true,
    },
    nowcast60m,
    hourly: hourly.length > 0 ? hourly : baseCity.hourly,
    daily: daily.length > 0 ? daily : baseCity.daily,
    radarCells: buildRadarCellsFromRain(curRain1h, peak60m, windDeg, baseCity),
  };
}

// ---------------------------------------------------------------------------
// Public API Client Functions
// ---------------------------------------------------------------------------

export async function fetchProviderAvailability(): Promise<ProviderAvailability> {
  try {
    const res = await fetch('/api/providers', { headers: { Accept: 'application/json' } });
    if (!res.ok) throw new Error('no-backend');
    const contentType = res.headers.get('content-type') || '';
    if (!contentType.includes('application/json')) throw new Error('static-host');
    const data = (await res.json()) as {
      openMeteoConfigured?: boolean;
      rainViewerConfigured?: boolean;
      openWeatherConfigured?: boolean;
      googleWeatherConfigured?: boolean;
    };
    return {
      openMeteoConfigured: data.openMeteoConfigured ?? true,
      rainViewerConfigured: data.rainViewerConfigured ?? true,
      openWeatherConfigured: Boolean(data.openWeatherConfigured),
      googleWeatherConfigured: Boolean(data.googleWeatherConfigured),
      hasBackendProxy: true,
    };
  } catch {
    return {
      openMeteoConfigured: true,
      rainViewerConfigured: true,
      openWeatherConfigured: false,
      googleWeatherConfigured: false,
      hasBackendProxy: false,
    };
  }
}

async function fetchDirectOpenMeteo(lat: number, lng: number): Promise<Record<string, unknown>> {
  const url = new URL('https://api.open-meteo.com/v1/forecast');
  url.searchParams.set('latitude', lat.toFixed(4));
  url.searchParams.set('longitude', lng.toFixed(4));
  url.searchParams.set('timezone', 'auto');
  url.searchParams.set('forecast_days', '7');
  url.searchParams.set('past_hours', '12');
  url.searchParams.set(
    'current',
    'temperature_2m,apparent_temperature,relative_humidity_2m,dew_point_2m,precipitation,rain,weather_code,pressure_msl,wind_speed_10m,wind_direction_10m,wind_gusts_10m,visibility,uv_index,is_day'
  );
  url.searchParams.set('minutely_15', 'precipitation,weather_code');
  url.searchParams.set('forecast_minutely_15', '8');
  url.searchParams.set('hourly', OPEN_METEO_HOURLY_FIELDS);
  url.searchParams.set(
    'daily',
    'weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,precipitation_probability_max,wind_speed_10m_max,sunrise,sunset'
  );
  const res = await fetch(url.toString());
  if (!res.ok) throw new WeatherProviderError('UPSTREAM_ERROR', 'Open-Meteo request failed.');
  return (await res.json()) as Record<string, unknown>;
}

interface ImgwStationPayload {
  name: string;
  tempC: number | null;
  rain10MinMm: number | null;
  windMs: number | null;
  gustMs: number | null;
  windDirDeg: number | null;
  humidity: number | null;
}

function applyImgwStationOverlay(
  base: WeatherCityData,
  station?: ImgwStationPayload | null
): WeatherCityData {
  if (!station) {
    return {
      ...base,
      dataSource: 'imgw',
      apiVersion: 'IMGW-PIB (RainGRS)',
    };
  }
  const liveTemp = station.tempC !== null ? Math.round(station.tempC) : base.current.tempC;
  const liveRainMmH =
    station.rain10MinMm !== null
      ? Number(Math.max(0, station.rain10MinMm * 6).toFixed(1))
      : base.current.rainRateMmH;
  const liveWindKmh =
    station.windMs !== null ? Math.round(station.windMs * 3.6) : base.current.windKmh;
  const liveGustKmh =
    station.gustMs !== null
      ? Math.max(liveWindKmh, Math.round(station.gustMs * 3.6))
      : base.current.windGustKmh;
  const liveWindDir =
    station.windDirDeg !== null ? degToCompass(station.windDirDeg) : base.current.windDirection;
  const liveHumidity =
    station.humidity !== null ? Math.max(1, Math.min(100, Math.round(station.humidity))) : base.current.humidity;

  const isSnowy = liveTemp <= -1 || (liveTemp <= 0 && base.current.condition === 'snow');
  const isSleety =
    liveRainMmH >= 0.2 &&
    (base.current.condition === 'sleet' ||
      (liveTemp >= 0 && liveTemp <= 2 && base.current.condition === 'snow') ||
      (liveTemp >= 0 && liveTemp <= 1 && !isSnowy));
  const updatedCondition: WeatherCondition = isSleety
    ? 'sleet'
    : liveRainMmH >= 0.2 && isSnowy
    ? 'snow'
    : liveRainMmH >= 6.0
    ? 'heavy-rain'
    : liveRainMmH >= 1.2
    ? 'rain'
    : liveRainMmH >= 0.2
    ? 'drizzle'
    : base.current.condition;

  const peak60mBase = Math.max(...base.nowcast60m.map((p) => p.mmPerHour), 0);
  const derivedRoad: RoadCondition = deriveRoadCondition(
    liveRainMmH,
    peak60mBase,
    liveTemp,
    updatedCondition,
    0,
    liveHumidity,
    computeDewPointC(liveTemp, liveHumidity)
  );
  const updatedRoad: RoadCondition =
    derivedRoad === 'Dry' && base.current.roadCondition !== 'Dry'
      ? liveTemp <= 0
        ? 'Icy'
        : base.current.roadCondition
      : derivedRoad;
  const updatedWipers: WiperSpeed = getWiperForRain(Math.max(liveRainMmH, peak60mBase * 0.65), updatedCondition);

  const updatedNowcast =
    station.rain10MinMm !== null && base.nowcast60m.length > 0
      ? base.nowcast60m.map((pt, idx) =>
          idx === 0
            ? {
                ...pt,
                mmPerHour: liveRainMmH,
                probability: liveRainMmH >= 0.2 ? Math.max(pt.probability, 85) : pt.probability,
              }
            : pt
        )
      : base.nowcast60m;

  const { headline: updatedHeadline, subtext: updatedSubtext } = deriveRainHeadline(
    updatedNowcast,
    base.name,
    updatedCondition,
    base.current.visibilityKm
  );
  const updatedAdvisory = deriveDrivingAdvisory(
    updatedRoad,
    base.current.visibilityKm,
    liveGustKmh,
    liveTemp,
    updatedCondition
  );

  return {
    ...base,
    dataSource: 'imgw',
    apiVersion: `IMGW-PIB · ${station.name}`,
    current: {
      ...base.current,
      tempC: liveTemp,
      highC: Math.max(base.current.highC, liveTemp),
      lowC: Math.min(base.current.lowC, liveTemp),
      condition: updatedCondition,
      conditionLabel:
        updatedCondition === base.current.condition
          ? base.current.conditionLabel
          : translateCondition(updatedCondition),
      rainRateMmH: liveRainMmH,
      rainSummaryHeadline: updatedHeadline,
      rainSummarySubtext: updatedSubtext,
      roadCondition: updatedRoad,
      wiperRecommendation: updatedWipers,
      drivingAdvisory: updatedAdvisory,
      windKmh: liveWindKmh,
      windGustKmh: liveGustKmh,
      windDirection: liveWindDir,
      humidity: liveHumidity,
    },
    nowcast60m: updatedNowcast,
  };
}

/** Adds warnings and air quality; `warnings` is null when IMGW could not be asked. */
function finalizeCity(
  normalizedCity: WeatherCityData,
  warnings: ImgwWarning[] | null,
  airQuality: AirQualityInfo | null
): WeatherCityData {
  const imgwWarnings = warnings ?? [];
  const hasIcingWarning = imgwWarnings.some((w) => {
    const folded = `${w.event} ${w.description}`
      .toLowerCase()
      .replace(/ł/g, 'l')
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '');
    return folded.includes('oblodzen') || folded.includes('gololed') || folded.includes('marznac');
  });
  let adjustedRoad = normalizedCity.current.roadCondition;
  let adjustedAdvisory = normalizedCity.current.drivingAdvisory;
  if (hasIcingWarning && normalizedCity.current.tempC <= 3) {
    if (
      normalizedCity.current.tempC <= 0 &&
      (adjustedRoad === 'Dry' || adjustedRoad === 'Damp' || adjustedRoad === 'Wet')
    ) {
      adjustedRoad = 'Icy';
      adjustedAdvisory = tr(
        'Icing risk on damp roads (IMGW warning); watch for black ice on bridges and slow down.',
        'Ryzyko oblodzenia nawierzchni (ostrzeżenie IMGW); uwaga na gołoledź na mostach, zwolnij.'
      );
    } else if (adjustedRoad === 'Dry') {
      adjustedRoad = 'Damp';
      adjustedAdvisory = tr(
        'Possible freezing of damp road surfaces (IMGW); watch for slick bridges and overpasses.',
        'Możliwe zamarzanie wilgotnej nawierzchni (IMGW); uwaga na śliskość i mosty.'
      );
    } else if (adjustedRoad === 'Damp' || adjustedRoad === 'Wet') {
      adjustedAdvisory = tr(
        'Wet road near freezing with active IMGW icing warning; watch for slick bridges.',
        'Wilgotna nawierzchnia blisko 0°C przy ostrzeżeniu IMGW o oblodzeniu; zwolnij na mostach.'
      );
    }
  }
  return {
    ...normalizedCity,
    region: cleanRegionName(normalizedCity.region),
    current: {
      ...normalizedCity.current,
      roadCondition: adjustedRoad,
      drivingAdvisory: adjustedAdvisory,
    },
    imgwWarnings,
    imgwWarningsUnavailable: warnings === null,
    airQuality,
  };
}

export async function fetchLiveWeatherForCity(
  city: WeatherCityData,
  provider: WeatherProvider
): Promise<LiveWeatherFetchResult> {
  const { lat, lng } = city.coordinates;
  const lang = getApiLang();
  const proxyUrl = `/api/weather?provider=${encodeURIComponent(provider)}&lat=${encodeURIComponent(
    lat.toFixed(4)
  )}&lng=${encodeURIComponent(lng.toFixed(4))}&lang=${lang}`;

  try {
    const res = await fetch(proxyUrl, { headers: { Accept: 'application/json' } });
    const contentType = res.headers.get('content-type') || '';

    if (contentType.includes('application/json')) {
      const json = (await res.json()) as {
        error?: string;
        message?: string;
        apiVersion?: string;
        payload?: Record<string, unknown>;
        imgwStation?: ImgwStationPayload | null;
        imgwWarnings?: ImgwWarning[] | null;
        airQuality?: AirQualityInfo | null;
      };

      if (!res.ok) {
        throw new WeatherProviderError(
          json.error || 'UPSTREAM_ERROR',
          json.message || json.error || 'Weather provider request failed.'
        );
      }

      const imgwWarnings = Array.isArray(json.imgwWarnings) ? json.imgwWarnings : null;
      const airQuality = json.airQuality ?? null;

      const finalize = (normalized: WeatherCityData) => finalizeCity(normalized, imgwWarnings, airQuality);

      if (provider === 'open-meteo' && json.payload) {
        return {
          city: finalize(normalizeOpenMeteo(json.payload, city)),
          provider: 'open-meteo',
          apiVersion: 'Open-Meteo + RainViewer',
        };
      }

      if (provider === 'imgw' && json.payload) {
        const normalized = normalizeOpenMeteo(json.payload, city);
        return {
          city: finalize(applyImgwStationOverlay(normalized, json.imgwStation)),
          provider: 'imgw',
          apiVersion: 'IMGW-PIB (RainGRS)',
        };
      }

      if (provider === 'google-weather' && json.payload) {
        return {
          city: finalize(
            normalizeGoogleWeather(
              json.payload as {
                current?: Record<string, unknown>;
                hours?: Record<string, unknown>;
                days?: Record<string, unknown>;
              },
              city
            )
          ),
          provider: 'google-weather',
          apiVersion: 'Google Maps Weather',
        };
      }

      if (provider === 'openweathermap' && json.payload) {
        if (json.apiVersion === 'onecall-3.0') {
          return {
            city: finalize(normalizeOpenWeatherOneCall(json.payload, city)),
            provider: 'openweathermap',
            apiVersion: 'OpenWeatherMap One Call 3.0',
          };
        }
        return {
          city: finalize(
            normalizeOpenWeather25(
              json.payload as { current: Record<string, unknown>; forecast: Record<string, unknown> },
              city
            )
          ),
          provider: 'openweathermap',
          apiVersion: 'OpenWeatherMap 2.5',
        };
      }
    }
  } catch (err) {
    if (err instanceof WeatherProviderError) {
      throw err;
    }
    // Fall through to direct Open-Meteo if backend proxy isn't present (e.g. GitHub Pages static build)
  }

  if (provider === 'openweathermap') {
    throw new WeatherProviderError(
      'OPENWEATHER_API_KEY_MISSING',
      'OpenWeatherMap requires the backend proxy with OPENWEATHER_API_KEY configured.'
    );
  }

  if (provider === 'google-weather') {
    throw new WeatherProviderError(
      'GOOGLE_WEATHER_API_KEY_MISSING',
      'Google Maps Weather requires the backend proxy with GOOGLE_MAPS_API_KEY configured.'
    );
  }

  const [directPayload, directAq, directWarnings] = await Promise.all([
    fetchDirectOpenMeteo(lat, lng),
    fetchDirectOpenMeteoAirQuality(lat, lng).catch(() => null),
    fetchImgwWarningsDirect(lat, lng).catch(() => null),
  ]);
  const baseCity = normalizeOpenMeteo(directPayload, city);
  if (provider === 'imgw') {
    return {
      city: finalizeCity(applyImgwStationOverlay(baseCity, null), directWarnings, directAq),
      provider: 'imgw',
      apiVersion: 'IMGW-PIB (RainGRS)',
    };
  }
  return {
    city: finalizeCity(baseCity, directWarnings, directAq),
    provider: 'open-meteo',
    apiVersion: 'Open-Meteo + RainViewer',
  };
}

async function fetchDirectOpenMeteoAirQuality(lat: number, lng: number): Promise<AirQualityInfo | null> {
  const url = `https://air-quality-api.open-meteo.com/v1/air-quality?latitude=${lat.toFixed(
    4
  )}&longitude=${lng.toFixed(
    4
  )}&current=european_aqi,pm2_5,pm10,alder_pollen,birch_pollen,grass_pollen,mugwort_pollen,ragweed_pollen`;
  const res = await fetch(url, { headers: { Accept: 'application/json' } });
  if (!res.ok) return null;
  const data = (await res.json()) as {
    current?: Record<string, number | null | undefined>;
  };
  const cur = data.current;
  const rawEaqi = Number(cur?.european_aqi);
  if (!Number.isFinite(rawEaqi) || rawEaqi < 0) return null;
  const eaqi = Math.round(rawEaqi);
  const rawPm25 = Number(cur?.pm2_5);
  const rawPm10 = Number(cur?.pm10);
  const level: 0 | 1 | 2 | 3 | 4 | 5 =
    eaqi <= 20 ? 0 : eaqi <= 40 ? 1 : eaqi <= 60 ? 2 : eaqi <= 80 ? 3 : eaqi <= 100 ? 4 : 5;
  const labels: ReadonlyArray<{ pl: string; en: string }> = [
    { pl: 'Bardzo dobry', en: 'Very Good' },
    { pl: 'Dobry', en: 'Good' },
    { pl: 'Umiarkowany', en: 'Moderate' },
    { pl: 'Dostateczny', en: 'Fair' },
    { pl: 'Zły', en: 'Poor' },
    { pl: 'Bardzo zły', en: 'Very Poor' },
  ];

  const pollenSpecs = [
    { key: 'birch_pollen', pl: 'Brzoza', en: 'Birch', low: 5, mod: 20, high: 60, veryHigh: 150 },
    { key: 'grass_pollen', pl: 'Trawy', en: 'Grass', low: 2, mod: 8, high: 20, veryHigh: 50 },
    { key: 'alder_pollen', pl: 'Olcha', en: 'Alder', low: 5, mod: 20, high: 60, veryHigh: 150 },
    { key: 'mugwort_pollen', pl: 'Bylica', en: 'Mugwort', low: 2, mod: 8, high: 20, veryHigh: 50 },
    { key: 'ragweed_pollen', pl: 'Ambrozja', en: 'Ragweed', low: 2, mod: 8, high: 20, veryHigh: 50 },
  ];
  let anyPollen = false;
  let bestLvl: 0 | 1 | 2 | 3 | 4 = 0;
  let bestGrains = 0;
  let bestPl = '';
  let bestEn = '';
  if (cur) {
    for (const spec of pollenSpecs) {
      if (cur[spec.key] == null) continue;
      const val = Number(cur[spec.key]);
      if (!Number.isFinite(val) || val < 0) continue;
      anyPollen = true;
      const lvl: 0 | 1 | 2 | 3 | 4 =
        val >= spec.veryHigh ? 4 : val >= spec.high ? 3 : val >= spec.mod ? 2 : val >= spec.low ? 1 : 0;
      const rounded = Math.round(val);
      if (lvl > bestLvl || (lvl === bestLvl && rounded > bestGrains)) {
        bestLvl = lvl;
        bestGrains = rounded;
        bestPl = spec.pl;
        bestEn = spec.en;
      }
    }
  }
  const pollenLabels: Record<0 | 1 | 2 | 3 | 4, { pl: string; en: string }> = {
    0: { pl: 'Brak', en: 'None' },
    1: { pl: 'Niskie', en: 'Low' },
    2: { pl: 'Umiarkowane', en: 'Moderate' },
    3: { pl: 'Wysokie', en: 'High' },
    4: { pl: 'Bardzo wysokie', en: 'Very High' },
  };

  return {
    level,
    labelPl: labels[level].pl,
    labelEn: labels[level].en,
    eaqi,
    pm25: Number.isFinite(rawPm25) && rawPm25 >= 0 ? Math.round(rawPm25 * 10) / 10 : null,
    pm10: Number.isFinite(rawPm10) && rawPm10 >= 0 ? Math.round(rawPm10 * 10) / 10 : null,
    source: 'Open-Meteo',
    ...(anyPollen
      ? {
          pollenLevel: bestLvl,
          pollenLabelPl: pollenLabels[bestLvl].pl,
          pollenLabelEn: pollenLabels[bestLvl].en,
          dominantPollenPl: bestLvl > 0 ? bestPl : '',
          dominantPollenEn: bestLvl > 0 ? bestEn : '',
          dominantPollenGrains: bestGrains,
        }
      : {}),
  };
}

let cachedImgwManifest: ImgwRadarManifest | null = null;

export async function fetchImgwRadarManifest(): Promise<ImgwRadarManifest | null> {
  if (cachedImgwManifest && Date.now() - cachedImgwManifest.fetchedAt < 180_000) {
    return cachedImgwManifest;
  }
  try {
    const res = await fetch('/api/radar/imgw', { headers: { Accept: 'application/json' } });
    if (res.ok && (res.headers.get('content-type') || '').includes('application/json')) {
      const data = (await res.json()) as ImgwRadarManifest;
      if (Array.isArray(data.incaFrames) || Array.isArray(data.grsFrames)) {
        cachedImgwManifest = {
          incaFrames: Array.isArray(data.incaFrames) ? data.incaFrames : [],
          grsFrames: Array.isArray(data.grsFrames) ? data.grsFrames : [],
          fetchedAt: Date.now(),
        };
        return cachedImgwManifest;
      }
    }
  } catch {
    // fallback directly to IMGW tilesources TMS XML (CORS *)
  }

  try {
    const res = await fetch('https://tilesources-a.imgw.pl/vector/tms.xml');
    if (res.ok) {
      const xml = await res.text();
      const re = /title="(inca-prec-0-sfc-(\d{4})(\d{2})(\d{2})T(\d{2})(\d{2})(\d{2})Z)"/g;
      const now = Date.now();
      const all: Array<{ time: number; layer: string; isNowcast: boolean }> = [];
      let m: RegExpExecArray | null;
      while ((m = re.exec(xml)) !== null) {
        const tsMs = Date.UTC(
          Number(m[2]),
          Number(m[3]) - 1,
          Number(m[4]),
          Number(m[5]),
          Number(m[6]),
          Number(m[7])
        );
        all.push({ time: Math.floor(tsMs / 1000), layer: m[1], isNowcast: tsMs > now });
      }
      all.sort((a, b) => a.time - b.time);
      const minW = Math.floor((now - 45 * 60_000) / 1000);
      const maxW = Math.floor((now + 110 * 60_000) / 1000);
      const windowed = all.filter((f) => f.time >= minW && f.time <= maxW);
      cachedImgwManifest = {
        incaFrames: windowed.length > 0 ? windowed : all.slice(-12),
        grsFrames: [],
        fetchedAt: now,
      };
      return cachedImgwManifest;
    }
  } catch {
    // ignore
  }
  return null;
}

// Cached RainViewer manifest (valid 3 minutes)
let cachedManifest: RainViewerManifest | null = null;

export async function fetchRainViewerManifest(): Promise<RainViewerManifest | null> {
  if (cachedManifest && Date.now() - cachedManifest.fetchedAt < 180_000) {
    return cachedManifest;
  }

  const parseManifest = (data: Record<string, unknown>): RainViewerManifest | null => {
    const host = typeof data.host === 'string' ? data.host : '';
    if (!/^https:\/\/tilecache\.rainviewer\.com$/.test(host)) {
      return null;
    }
    const radar = (data.radar || {}) as {
      past?: Array<{ time: number; path: string }>;
      nowcast?: Array<{ time: number; path: string }>;
    };
    const safePath = /^\/v2\/radar\/[a-zA-Z0-9/_-]+$/;
    const past = (radar.past || [])
      .filter((f) => typeof f.time === 'number' && typeof f.path === 'string' && safePath.test(f.path))
      .slice(-6)
      .map((f) => ({ time: f.time, path: f.path, isNowcast: false }));
    const nowcast = (radar.nowcast || [])
      .filter((f) => typeof f.time === 'number' && typeof f.path === 'string' && safePath.test(f.path))
      .slice(0, 4)
      .map((f) => ({ time: f.time, path: f.path, isNowcast: true }));
    const frames = [...past, ...nowcast];
    if (frames.length === 0) return null;
    return { host, frames, fetchedAt: Date.now() };
  };

  try {
    const res = await fetch('/api/radar/rainviewer', { headers: { Accept: 'application/json' } });
    if (res.ok && (res.headers.get('content-type') || '').includes('application/json')) {
      const parsed = parseManifest((await res.json()) as Record<string, unknown>);
      if (parsed) {
        cachedManifest = parsed;
        return parsed;
      }
    }
  } catch {
    // fallback to direct RainViewer public JSON
  }

  try {
    const res = await fetch('https://api.rainviewer.com/public/weather-maps.json');
    if (res.ok) {
      const parsed = parseManifest((await res.json()) as Record<string, unknown>);
      if (parsed) {
        cachedManifest = parsed;
        return parsed;
      }
    }
  } catch {
    // offline
  }

  return cachedManifest;
}

export async function searchPlaces(
  query: string,
  provider: WeatherProvider
): Promise<GeocodedPlace[]> {
  const clean = query.trim();
  if (clean.length < 2) return [];

  const lang = getApiLang();
  try {
    const res = await fetch(
      `/api/geocode?q=${encodeURIComponent(clean)}&provider=${encodeURIComponent(provider)}&lang=${lang}`,
      { headers: { Accept: 'application/json' } }
    );
    if (res.ok && (res.headers.get('content-type') || '').includes('application/json')) {
      const json = (await res.json()) as { results?: GeocodedPlace[] };
      if (json.results && json.results.length > 0) {
        return json.results;
      }
    }
  } catch {
    // fall through to direct Open-Meteo geocoding
  }

  try {
    const url = new URL('https://geocoding-api.open-meteo.com/v1/search');
    url.searchParams.set('name', clean);
    url.searchParams.set('count', '6');
    url.searchParams.set('language', lang);
    url.searchParams.set('format', 'json');
    const res = await fetch(url.toString());
    if (res.ok) {
      const json = (await res.json()) as {
        results?: Array<{
          name: string;
          admin1?: string;
          country?: string;
          latitude: number;
          longitude: number;
        }>;
      };
      if (json.results && json.results.length > 0) {
        return json.results.map((item) => ({
          name: item.name,
          region: item.admin1 || item.country || tr('Metro Area', 'Okolica'),
          country: item.country || '',
          lat: item.latitude,
          lng: item.longitude,
          placeType: tr('City', 'Miasto'),
        }));
      }
    }
  } catch {
    // offline
  }

  return [];
}

export async function geocodeCity(
  query: string,
  provider: WeatherProvider
): Promise<GeocodedPlace | null> {
  const results = await searchPlaces(query, provider);
  return results[0] ?? null;
}

export async function reverseGeocodeCoords(
  lat: number,
  lng: number,
  provider: WeatherProvider
): Promise<GeocodedPlace> {
  const lang = getApiLang();
  try {
    const res = await fetch(
      `/api/reverse-geocode?lat=${encodeURIComponent(lat.toFixed(5))}&lng=${encodeURIComponent(
        lng.toFixed(5)
      )}&provider=${encodeURIComponent(provider)}&lang=${lang}`,
      { headers: { Accept: 'application/json' } }
    );
    if (res.ok && (res.headers.get('content-type') || '').includes('application/json')) {
      const json = (await res.json()) as { place?: GeocodedPlace };
      if (json.place && json.place.name) {
        return json.place;
      }
    }
  } catch {
    // fall through to browser-safe BigDataCloud reverse geocoding
  }

  try {
    const url = new URL('https://api.bigdatacloud.net/data/reverse-geocode-client');
    url.searchParams.set('latitude', lat.toFixed(5));
    url.searchParams.set('longitude', lng.toFixed(5));
    url.searchParams.set('localityLanguage', lang);
    const res = await fetch(url.toString());
    if (res.ok) {
      const data = (await res.json()) as {
        city?: string;
        locality?: string;
        principalSubdivision?: string;
        countryName?: string;
      };
      const name = data.city || data.locality || tr('Current Location', 'Bieżąca lokalizacja');
      return {
        name,
        region: data.principalSubdivision || data.countryName || tr('GPS Location', 'Lokalizacja GPS'),
        country: data.countryName || '',
        lat,
        lng,
        placeType: tr('Current Location', 'Bieżąca lokalizacja'),
      };
    }
  } catch {
    // offline
  }

  return {
    name: tr('Current Location', 'Bieżąca lokalizacja'),
    region: `${lat.toFixed(2)}°, ${lng.toFixed(2)}°`,
    country: '',
    lat,
    lng,
    placeType: tr('Current Location', 'Bieżąca lokalizacja'),
  };
}

/** Converts (lat, lng, zoom) into fractional Web Mercator Slippy Map tile coordinates */
export function latLngToTile(lat: number, lng: number, zoom: number): { tx: number; ty: number } {
  const n = Math.pow(2, zoom);
  const latRad = (lat * Math.PI) / 180;
  const tx = ((lng + 180) / 360) * n;
  const ty = ((1 - Math.log(Math.tan(latRad) + 1 / Math.cos(latRad)) / Math.PI) / 2) * n;
  return { tx, ty };
}
