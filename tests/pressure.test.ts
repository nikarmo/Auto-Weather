import assert from 'node:assert/strict';
import { test } from 'node:test';
import { readOpenMeteoPressure } from '../src/utils/pressure.ts';

test('surface pressure is not mistaken for a pressure drop', () => {
  // Katowice, about 270 m above sea level
  const current: Record<string, unknown> = { surface_pressure: 983 };
  assert.deepEqual(readOpenMeteoPressure(current, [1015, 1015.2, 1015.1, 1014.8], 3), {
    hpa: 1015,
    delta3h: -0.2,
  });
});

test('a real drop is reported and missing history counts as no change', () => {
  assert.equal(readOpenMeteoPressure({ pressure_msl: 1003.6 }, [1008, 1007, 1005, 1004], 3).delta3h, -4.4);
  assert.deepEqual(readOpenMeteoPressure({ pressure_msl: 1003.6 }, [1008], 0), { hpa: 1004, delta3h: 0 });
  assert.deepEqual(readOpenMeteoPressure({}, undefined, 0), { hpa: 1013, delta3h: 0 });
});
