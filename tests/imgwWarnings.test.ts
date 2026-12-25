import assert from 'node:assert/strict';
import fs from 'node:fs';
import { test } from 'node:test';
import { matchImgwWarningsForLocation } from '../server/imgwWarnings.ts';
import { findCountyTeryt } from '../server/polandCounties.ts';
import { parseImgwWarnings, type RawImgwWarningRecord } from '../src/utils/imgwWarnings.ts';

function warning(teryt: string[], extra: Partial<RawImgwWarningRecord> = {}): RawImgwWarningRecord {
  return {
    id: teryt.join('-'),
    event: `Event ${teryt.join('-')}`,
    level: 1,
    probability: 80,
    validFrom: '',
    validTo: '',
    validFromShort: '',
    validToShort: '',
    validFromMs: 0,
    validToMs: 0,
    description: '',
    comment: '',
    office: '',
    teryt,
    ...extra,
  };
}

// name, lat, lng, own county, county the old name matching picked instead
const CONFUSED_PLACES: Array<[string, number, number, string, string]> = [
  ['Radomsko', 51.0674, 19.445, '1012', '1463'],
  ['Tarnowskie Góry', 50.4456, 18.8615, '2413', '1263'],
  ['Lubliniec', 50.669, 18.6844, '2407', '0663'],
  ['Chełmno', 53.3486, 18.4251, '0404', '0662'],
  ['Krosno Odrzańskie', 52.0546, 15.0986, '0802', '1861'],
  ['Opole Lubelskie', 51.1473, 21.9689, '0612', '1661'],
  ['Piła', 53.151, 16.7382, '3019', '1661'],
  ['Wałcz', 53.2716, 16.4672, '3217', '2201'],
];

for (const [name, lat, lng, own, wrong] of CONFUSED_PLACES) {
  test(`${name} gets its own county's warnings only`, () => {
    const ids = matchImgwWarningsForLocation([warning([own]), warning([wrong])], lat, lng).map((w) => w.id);
    assert.deepEqual(ids, [own]);
  });
}

test('cities with county status and their surrounding counties are told apart', () => {
  assert.equal(findCountyTeryt(52.2297, 21.0122), '1465'); // Warsaw
  assert.equal(findCountyTeryt(52.1706, 20.8119), '1421'); // Pruszków, 15 km away
  assert.equal(findCountyTeryt(50.0647, 19.945), '1261'); // Kraków
  assert.equal(findCountyTeryt(49.9871, 20.0647), '1219'); // Wieliczka
});

test('places abroad get no Polish warnings, even close to the border', () => {
  assert.equal(findCountyTeryt(49.8209, 18.2625), null); // Ostrava
  assert.equal(findCountyTeryt(52.52, 13.405), null); // Berlin
  assert.equal(findCountyTeryt(49.8397, 24.0297), null); // Lviv
  assert.equal(findCountyTeryt(54.7104, 20.4522), null); // Kaliningrad
});

test('a point just off the simplified coastline still resolves', () => {
  assert.equal(findCountyTeryt(54.525, 18.565), '2262'); // Gdynia harbour
});

test('expired warnings are dropped and the most severe comes first', () => {
  const now = Date.now();
  const result = matchImgwWarningsForLocation(
    [
      warning(['1465'], { id: 'low', event: 'Wind' }),
      warning(['1465'], { id: 'old', event: 'Fog', validToMs: now - 3_600_000 }),
      warning(['1465'], { id: 'high', event: 'Storm', level: 3 }),
    ],
    52.2297,
    21.0122
  );
  assert.deepEqual(result.map((w) => w.id), ['high', 'low']);
});

test('server and Android use identical county data covering all 380 counties', () => {
  const server = fs.readFileSync(new URL('../server/poland_counties.txt', import.meta.url), 'utf8');
  const android = fs.readFileSync(
    new URL('../android-auto/app/src/main/assets/poland_counties.txt', import.meta.url),
    'utf8'
  );
  assert.equal(server, android);
  assert.equal(new Set(server.trim().split('\n').map((l) => l.split('|')[0])).size, 380);
});

test('the IMGW feed is read with Polish local time, also around the clock change', () => {
  const read = (until: string) =>
    parseImgwWarnings([
      { id: 'a', nazwa_zdarzenia: 'Intensywne opady śniegu', stopien: '2', prawdopodobienstwo: '80', obowiazuje_do: until, teryt: ['2403', 'x'] },
    ])?.[0];
  assert.equal(read('2026-12-25 14:00:00')?.validToMs, Date.UTC(2026, 11, 25, 13));
  assert.equal(read('2026-07-10 14:00:00')?.validToMs, Date.UTC(2026, 6, 10, 12));
  assert.equal(read('2026-10-28 14:00:00')?.validToMs, Date.UTC(2026, 9, 28, 13));
  assert.equal(read('2026-07-10 00:30:00')?.validToMs, Date.UTC(2026, 6, 9, 22, 30));
  const w = read('2026-12-25 14:00:00');
  assert.deepEqual([w?.level, w?.probability, w?.teryt, w?.validToShort], [2, 80, ['2403'], '25.12 14:00']);
  assert.equal(parseImgwWarnings({ status: false }), null);
});
