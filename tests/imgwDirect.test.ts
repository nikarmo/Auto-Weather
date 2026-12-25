import assert from 'node:assert/strict';
import fs from 'node:fs';
import { test } from 'node:test';
import { createCustomCityData } from '../src/data/weatherData.ts';
import { fetchLiveWeatherForCity } from '../src/services/weatherApi.ts';

const snow = {
  id: 'Sk1',
  nazwa_zdarzenia: 'Intensywne opady śniegu',
  stopien: '2',
  prawdopodobienstwo: '80',
  obowiazuje_od: '2020-01-01 09:00:00',
  obowiazuje_do: '2099-12-25 14:00:00',
  tresc: 'Prognozowane są opady śniegu.',
  teryt: ['2403', '2402'],
};

let imgwUp = false;
let imgwCalls = 0;

globalThis.fetch = (async (input: RequestInfo | URL) => {
  const url = String(input instanceof Request ? input.url : input);
  if (url.startsWith('https://api.open-meteo.com/')) {
    return Response.json({ current: { time: '2026-12-25T12:00', temperature_2m: 1, weather_code: 73 }, hourly: {}, daily: {} });
  }
  if (url.startsWith('https://danepubliczne.imgw.pl/')) {
    imgwCalls++;
    return imgwUp ? Response.json([snow]) : new Response('busy', { status: 503 });
  }
  if (url.endsWith('/poland_counties.txt')) return new Response(fs.readFileSync(new URL(url), 'utf8'));
  return new Response('not found', { status: 404 });
}) as typeof fetch;

const load = async (lat: number, lng: number) =>
  (await fetchLiveWeatherForCity(createCustomCityData('Here', '', '', { lat, lng }), 'open-meteo')).city;

test('without a backend, warnings come straight from IMGW for the right county', async () => {
  const failed = await load(49.7497, 18.6322); // Cieszyn
  assert.equal(failed.imgwWarningsUnavailable, true);
  assert.equal(failed.current.tempC, 1); // the forecast still works

  imgwUp = true;
  imgwCalls = 0;
  const [cieszyn] = await Promise.all([load(49.7497, 18.6322), load(49.7497, 18.6322)]);
  assert.equal(imgwCalls, 1); // simultaneous refreshes share one request
  assert.deepEqual(cieszyn.imgwWarnings?.map((w) => [w.event, w.level]), [['Intensywne opady śniegu', 2]]);
  assert.equal(cieszyn.imgwWarningsUnavailable, false);

  const warsaw = await load(52.2297, 21.0122);
  assert.deepEqual([warsaw.imgwWarnings, warsaw.imgwWarningsUnavailable], [[], false]);

  const before = imgwCalls;
  const seattle = await load(47.6, -122.3);
  assert.deepEqual([seattle.imgwWarnings, seattle.imgwWarningsUnavailable, imgwCalls], [[], false, before]);
});
