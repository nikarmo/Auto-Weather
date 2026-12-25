import type { HourlyForecastItem, UnitSystem, WeatherCityData } from '../types/weather';
import { formatDistance, formatRainRate, formatSpeed } from '../data/weatherData';
import { tr } from '../i18n/translations';

/** 0 = good, 1 = take care, 2 = better to wait. */
export type DepartureLevel = 0 | 1 | 2;
export type HazardKind = 'storm' | 'ice' | 'snow' | 'rain' | 'fog' | 'wind';

export interface DepartureHour {
  /** "HH:00", also for the current hour. */
  time: string;
  tempC: number;
  level: DepartureLevel;
  /** The main problem, or null when there is none. */
  icon: HazardKind | null;
  /** Most serious first. */
  reasons: string[];
}

export interface DeparturePlan {
  headline: string;
  reason: string;
  hours: DepartureHour[];
}

/** Advice on when to leave must not rest on an old forecast. */
const MAX_AGE_MS = 60 * 60_000;
const MIN_HOURS = 6;

const hourLabel = (hour: number) => `${String(((hour % 24) + 24) % 24).padStart(2, '0')}:00`;

/** Hour of day of the first item, or null when the items are not one hour apart. */
function firstHourOf(hourly: HourlyForecastItem[]): number | null {
  const hours = hourly.slice(1).map((h) => /^(\d{2}):\d{2}$/.exec(h.time)?.[1]);
  if (hours.length === 0 || hours.some((h) => h === undefined)) return null;
  const first = Number(hours[0]) - 1;
  return hours.every((h, i) => Number(h) === (first + 1 + i) % 24) ? first : null;
}

function rateHour(city: WeatherCityData, i: number, units: UnitSystem): Omit<DepartureHour, 'time'> {
  const { current, hourly } = city;
  const h = hourly[i];
  const isNow = i === 0;
  const road = current.roadCondition;
  const tempC = isNow ? current.tempC : h.tempC;
  const condition = isNow ? current.condition : h.condition;
  const rain = isNow ? Math.max(current.rainRateMmH, h.rainMm) : h.rainMm;
  const visibilityKm = isNow ? current.visibilityKm : h.visibilityKm;
  const gust = Math.max(h.windKmh, h.gustKmh ?? 0, isNow ? current.windGustKmh : 0);
  // Without a road estimate for the hour, assume a wet road dries in about two hours
  const wet = isNow
    ? road !== 'Dry'
    : (h.roadWet ??
      ((i <= 2 && road !== 'Dry') || hourly.slice(Math.max(0, i - 2), i + 1).some((x) => x.rainMm >= 0.1)));
  const snow = condition === 'snow' || (isNow && road === 'Snowy');
  const sleet = condition === 'sleet';

  const found: Array<{ level: DepartureLevel; kind: HazardKind; text: string }> = [];
  const add = (level: DepartureLevel, kind: HazardKind, text: string) => found.push({ level, kind, text });

  if (condition === 'thunderstorm') add(2, 'storm', tr('thunderstorm', 'burza'));
  if ((isNow && road === 'Icy') || (tempC <= 0 && (wet || rain >= 0.1))) {
    add(2, 'ice', tr('risk of ice on the road', 'ryzyko lodu na drodze'));
  } else if (tempC <= 2 && wet && !snow && !sleet) {
    add(1, 'ice', tr('road may be slippery', 'możliwa śliska droga'));
  }
  if (snow) add(1, 'snow', tr('snow', 'śnieg'));
  else if (sleet) add(1, 'snow', tr('sleet', 'śnieg z deszczem'));

  if (rain >= 6.5) {
    add(2, 'rain', `${tr('heavy rain', 'ulewa')} ${formatRainRate(rain, units)}`);
  } else if (rain >= 0.5 && !snow && !sleet) {
    add(1, 'rain', `${tr('rain', 'deszcz')} ${formatRainRate(rain, units)}`);
  }
  if (visibilityKm !== undefined && visibilityKm < 4) {
    add(visibilityKm < 1 ? 2 : 1, 'fog', `${tr('visibility', 'widoczność')} ${formatDistance(visibilityKm, units)}`);
  } else if (condition === 'fog') {
    add(1, 'fog', tr('fog', 'mgła'));
  }
  if (gust >= 50) add(gust >= 70 ? 2 : 1, 'wind', `${tr('gusts', 'porywy')} ${formatSpeed(gust, units)}`);

  found.sort((a, b) => b.level - a.level);
  return {
    tempC,
    level: found[0]?.level ?? 0,
    icon: found[0]?.kind ?? null,
    reasons: found.map((f) => f.text),
  };
}

const sentence = (parts: string[]) => {
  const text = parts.join(', ');
  return text ? `${text[0].toUpperCase()}${text.slice(1)}.` : '';
};

/**
 * Rates the coming hours for driving and picks the best time to leave. Returns null when there is
 * no fresh hourly forecast. Mirrors DeparturePlanner.kt in the Android app.
 */
export function planDeparture(
  city: WeatherCityData,
  units: UnitSystem,
  nowMs = Date.now()
): DeparturePlan | null {
  const updatedMs = Date.parse(city.lastUpdatedIso ?? '');
  if (!(nowMs - updatedMs <= MAX_AGE_MS)) return null;
  const count = Math.min(12, city.hourly.length);
  const start = firstHourOf(city.hourly.slice(0, count));
  if (count < MIN_HOURS || start === null) return null;

  const hours: DepartureHour[] = Array.from({ length: count }, (_, i) => ({
    time: hourLabel(start + i),
    ...rateHour(city, i, units),
  }));

  // Stretches of hours with the same rating; `end` is exclusive
  const runs: Array<{ level: DepartureLevel; start: number; end: number }> = [];
  hours.forEach(({ level }, i) => {
    const last = runs[runs.length - 1];
    if (last?.level === level) last.end = i + 1;
    else runs.push({ level, start: i, end: i + 1 });
  });
  const best = Math.min(...hours.map((h) => h.level));
  const candidates = runs.filter((r) => r.level === best);
  const pick = candidates.find((r) => r.end - r.start >= 2) ?? candidates[0];
  const from = hourLabel(start + pick.start);
  const until = hourLabel(start + pick.end);
  const now = hours[0];

  if (best === 2) {
    return {
      headline: tr('Put the trip off if you can', 'Jeśli możesz, przełóż wyjazd'),
      reason: `${tr('Difficult conditions the whole time.', 'Przez cały ten czas trudne warunki.')} ${tr('Now', 'Teraz')}: ${now.reasons.join(', ')}.`,
      hours,
    };
  }
  if (best === 1) {
    return {
      headline:
        pick.end - pick.start === count
          ? tr('You can go, but take care', 'Możesz jechać, ale uważaj')
          : pick.start === 0
            ? tr(`Lowest risk: now, until ${until}`, `Najmniej ryzyka: teraz, do ${until}`)
            : tr(`Lowest risk: ${from}–${until}`, `Najmniej ryzyka: ${from}–${until}`),
      reason: `${tr('No fully good hours ahead.', 'Nie widać w pełni dobrych godzin.')} ${sentence(hours[pick.start].reasons)}`,
      hours,
    };
  }
  if (pick.end - pick.start === count) {
    return {
      headline: tr('Good to go at any time', 'Możesz jechać o dowolnej porze'),
      reason: tr(`Good conditions for the next ${count} hours.`, `Dobre warunki przez najbliższe ${count} godz.`),
      hours,
    };
  }
  if (pick.start === 0) {
    const worst = runs.find((r) => r.level === 2);
    const worstPart =
      worst && worst.start > pick.end
        ? tr(` Worst from ${hourLabel(start + worst.start)}.`, ` Najgorzej od ${hourLabel(start + worst.start)}.`)
        : '';
    return {
      headline: tr(`Best to leave now, before ${until}`, `Najlepiej wyjedź teraz, przed ${until}`),
      reason: `${tr('From', 'Od')} ${until}: ${hours[pick.end].reasons.join(', ')}.${worstPart}`,
      hours,
    };
  }
  return {
    headline: tr(`Best to leave after ${from}`, `Najlepiej wyjedź po ${from}`),
    reason:
      now.level === 0
        ? tr(`It is good now, but only until ${hours[1].time}.`, `Teraz jest dobrze, ale tylko do ${hours[1].time}.`)
        : `${tr('Now', 'Teraz')}: ${now.reasons.join(', ')}.`,
    hours,
  };
}
