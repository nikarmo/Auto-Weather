import type { WeatherCityData } from '../types/weather';
import { hasLiveData } from './liveData.ts';

export const GPS_INTERVAL_OPTIONS = [0, 5, 10, 15, 30] as const;
export const DEFAULT_GPS_INTERVAL_MIN = 10;
const SAME_PLACE_KM = 3;

/**
 * Reads the saved GPS refresh interval. The v1 key cannot be trusted when it says 0: a bug stored
 * "off" for everyone who had never chosen an interval, so that value falls back to the default.
 */
export function resolveGpsIntervalMin(v2: string | null, v1: string | null): number {
  const parse = (raw: string | null): number | null => {
    if (raw === null || raw.trim() === '') return null;
    const n = Number(raw);
    return (GPS_INTERVAL_OPTIONS as readonly number[]).includes(n) ? n : null;
  };
  return parse(v2) ?? (parse(v1) || DEFAULT_GPS_INTERVAL_MIN);
}

function distanceKm(a: { lat: number; lng: number }, b: { lat: number; lng: number }): number {
  const rad = Math.PI / 180;
  const x = (b.lng - a.lng) * rad * Math.cos(((a.lat + b.lat) / 2) * rad);
  const y = (b.lat - a.lat) * rad;
  return Math.hypot(x, y) * 6371;
}

/**
 * Keeps the previous live forecast while a new one loads if the device has barely moved, so a
 * failed refresh does not discard real data.
 */
export function mergeGpsCity(
  previous: WeatherCityData | undefined,
  next: WeatherCityData
): WeatherCityData {
  if (
    !previous ||
    !hasLiveData(previous) ||
    distanceKm(previous.coordinates, next.coordinates) >= SAME_PLACE_KM
  ) {
    return next;
  }
  return {
    ...previous,
    id: next.id,
    name: next.name,
    region: next.region,
    country: next.country,
    routeCorridor: next.routeCorridor,
    coordinates: next.coordinates,
    isCurrentLocation: true,
  };
}
