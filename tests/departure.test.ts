import assert from 'node:assert/strict';
import { test } from 'node:test';
import { createCustomCityData } from '../src/data/weatherData.ts';
import type { HourlyForecastItem, WeatherCityData } from '../src/types/weather.ts';
import { planDeparture } from '../src/utils/departure.ts';

type Hour = Partial<HourlyForecastItem>;
const good: Hour = { tempC: 15, condition: 'cloudy', rainMm: 0, gustKmh: 20, visibilityKm: 15, roadWet: false };

function city(hours: Hour[], current: Partial<WeatherCityData['current']> = {}, firstHour = 8): WeatherCityData {
  const base = createCustomCityData('Here', '', '', { lat: 50, lng: 19 });
  const hourly = hours.map((h, i) => ({
    ...good,
    rainChance: 0,
    windKmh: 10,
    ...h,
    time: i === 0 ? 'Now' : `${String((firstHour + i) % 24).padStart(2, '0')}:00`,
  })) as HourlyForecastItem[];
  return {
    ...base,
    lastUpdatedIso: new Date().toISOString(),
    hourly,
    current: {
      ...base.current,
      tempC: hourly[0].tempC,
      condition: hourly[0].condition,
      rainRateMmH: hourly[0].rainMm,
      windGustKmh: hourly[0].gustKmh ?? 0,
      visibilityKm: hourly[0].visibilityKm ?? 15,
      roadCondition: hourly[0].roadWet ? 'Damp' : 'Dry',
      ...current,
    },
  };
}
const twelve = (bad: Record<number, Hour> = {}) => Array.from({ length: 12 }, (_, i) => ({ ...good, ...bad[i] }));
const plan = (c: WeatherCityData) => planDeparture(c, 'metric');
const levels = (c: WeatherCityData) => plan(c)?.hours.map((h) => h.level).join('');

test('a good day, an icy morning and an afternoon storm each get the right advice', () => {
  assert.match(plan(city(twelve()))?.headline ?? '', /any time/);

  const ice = { tempC: -1, roadWet: true };
  const icy = city(twelve({ 0: ice, 1: ice }));
  assert.equal(levels(icy), '220000000000');
  assert.match(plan(icy)?.headline ?? '', /after 10:00/);

  const stormy = city(twelve({ 3: { rainMm: 1.2 }, 4: { condition: 'thunderstorm', rainMm: 9 } }));
  assert.equal(levels(stormy), '000120000000');
  assert.match(plan(stormy)?.headline ?? '', /now, before 11:00/);
  assert.match(plan(stormy)?.reason ?? '', /Worst from 12:00/);
});

test('limits for rain, visibility, wind and ice', () => {
  const at = (h: Hour) => plan(city(twelve({ 5: h })))?.hours[5].level;
  assert.deepEqual([0.4, 0.5, 6.4, 6.5].map((rainMm) => at({ rainMm })), [0, 1, 1, 2]);
  assert.deepEqual([4, 3.9, 1, 0.9].map((visibilityKm) => at({ visibilityKm })), [0, 1, 1, 2]);
  assert.deepEqual([49, 50, 69, 70].map((gustKmh) => at({ gustKmh })), [0, 1, 1, 2]);
  assert.deepEqual([3, 2, 1, 0].map((tempC) => at({ tempC, roadWet: true })), [0, 1, 1, 2]);
  assert.equal(at({ tempC: -8, roadWet: false }), 0); // cold but dry
});

test('days without a good hour name the least risky time or advise waiting', () => {
  const windy = { gustKmh: 80 };
  const all = (h: Hour) => Object.fromEntries(Array.from({ length: 12 }, (_, i) => [i, h]));
  assert.match(plan(city(twelve(all(windy))))?.headline ?? '', /Put the trip off/);
  const better = city(twelve({ ...all(windy), 4: { gustKmh: 60 }, 5: { gustKmh: 60 } }));
  assert.match(plan(better)?.headline ?? '', /12:00–14:00/);
  assert.match(plan(city(twelve(all({ gustKmh: 60 }))))?.headline ?? '', /take care/);
});

test('a single good hour now does not hide a longer good stretch later', () => {
  const p = plan(city(twelve({ 1: { rainMm: 3 }, 2: { rainMm: 3 } })));
  assert.match(p?.headline ?? '', /after 11:00/);
  assert.match(p?.reason ?? '', /only until 09:00/);
});

test('the current hour follows the measured road state, and hours run past midnight', () => {
  const c = city(twelve({ 0: { tempC: 1 } }), { roadCondition: 'Icy' }, 20);
  assert.equal(plan(c)?.hours[0].level, 2);
  assert.deepEqual(plan(c)?.hours.slice(3, 6).map((h) => h.time), ['23:00', '00:00', '01:00']);
});

test('no advice from old, missing or three-hourly forecasts', () => {
  const c = city(twelve());
  assert.equal(plan({ ...c, lastUpdatedIso: new Date(Date.now() - 2 * 3_600_000).toISOString() }), null);
  assert.equal(plan({ ...c, lastUpdatedIso: undefined }), null);
  assert.equal(plan({ ...c, hourly: c.hourly.slice(0, 4) }), null);
  const threeHourly = c.hourly.map((h, i) => (i ? { ...h, time: `${String((8 + i * 3) % 24).padStart(2, '0')}:00` } : h));
  assert.equal(plan({ ...c, hourly: threeHourly }), null);
});
