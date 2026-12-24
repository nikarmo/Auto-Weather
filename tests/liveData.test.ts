import assert from 'node:assert/strict';
import { test } from 'node:test';
import { INITIAL_CITIES, createCustomCityData } from '../src/data/weatherData.ts';
import { mergeGpsCity, resolveGpsIntervalMin } from '../src/utils/gpsRefresh.ts';
import { hasLiveData } from '../src/utils/liveData.ts';
import { formatUpdatedAgo } from '../src/utils/weatherFormatters.ts';

test('built-in and newly added places do not count as live data', () => {
  for (const city of INITIAL_CITIES) assert.equal(hasLiveData(city), false, city.id);
  assert.equal(hasLiveData(createCustomCityData('Radom')), false);
  assert.equal(hasLiveData({ lastUpdatedIso: 'garbage' }), false);
  assert.equal(hasLiveData({ lastUpdatedIso: new Date().toISOString() }), true);
});

test('data that was never fetched is not described as just updated', () => {
  assert.doesNotMatch(formatUpdatedAgo(undefined), /just now|przed chwilą/i);
});

test('GPS interval defaults to 10 minutes and keeps real choices', () => {
  assert.equal(resolveGpsIntervalMin(null, null), 10);
  assert.equal(resolveGpsIntervalMin(null, '0'), 10); // stored by the old bug
  assert.equal(resolveGpsIntervalMin(null, '30'), 30);
  assert.equal(resolveGpsIntervalMin('0', '30'), 0); // deliberately off
  assert.equal(resolveGpsIntervalMin('7', null), 10);
});

test('a GPS update keeps the live forecast nearby and drops it after a real move', () => {
  const at = (lat: number, lng: number) => createCustomCityData('Here', '', '', { lat, lng });
  const live = { ...at(52.23, 21.01), lastUpdatedIso: new Date().toISOString() };
  live.current = { ...live.current, tempC: -7 };

  const near = mergeGpsCity(live, at(52.235, 21.01));
  assert.equal(near.current.tempC, -7);
  assert.equal(near.coordinates.lat, 52.235);
  assert.equal(hasLiveData(near), true);

  assert.equal(hasLiveData(mergeGpsCity(live, at(52.4, 21.01))), false);
  assert.equal(hasLiveData(mergeGpsCity(undefined, at(52.4, 21.01))), false);
});
