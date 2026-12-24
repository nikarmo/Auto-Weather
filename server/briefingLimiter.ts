/**
 * Protects the Gemini quota: a sliding window per client plus a cap for everyone per UTC day.
 * Counts live in memory, so they reset on restart and are separate in each server instance.
 */

export interface BriefingLimits {
  perClient: number;
  windowMs: number;
  /** 0 blocks every briefing. */
  perDay: number;
}

export type BriefingDecision =
  | { allowed: true }
  | { allowed: false; reason: 'client' | 'daily'; retryAfterSec: number };

const DAY_MS = 86_400_000;

/** Reads a non-negative integer setting; blank or invalid values fall back to the default. */
export function readLimit(raw: string | undefined, fallback: number): number {
  const text = (raw ?? '').trim();
  return /^\d+$/.test(text) ? Number(text) : fallback;
}

/** One IPv6 subscriber controls a whole /64, so those addresses count as one client. */
export function clientKey(ip: string | undefined): string {
  if (!ip) return 'unknown';
  const mapped = /^::ffff:(\d+\.\d+\.\d+\.\d+)$/i.exec(ip);
  if (mapped) return mapped[1];
  if (!ip.includes(':')) return ip;
  const [head, tail] = ip.toLowerCase().split('%')[0].split('::');
  const left = head ? head.split(':') : [];
  const right = tail ? tail.split(':') : [];
  const zeros = tail === undefined ? 0 : Math.max(0, 8 - left.length - right.length);
  return [...left, ...Array<string>(zeros).fill('0'), ...right]
    .slice(0, 4)
    .map((part) => part.replace(/^0+(?=.)/, ''))
    .join(':');
}

export function createBriefingLimiter({ perClient, windowMs, perDay }: BriefingLimits) {
  const hits = new Map<string, number[]>();
  let day = -1;
  let usedToday = 0;

  /** Counts the request when it is allowed; refused requests cost nothing. */
  return function check(ip: string | undefined, now = Date.now()): BriefingDecision {
    const today = Math.floor(now / DAY_MS);
    if (today !== day) {
      day = today;
      usedToday = 0;
    }

    // Only allowed requests are stored, so the map never holds more than perDay entries per day
    for (const [key, times] of hits) {
      const recent = times.filter((t) => now - t < windowMs);
      if (recent.length) hits.set(key, recent);
      else hits.delete(key);
    }

    if (usedToday >= perDay) {
      return {
        allowed: false,
        reason: 'daily',
        retryAfterSec: Math.ceil(((today + 1) * DAY_MS - now) / 1000),
      };
    }

    const key = clientKey(ip);
    const mine = hits.get(key) ?? [];
    if (mine.length >= perClient) {
      const freesAt = (mine[0] ?? now) + windowMs;
      return { allowed: false, reason: 'client', retryAfterSec: Math.ceil((freesAt - now) / 1000) };
    }

    hits.set(key, [...mine, now]);
    usedToday += 1;
    return { allowed: true };
  };
}
