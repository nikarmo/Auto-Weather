import type { ImgwWarning } from '../types/weather';

export const IMGW_WARNINGS_URL = 'https://danepubliczne.imgw.pl/api/data/warningsmeteo';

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

export function isInsidePolandBounds(lat: number, lng: number): boolean {
  return lat >= 48.9 && lat <= 55.0 && lng >= 14.0 && lng <= 24.3;
}

function cleanText(value: unknown, maxLen: number): string {
  if (typeof value !== 'string') return '';
  return value.replace(/[\u0000-\u001f\u007f\s]+/g, ' ').trim().slice(0, maxLen);
}

const WARSAW_CLOCK = new Intl.DateTimeFormat('en-US', {
  timeZone: 'Europe/Warsaw',
  hourCycle: 'h23',
  hour: 'numeric',
});

/** IMGW times are local Polish time without an offset: UTC+1, or UTC+2 in summer. */
function parseTimestampMs(raw: string): number {
  const m = /^(\d{4})-(\d{2})-(\d{2})[ T](\d{2}):(\d{2})(?::(\d{2}))?/.exec(raw);
  if (!m) return 0;
  const [year, month, day, hour, minute, second] = m.slice(1).map((part) => Number(part ?? 0));
  const asSummer = Date.UTC(year, month - 1, day, hour - 2, minute, second);
  return Number(WARSAW_CLOCK.format(asSummer)) === hour % 24 ? asSummer : asSummer + 3_600_000;
}

function formatShortTime(raw: string): string {
  const m = /^\d{4}-(\d{2})-(\d{2})[ T](\d{2}):(\d{2})/.exec(raw);
  return m ? `${m[2]}.${m[1]} ${m[3]}:${m[4]}` : raw.slice(0, 16);
}

/** Reads the IMGW warnings feed, or returns null when the reply is not a list of warnings. */
export function parseImgwWarnings(data: unknown): RawImgwWarningRecord[] | null {
  if (!Array.isArray(data)) return null;
  const parsed: RawImgwWarningRecord[] = [];
  for (const item of data as Array<Record<string, unknown> | null>) {
    const event = cleanText(item?.nazwa_zdarzenia, 80);
    const teryt = (Array.isArray(item?.teryt) ? item.teryt : [])
      .map((code: unknown) => cleanText(code, 8))
      .filter((code: string) => /^\d{4}$/.test(code));
    if (!item || !event || teryt.length === 0) continue;
    const rawLevel = Number(item.stopien);
    const validFrom = cleanText(item.obowiazuje_od, 32);
    const validTo = cleanText(item.obowiazuje_do, 32);
    parsed.push({
      id: cleanText(item.id, 48) || `${event}-${validFrom}`,
      event,
      level: rawLevel >= 3 ? 3 : rawLevel === 2 ? 2 : 1,
      probability: Math.max(0, Math.min(100, Math.round(Number(item.prawdopodobienstwo) || 0))),
      validFrom,
      validTo,
      validFromShort: formatShortTime(validFrom),
      validToShort: formatShortTime(validTo),
      validFromMs: parseTimestampMs(validFrom),
      validToMs: parseTimestampMs(validTo),
      description: cleanText(item.tresc, 320),
      comment: cleanText(item.komentarz, 180),
      office: cleanText(item.biuro, 120),
      teryt,
    });
  }
  return parsed;
}

export function dropExpiredWarnings(warnings: RawImgwWarningRecord[]): RawImgwWarningRecord[] {
  const now = Date.now();
  return warnings.filter((w) => w.validToMs === 0 || w.validToMs > now - 600_000);
}

/** Active warnings issued for the given county (powiat), most severe first. */
export function selectCountyWarnings(
  warnings: RawImgwWarningRecord[],
  teryt4: string | null
): ImgwWarning[] {
  if (!teryt4) return [];
  const now = Date.now();
  const matched = dropExpiredWarnings(warnings).filter((w) => w.teryt.includes(teryt4));

  // Sort by highest severity level (3 > 2 > 1), currently active before upcoming, then probability
  matched.sort((a, b) => {
    if (b.level !== a.level) return b.level - a.level;
    const aActive = a.validFromMs <= now ? 1 : 0;
    const bActive = b.validFromMs <= now ? 1 : 0;
    if (bActive !== aActive) return bActive - aActive;
    return b.probability - a.probability;
  });

  // Deduplicate identical event+level entries keeping the most immediate one
  const deduped: ImgwWarning[] = [];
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
