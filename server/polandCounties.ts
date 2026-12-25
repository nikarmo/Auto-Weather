import fs from 'node:fs';
import { findCounty, parseCounties, type County } from '../src/utils/polandCounties.ts';

let counties: County[] | null = null;

/** 4-digit TERYT code of the Polish county at the given point, or null when outside Poland. */
export function findCountyTeryt(lat: number, lng: number): string | null {
  counties ??= parseCounties(fs.readFileSync(new URL('./poland_counties.txt', import.meta.url), 'utf8'));
  return findCounty(counties, lat, lng);
}
