import fs from 'node:fs';

/** County (powiat) borders; see scripts/build-poland-counties.py for source and format. */
interface County {
  teryt4: string;
  /** Flat [lng, lat, lng, lat, ...] rings in degrees; holes are ordinary rings (even-odd rule). */
  rings: number[][];
  minLng: number;
  maxLng: number;
  minLat: number;
  maxLat: number;
}

const SCALE = 1000;
const KM_PER_DEG_LAT = 111.2;
/** Borders are simplified, so accept a point just outside every polygon (harbours, border towns). */
const EDGE_TOLERANCE_KM = 2;

function parseCounties(text: string): County[] {
  return text
    .split('\n')
    .filter(Boolean)
    .map((line) => {
      const [teryt4, body] = line.split('|');
      const county: County = {
        teryt4,
        rings: [],
        minLng: Infinity,
        maxLng: -Infinity,
        minLat: Infinity,
        maxLat: -Infinity,
      };
      for (const rawRing of body.split(';')) {
        const nums = rawRing.split(' ').map(Number);
        const ring: number[] = [];
        let x = 0;
        let y = 0;
        for (let i = 0; i < nums.length; i += 2) {
          x += nums[i];
          y += nums[i + 1];
          const lng = x / SCALE;
          const lat = y / SCALE;
          ring.push(lng, lat);
          county.minLng = Math.min(county.minLng, lng);
          county.maxLng = Math.max(county.maxLng, lng);
          county.minLat = Math.min(county.minLat, lat);
          county.maxLat = Math.max(county.maxLat, lat);
        }
        county.rings.push(ring);
      }
      return county;
    });
}

let counties: County[] | null = null;

function getCounties(): County[] {
  counties ??= parseCounties(fs.readFileSync(new URL('./poland_counties.txt', import.meta.url), 'utf8'));
  return counties;
}

function contains(county: County, lat: number, lng: number): boolean {
  if (lng < county.minLng || lng > county.maxLng || lat < county.minLat || lat > county.maxLat) return false;
  let inside = false;
  for (const r of county.rings) {
    for (let i = 0, j = r.length - 2; i < r.length; j = i, i += 2) {
      const crosses = r[i + 1] > lat !== r[j + 1] > lat;
      if (crosses && lng < ((r[j] - r[i]) * (lat - r[i + 1])) / (r[j + 1] - r[i + 1]) + r[i]) {
        inside = !inside;
      }
    }
  }
  return inside;
}

function distanceToBorderKm(county: County, lat: number, lng: number): number {
  const kx = KM_PER_DEG_LAT * Math.cos((lat * Math.PI) / 180);
  let best = Infinity;
  for (const r of county.rings) {
    for (let i = 0, j = r.length - 2; i < r.length; j = i, i += 2) {
      const ax = (r[j] - lng) * kx;
      const ay = (r[j + 1] - lat) * KM_PER_DEG_LAT;
      const dx = (r[i] - r[j]) * kx;
      const dy = (r[i + 1] - r[j + 1]) * KM_PER_DEG_LAT;
      const t = Math.max(0, Math.min(1, -(ax * dx + ay * dy) / (dx * dx + dy * dy)));
      best = Math.min(best, Math.hypot(ax + t * dx, ay + t * dy));
    }
  }
  return best;
}

/** 4-digit TERYT code of the Polish county at the given point, or null when outside Poland. */
export function findCountyTeryt(lat: number, lng: number): string | null {
  const all = getCounties();
  const hit = all.find((c) => contains(c, lat, lng));
  if (hit) return hit.teryt4;

  let nearest: string | null = null;
  let bestKm = EDGE_TOLERANCE_KM;
  const pad = 0.05;
  for (const c of all) {
    if (lng < c.minLng - pad || lng > c.maxLng + pad || lat < c.minLat - pad || lat > c.maxLat + pad) continue;
    const d = distanceToBorderKm(c, lat, lng);
    if (d <= bestKm) {
      bestKm = d;
      nearest = c.teryt4;
    }
  }
  return nearest;
}
