import { findCountyTeryt } from './polandCounties.ts';

export interface RawImgwWarningRecord {
  id: string;
  event: string;
  level: 1 | 2 | 3;
  probability: number;
  validFrom: string;
  validTo: string;
  validFromShort: string;
  validToShort: string;
  validFromMs: number;
  validToMs: number;
  description: string;
  comment: string;
  office: string;
  teryt: string[];
}

export interface PublicImgwWarning {
  id: string;
  event: string;
  level: 1 | 2 | 3;
  probability: number;
  validFrom: string;
  validTo: string;
  validFromShort: string;
  validToShort: string;
  description: string;
  comment: string;
  office: string;
}

/** Active warnings issued for the county (powiat) that contains the given point. */
export function matchImgwWarningsForLocation(
  warnings: RawImgwWarningRecord[],
  lat: number,
  lng: number
): PublicImgwWarning[] {
  if (warnings.length === 0) return [];

  const now = Date.now();
  const activeWarnings = warnings.filter((w) => w.validToMs === 0 || w.validToMs > now - 600_000);
  if (activeWarnings.length === 0) return [];

  const teryt4 = findCountyTeryt(lat, lng);
  if (!teryt4) return [];
  const matched = activeWarnings.filter((w) => w.teryt.includes(teryt4));

  // Sort by highest severity level (3 > 2 > 1), currently active before upcoming, then probability
  matched.sort((a, b) => {
    if (b.level !== a.level) return b.level - a.level;
    const aActive = a.validFromMs <= now ? 1 : 0;
    const bActive = b.validFromMs <= now ? 1 : 0;
    if (bActive !== aActive) return bActive - aActive;
    return b.probability - a.probability;
  });

  // Deduplicate identical event+level entries keeping the most immediate one
  const deduped: PublicImgwWarning[] = [];
  const seen = new Set<string>();
  for (const w of matched) {
    const key = `${w.event.toLowerCase()}|${w.level}`;
    if (seen.has(key)) continue;
    seen.add(key);
    deduped.push({
      id: w.id,
      event: w.event,
      level: w.level,
      probability: w.probability,
      validFrom: w.validFrom,
      validTo: w.validTo,
      validFromShort: w.validFromShort,
      validToShort: w.validToShort,
      description: w.description,
      comment: w.comment,
      office: w.office,
    });
  }
  return deduped.slice(0, 4);
}
