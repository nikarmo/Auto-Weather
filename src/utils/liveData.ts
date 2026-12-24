import type { WeatherCityData } from '../types/weather';

/**
 * True once a city holds weather from a real provider. Built-in and newly added places start out
 * with placeholder numbers, which must never be presented as a forecast.
 */
export function hasLiveData(city: Pick<WeatherCityData, 'lastUpdatedIso'>): boolean {
  return Boolean(city.lastUpdatedIso) && !Number.isNaN(Date.parse(city.lastUpdatedIso!));
}
