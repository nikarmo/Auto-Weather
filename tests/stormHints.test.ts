import assert from 'node:assert/strict';
import { test } from 'node:test';
import { createCustomCityData } from '../src/data/weatherData.ts';
import { fetchLiveWeatherForCity } from '../src/services/weatherApi.ts';
import { computeStormHailAdvice } from '../src/utils/driverInsights.ts';

const HOURS = 48;
const pad = (n: number) => String(n).padStart(2, '0');
const hourIso = (i: number) => `2026-07-${pad(10 + Math.floor(i / 24))}T${pad(i % 24)}:00`;

/** Answers like Open-Meteo: only the hourly fields named in the request come back. */
function openMeteoReply(requestUrl: URL, cape: number) {
  const values: Record<string, number> = {
    temperature_2m: 27,
    apparent_temperature: 29,
    relative_humidity_2m: 60,
    dew_point_2m: 18,
    pressure_msl: 1008,
    precipitation_probability: 60,
    weather_code: 3,
    wind_speed_10m: 10,
    visibility: 20000,
    is_day: 1,
    cape,
  };
  const fields = (requestUrl.searchParams.get('hourly') ?? '').split(',');
  return {
    utc_offset_seconds: 7200,
    current: { time: '2026-07-10T14:00', ...values, precipitation: 0, rain: 0, wind_gusts_10m: 15 },
    hourly: {
      time: Array.from({ length: HOURS }, (_, i) => hourIso(i)),
      ...Object.fromEntries(fields.map((f) => [f, Array(HOURS).fill(values[f] ?? 0)])),
    },
    daily: { time: ['2026-07-10', '2026-07-11'] },
  };
}

async function adviceWithoutBackend(cape: number) {
  const realFetch = globalThis.fetch;
  globalThis.fetch = (async (input: RequestInfo | URL) => {
    const raw = String(input instanceof Request ? input.url : input);
    if (raw.startsWith('https://api.open-meteo.com/')) {
      return Response.json(openMeteoReply(new URL(raw), cape));
    }
    return new Response('<!doctype html>', { status: 404, headers: { 'content-type': 'text/html' } });
  }) as typeof fetch;
  try {
    const city = createCustomCityData('Radom', '', '', { lat: 51.4, lng: 21.15 });
    const result = await fetchLiveWeatherForCity(city, 'open-meteo');
    return computeStormHailAdvice(result.city);
  } finally {
    globalThis.fetch = realFetch;
  }
}

test('without a backend, storm energy still leads to storm and hail hints', async () => {
  assert.equal((await adviceWithoutBackend(2000))?.level, 2);
  assert.equal((await adviceWithoutBackend(900))?.level, 1);
  assert.equal(await adviceWithoutBackend(100), null);
});
