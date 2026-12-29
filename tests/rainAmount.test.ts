import assert from 'node:assert/strict';
import { test } from 'node:test';
import { formatRainBar } from '../src/data/weatherData';

test('rain bars carry their unit and stay empty on dry days', () => {
  assert.equal(formatRainBar(0, 'metric'), '');
  assert.equal(formatRainBar(0.6, 'metric'), '<1 mm');
  assert.equal(formatRainBar(12.2, 'metric'), '12 mm');
  assert.equal(formatRainBar(1, 'imperial'), '<0.1 in');
});
