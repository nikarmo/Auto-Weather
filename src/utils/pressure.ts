export interface OpenMeteoPressure {
  /** Sea-level pressure now, rounded to whole hPa. */
  hpa: number;
  /** Change over the last 3 hours, or 0 when it is unknown. */
  delta3h: number;
}

function finite(value: unknown): number | null {
  return typeof value === 'number' && Number.isFinite(value) ? value : null;
}

/**
 * Reads sea-level pressure from an Open-Meteo response. Surface pressure is never compared with
 * it: they differ by about 12 hPa per 100 m of altitude, which would look like a violent drop.
 */
export function readOpenMeteoPressure(
  current: { pressure_msl?: unknown },
  hourlyMsl: readonly unknown[] | undefined,
  currentHourIdx: number
): OpenMeteoPressure {
  const now = finite(current.pressure_msl) ?? finite(hourlyMsl?.[currentHourIdx]);
  const earlier = finite(hourlyMsl?.[currentHourIdx - 3]);
  return {
    hpa: Math.round(now ?? 1013),
    delta3h: now !== null && earlier !== null ? Math.round((now - earlier) * 10) / 10 : 0,
  };
}
