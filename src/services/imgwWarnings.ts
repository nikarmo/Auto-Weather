import type { ImgwWarning } from '../types/weather';
import {
  IMGW_WARNINGS_URL,
  dropExpiredWarnings,
  isInsidePolandBounds,
  parseImgwWarnings,
  selectCountyWarnings,
  type RawImgwWarningRecord,
} from '../utils/imgwWarnings';
import { findCounty, parseCounties, type County } from '../utils/polandCounties';

const CACHE_MS = 5 * 60_000;
const TIMEOUT_MS = 9000;

/** Shares one request between simultaneous callers, keeps a good answer and forgets a failure. */
function cached<T>(load: () => Promise<T>, maxAgeMs: number): () => Promise<T> {
  let entry: { value: Promise<T>; at: number } | null = null;
  return () => {
    if (entry && Date.now() - entry.at < maxAgeMs) return entry.value;
    const mine = { value: load(), at: Date.now() };
    entry = mine;
    mine.value.catch(() => {
      if (entry === mine) entry = null;
    });
    return mine.value;
  };
}

const loadFeed = cached(async (): Promise<RawImgwWarningRecord[]> => {
  const res = await fetch(IMGW_WARNINGS_URL, {
    cache: 'no-store',
    credentials: 'omit',
    signal: AbortSignal.timeout(TIMEOUT_MS),
  });
  const warnings = res.ok ? parseImgwWarnings(await res.json()) : null;
  if (!warnings) throw new Error('IMGW warnings are unavailable.');
  return warnings;
}, CACHE_MS);

const loadCounties = cached(async (): Promise<County[]> => {
  const res = await fetch(new URL('../../server/poland_counties.txt', import.meta.url).href, {
    signal: AbortSignal.timeout(TIMEOUT_MS),
  });
  if (!res.ok) throw new Error('County borders are unavailable.');
  return parseCounties(await res.text());
}, Infinity);

/**
 * Asks IMGW directly from the browser, for use without a backend; IMGW allows cross-origin reads.
 * Throws when the warnings could not be checked, so that is never mistaken for "no warnings".
 */
export async function fetchImgwWarningsDirect(lat: number, lng: number): Promise<ImgwWarning[]> {
  if (!isInsidePolandBounds(lat, lng)) return [];
  const active = dropExpiredWarnings(await loadFeed());
  // The county borders are a larger download, so skip it when nothing is in force
  if (active.length === 0) return [];
  return selectCountyWarnings(active, findCounty(await loadCounties(), lat, lng));
}
