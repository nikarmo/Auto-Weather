import assert from 'node:assert/strict';
import { test } from 'node:test';
import { clientKey, createBriefingLimiter, readLimit } from '../server/briefingLimiter.ts';

const MIN = 60_000;
const T0 = Date.UTC(2026, 0, 10, 12);

test('one client is limited per window without affecting others', () => {
  const check = createBriefingLimiter({ perClient: 2, windowMs: 10 * MIN, perDay: 100 });
  assert.equal(check('1.1.1.1', T0).allowed, true);
  assert.equal(check('1.1.1.1', T0 + 4 * MIN).allowed, true);
  assert.deepEqual(check('1.1.1.1', T0 + 5 * MIN), {
    allowed: false,
    reason: 'client',
    retryAfterSec: 300,
  });
  assert.equal(check('2.2.2.2', T0 + 5 * MIN).allowed, true);
  assert.equal(check('1.1.1.1', T0 + 10 * MIN).allowed, true);
});

test('the daily cap holds across many clients and resets at midnight UTC', () => {
  const check = createBriefingLimiter({ perClient: 5, windowMs: 10 * MIN, perDay: 3 });
  for (let i = 1; i <= 3; i++) assert.equal(check(`1.1.1.${i}`, T0).allowed, true);
  assert.deepEqual(check('9.9.9.9', T0), { allowed: false, reason: 'daily', retryAfterSec: 12 * 3600 });
  assert.equal(check('9.9.9.9', T0 + 12 * 60 * MIN).allowed, true);
});

test('refused requests do not use up the daily cap', () => {
  const check = createBriefingLimiter({ perClient: 1, windowMs: 10 * MIN, perDay: 2 });
  check('1.1.1.1', T0);
  for (let i = 0; i < 10; i++) assert.equal(check('1.1.1.1', T0 + i).allowed, false);
  assert.equal(check('2.2.2.2', T0).allowed, true);
});

test('IPv6 addresses in one /64 share a limit', () => {
  assert.equal(clientKey('2001:db8:0:1::5'), clientKey('2001:0db8:0:1:aaaa:bbbb:cccc:dddd'));
  assert.notEqual(clientKey('2001:db8:0:1::5'), clientKey('2001:db8:0:2::5'));
  assert.equal(clientKey('::ffff:10.0.0.1'), '10.0.0.1');
});

test('settings fall back when blank or invalid, and 0 is a real value', () => {
  assert.equal(readLimit(undefined, 5), 5);
  assert.equal(readLimit('', 5), 5);
  assert.equal(readLimit('abc', 5), 5);
  assert.equal(readLimit('0', 5), 0);
  assert.equal(readLimit('20', 5), 20);
});
