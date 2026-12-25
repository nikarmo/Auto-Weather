/**
 * Hourly fields requested from Open-Meteo. Shared by the server proxy and the direct browser
 * request (GitHub Pages), so neither can miss a field that the forecast mapping reads.
 */
export const OPEN_METEO_HOURLY_FIELDS = [
  'temperature_2m',
  'apparent_temperature',
  'relative_humidity_2m',
  'dew_point_2m',
  'pressure_msl',
  'precipitation_probability',
  'precipitation',
  'weather_code',
  'wind_speed_10m',
  'wind_gusts_10m',
  'visibility',
  'is_day',
  'cape',
].join(',');
