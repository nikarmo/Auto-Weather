import type { RoadCondition, WeatherCityData, WeatherCondition } from '../types/weather';
import { tr } from '../i18n/translations';

export interface RouteStopSummary {
  stageLabel: string;
  etaLabel: string;
  placeName: string;
  tempC: number;
  condition: WeatherCondition;
  conditionLabel: string;
  rainChance: number;
  rainMmH: number;
  windKmh: number;
  roadCondition: RoadCondition;
  imgwLevel: number;
}

export interface RouteWeatherSummary {
  origin: WeatherCityData;
  destination: WeatherCityData;
  distanceKm: number;
  etaMinutes: number;
  bearingDeg: number;
  stops: [RouteStopSummary, RouteStopSummary, RouteStopSummary];
  summaryText: string;
  worstRoad: RoadCondition;
}

export function computeDistanceKm(
  lat1: number,
  lng1: number,
  lat2: number,
  lng2: number
): number {
  const toRad = (deg: number) => (deg * Math.PI) / 180;
  const r = 6371;
  const dLat = toRad(lat2 - lat1);
  const dLng = toRad(lng2 - lng1);
  const a =
    Math.sin(dLat / 2) * Math.sin(dLat / 2) +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
  const c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
  return Math.max(5, Math.round(r * c * 1.18)); // road factor ~1.18x straight-line
}

export function computeBearingDeg(
  lat1: number,
  lng1: number,
  lat2: number,
  lng2: number
): number {
  const toRad = (deg: number) => (deg * Math.PI) / 180;
  const y = Math.sin(toRad(lng2 - lng1)) * Math.cos(toRad(lat2));
  const x =
    Math.cos(toRad(lat1)) * Math.sin(toRad(lat2)) -
    Math.sin(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.cos(toRad(lng2 - lng1));
  return ((Math.atan2(y, x) * 180) / Math.PI + 360) % 360;
}

export function bearingToCompass(deg: number): string {
  const dirs = ['N', 'NE', 'E', 'SE', 'S', 'SW', 'W', 'NW'] as const;
  return dirs[Math.round((((deg % 360) + 360) % 360) / 45) % 8];
}

export function formatUpdatedAgo(lastUpdatedIso?: string): string {
  if (!lastUpdatedIso) return tr('Updated just now', 'Zaktualizowano przed chwilą');
  const ts = Date.parse(lastUpdatedIso);
  if (Number.isNaN(ts)) return tr('Updated just now', 'Zaktualizowano przed chwilą');
  const diffMin = Math.max(0, Math.round((Date.now() - ts) / 60000));
  if (diffMin <= 1) return tr('Updated just now', 'Zaktualizowano przed chwilą');
  if (diffMin < 60) return tr(`Updated ${diffMin}m ago`, `Zaktualizowano ${diffMin} min temu`);
  const hours = Math.round(diffMin / 60);
  return tr(`Updated ${hours}h ago`, `Zaktualizowano ${hours} godz. temu`);
}

function roadSeverity(road: RoadCondition): number {
  switch (road) {
    case 'Icy':
      return 6;
    case 'Snowy':
      return 5;
    case 'Slushy':
      return 4;
    case 'Standing Water':
      return 3;
    case 'Wet':
      return 2;
    case 'Damp':
      return 1;
    default:
      return 0;
  }
}

function formatEtaLabel(minutesFromNow: number): string {
  if (minutesFromNow <= 5) return tr('Now', 'Teraz');
  const d = new Date(Date.now() + minutesFromNow * 60_000);
  const hh = String(d.getHours()).padStart(2, '0');
  const mm = String(d.getMinutes()).padStart(2, '0');
  const hPart = Math.floor(minutesFromNow / 60);
  const mPart = minutesFromNow % 60;
  const dur = hPart > 0 ? `+${hPart}h ${mPart}m` : `+${mPart}m`;
  return `${hh}:${mm} (${dur})`;
}

export function buildRouteWeatherSummary(
  origin: WeatherCityData,
  destination: WeatherCityData
): RouteWeatherSummary {
  const distanceKm = computeDistanceKm(
    origin.coordinates.lat,
    origin.coordinates.lng,
    destination.coordinates.lat,
    destination.coordinates.lng
  );
  const etaMinutes = Math.max(15, Math.round((distanceKm / 85) * 60));
  const halfEta = Math.round(etaMinutes / 2);
  const bearingDeg = computeBearingDeg(
    origin.coordinates.lat,
    origin.coordinates.lng,
    destination.coordinates.lat,
    destination.coordinates.lng
  );

  const originImgw = Math.max(0, ...(origin.imgwWarnings ?? []).map((w) => w.level));
  const destImgw = Math.max(0, ...(destination.imgwWarnings ?? []).map((w) => w.level));

  const destSlotIdx = Math.min(
    Math.max(0, destination.hourly.length - 1),
    Math.max(0, Math.round(etaMinutes / 60))
  );
  const destHourly = destination.hourly[destSlotIdx];
  const originHourly = origin.hourly[0];

  const startStop: RouteStopSummary = {
    stageLabel: tr('Start', 'Start'),
    etaLabel: tr('Now', 'Teraz'),
    placeName: origin.name,
    tempC: origin.current.tempC,
    condition: origin.current.condition,
    conditionLabel: origin.current.conditionLabel,
    rainChance: originHourly?.rainChance ?? (origin.current.rainRateMmH > 0 ? 60 : 10),
    rainMmH: origin.current.rainRateMmH,
    windKmh: origin.current.windKmh,
    roadCondition: origin.current.roadCondition,
    imgwLevel: originImgw,
  };

  const midTemp = Math.round(((origin.current.tempC + (destHourly?.tempC ?? destination.current.tempC)) / 2) * 10) / 10;
  const midRainMm = Number(
    (((origin.current.rainRateMmH + (destHourly?.rainMm ?? destination.current.rainRateMmH)) / 2)).toFixed(1)
  );
  const midRainChance = Math.round(
    ((startStop.rainChance + (destHourly?.rainChance ?? 20)) / 2)
  );
  const midWind = Math.round((origin.current.windKmh + destination.current.windKmh) / 2);
  const midRoad =
    roadSeverity(origin.current.roadCondition) >= roadSeverity(destination.current.roadCondition)
      ? origin.current.roadCondition
      : destination.current.roadCondition;
  const midCondition: WeatherCondition =
    midRainMm >= 2.5
      ? 'heavy-rain'
      : midRainMm >= 0.3
      ? 'rain'
      : origin.current.condition === destination.current.condition
      ? origin.current.condition
      : 'partly-cloudy';

  const midStop: RouteStopSummary = {
    stageLabel: tr('Midpoint', 'Połowa trasy'),
    etaLabel: formatEtaLabel(halfEta),
    placeName: tr('Corridor Midpoint', 'Punkt pośredni'),
    tempC: midTemp,
    condition: midCondition,
    conditionLabel: midRainMm >= 0.3 ? 'Rain' : origin.current.conditionLabel,
    rainChance: midRainChance,
    rainMmH: midRainMm,
    windKmh: midWind,
    roadCondition: midRoad,
    imgwLevel: Math.max(originImgw, destImgw),
  };

  const destStop: RouteStopSummary = {
    stageLabel: tr('Arrival', 'Cel'),
    etaLabel: formatEtaLabel(etaMinutes),
    placeName: destination.name,
    tempC: destHourly?.tempC ?? destination.current.tempC,
    condition: destHourly?.condition ?? destination.current.condition,
    conditionLabel: destination.current.conditionLabel,
    rainChance: destHourly?.rainChance ?? (destination.current.rainRateMmH > 0 ? 60 : 15),
    rainMmH: destHourly?.rainMm ?? destination.current.rainRateMmH,
    windKmh: destHourly?.windKmh ?? destination.current.windKmh,
    roadCondition: destination.current.roadCondition,
    imgwLevel: destImgw,
  };

  const stops: [RouteStopSummary, RouteStopSummary, RouteStopSummary] = [startStop, midStop, destStop];
  const worstRoad = stops.reduce(
    (worst, s) => (roadSeverity(s.roadCondition) > roadSeverity(worst) ? s.roadCondition : worst),
    'Dry' as RoadCondition
  );
  const peakRain = Math.max(startStop.rainMmH, midStop.rainMmH, destStop.rainMmH);
  const maxImgw = Math.max(startStop.imgwLevel, midStop.imgwLevel, destStop.imgwLevel);

  const summaryText =
    maxImgw >= 2
      ? tr(
          `IMGW ${maxImgw}° alert along the ${origin.name} → ${destination.name} corridor. Plan extra time.`,
          `Ostrzeżenie IMGW ${maxImgw}° na trasie ${origin.name} → ${destination.name}. Zaplanuj więcej czasu.`
        )
      : worstRoad === 'Icy' || worstRoad === 'Snowy'
      ? tr(
          `Winter road risk (${worstRoad}) between ${origin.name} and ${destination.name}. Watch bridges & dips.`,
          `Zimowe warunki na trasie ${origin.name} → ${destination.name}. Uwaga na mosty i obniżenia.`
        )
      : peakRain >= 0.4
      ? tr(
          `Rain up to ${peakRain.toFixed(1)} mm/h expected along the route (${distanceKm} km).`,
          `Opady do ${peakRain.toFixed(1)} mm/h na trasie (${distanceKm} km).`
        )
      : tr(
          `Mostly dry driving corridor from ${origin.name} to ${destination.name} (${distanceKm} km).`,
          `Przeważnie sucha trasa z ${origin.name} do ${destination.name} (${distanceKm} km).`
        );

  return {
    origin,
    destination,
    distanceKm,
    etaMinutes,
    bearingDeg,
    stops,
    summaryText,
    worstRoad,
  };
}
