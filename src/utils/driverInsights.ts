import type { UnitSystem, WeatherCityData } from '../types/weather';
import { formatTemp } from '../data/weatherData';
import { tr } from '../i18n/translations';
import { bearingToCompass } from './weatherFormatters';

export interface SunGlareAdvice {
  isActiveGlare: boolean;
  isLowSun: boolean;
  elevationDeg: number;
  azimuthDeg: number;
  compassLabel: string;
  shortTag: string;
  detail: string;
}

export interface SeasonalTireAdvice {
  mode: 0 | 1 | 2; // 2 = winter tires + -20°C fluid, 1 = transition (7°C), 0 = summer OK
  headline: string;
  detail: string;
  washerFluidNote: string;
}

export interface StormHailAdvice {
  level: 1 | 2; // 2 = severe storm / hail risk, 1 = thunderstorm watch
  headline: string;
  detail: string;
  radarTag: string;
}

/**
 * Pure astronomical solar altitude & azimuth calculation (mirrors AppStrings.computeSunGlareAdvice).
 */
export function computeSunGlareAdvice(
  city: WeatherCityData,
  vehicleBearingDeg: number | null = null,
  nowMs: number = Date.now()
): SunGlareAdvice | null {
  const isDay = city.current.isDay ?? true;
  if (!isDay) return null;
  const brightSky =
    city.current.condition === 'clear' || city.current.condition === 'partly-cloudy';
  if (!brightSky) return null;

  const d = new Date(nowMs);
  const startOfYear = Date.UTC(d.getUTCFullYear(), 0, 1);
  const dayOfYear = Math.floor((nowMs - startOfYear) / 86_400_000) + 1;
  const utcHours =
    d.getUTCHours() + d.getUTCMinutes() / 60 + d.getUTCSeconds() / 3600;

  const gamma = ((2 * Math.PI) / 365) * (dayOfYear - 1 + (utcHours - 12) / 24);
  const eqTimeMin =
    229.18 *
    (0.000075 +
      0.001868 * Math.cos(gamma) -
      0.032077 * Math.sin(gamma) -
      0.014615 * Math.cos(2 * gamma) -
      0.040849 * Math.sin(2 * gamma));
  const declRad =
    0.006918 -
    0.399912 * Math.cos(gamma) +
    0.070257 * Math.sin(gamma) -
    0.006758 * Math.cos(2 * gamma) +
    0.000907 * Math.sin(2 * gamma) -
    0.002697 * Math.cos(3 * gamma) +
    0.00148 * Math.sin(3 * gamma);

  const trueSolarMin =
    (utcHours * 60 + eqTimeMin + 4 * city.coordinates.lng + 1440) % 1440;
  const hourAngleDeg = trueSolarMin / 4 - 180;
  const hourAngleRad = (hourAngleDeg * Math.PI) / 180;
  const latRad = (city.coordinates.lat * Math.PI) / 180;

  const sinElev = Math.max(
    -1,
    Math.min(
      1,
      Math.sin(latRad) * Math.sin(declRad) +
        Math.cos(latRad) * Math.cos(declRad) * Math.cos(hourAngleRad)
    )
  );
  const elevRad = Math.asin(sinElev);
  const elevDeg = (elevRad * 180) / Math.PI;
  if (elevDeg < 1.5 || elevDeg > 19.5) return null;

  const cosElev = Math.max(0.001, Math.cos(elevRad));
  const cosAz = Math.max(
    -1,
    Math.min(
      1,
      (Math.sin(declRad) - Math.sin(latRad) * sinElev) /
        (Math.cos(latRad) * cosElev)
    )
  );
  let azDeg = (Math.acos(cosAz) * 180) / Math.PI;
  if (hourAngleDeg > 0) {
    azDeg = 360 - azDeg;
  }
  const compass = bearingToCompass(azDeg);
  const elevInt = Math.round(elevDeg);

  const hasBearing =
    vehicleBearingDeg != null && Number.isFinite(vehicleBearingDeg);
  const angleDiff = hasBearing
    ? Math.abs((((vehicleBearingDeg - azDeg + 540) % 360) - 180))
    : 999;
  const activeAhead = hasBearing && angleDiff <= 36;

  if (activeAhead) {
    return {
      isActiveGlare: true,
      isLowSun: true,
      elevationDeg: elevDeg,
      azimuthDeg: azDeg,
      compassLabel: compass,
      shortTag: tr('Sun glare ahead', 'Oślepiające słońce'),
      detail: tr(
        `Low sun (${elevInt}°) straight ahead (${compass}) — lower visor`,
        `Niskie słońce (${elevInt}°) prosto przed maską (${compass}) — opuść osłonę`
      ),
    };
  }
  return {
    isActiveGlare: false,
    isLowSun: true,
    elevationDeg: elevDeg,
    azimuthDeg: azDeg,
    compassLabel: compass,
    shortTag: tr(`Low sun (${compass})`, `Niskie słońce (${compass})`),
    detail: tr(
      `Low sun (${elevInt}°) to ${compass} — possible glare on ${compass}-bound roads`,
      `Niskie słońce (${elevInt}°) od ${compass} — możliwe oślepianie jadąc na ${compass}`
    ),
  };
}

/**
 * 7-day Seasonal Tire (7°C threshold) & Washer Fluid (0°C freeze watch) assistant.
 */
export function computeSeasonalTireAdvice(
  city: WeatherCityData,
  units: UnitSystem
): SeasonalTireAdvice {
  const days = city.daily;
  if (!days || days.length === 0) {
    return {
      mode: 1,
      headline: tr('Check 7-day trend', 'Sprawdź trend 7-dniowy'),
      detail: tr('Waiting for 7-day forecast', 'Brak danych 7-dniowych'),
      washerFluidNote: tr('Check washer fluid rating', 'Sprawdź płyn do spryskiwaczy'),
    };
  }
  const coldMorningDays = days.filter((d) => d.lowC <= 7).length;
  const freezingDays = days.filter((d) => d.lowC <= 0).length;
  const weekMin = Math.min(...days.map((d) => d.lowC));
  const minStr = formatTemp(weekMin, units);

  if (freezingDays >= 1 || coldMorningDays >= 4) {
    return {
      mode: 2,
      headline: tr('Winter tires & -20°C fluid', 'Opony zimowe i płyn -20°C'),
      detail:
        freezingDays >= 1
          ? tr(
              `Freezing lows to ${minStr} (${coldMorningDays}/7 days ≤7°C) — winter setup required`,
              `Nocami mróz do ${minStr} (${coldMorningDays}/7 dni ≤7°C) — wymagane zimówki`
            )
          : tr(
              `${coldMorningDays} of 7 mornings ≤7°C (min ${minStr}) — keep winter tires`,
              `${coldMorningDays} z 7 poranków ≤7°C (min ${minStr}) — jeździj na zimówkach`
            ),
      washerFluidNote:
        freezingDays >= 1
          ? tr('Use winter washer fluid (-20°C)', 'Wlej zimowy płyn do spryskiwaczy (-20°C)')
          : tr('Prepare winter washer fluid before frost', 'Przygotuj zimowy płyn przed przymrozkiem'),
    };
  }
  if (coldMorningDays >= 1 || weekMin <= 6) {
    return {
      mode: 1,
      headline: tr('7°C transition window', 'Okres przejściowy (próg 7°C)'),
      detail: tr(
        `Coolest nights near ${minStr} (${coldMorningDays}/7 days ≤7°C) — watch morning temps`,
        `Najchłodniej ok. ${minStr} (${coldMorningDays}/7 dni ≤7°C) — obserwuj poranki`
      ),
      washerFluidNote: tr('Top up with frost-safe washer fluid', 'Dolej płynu odpornego na przymrozki'),
    };
  }
  return {
    mode: 0,
    headline: tr('Safe for summer tires', 'Bezpiecznie na opony letnie'),
    detail: tr(
      `All 7 nights stably above 7°C (min ${minStr}) — summer compound optimal`,
      `Wszystkie 7 nocy powyżej 7°C (min ${minStr}) — opony letnie optymalne`
    ),
    washerFluidNote: tr('Summer bug-remover fluid OK', 'Letni płyn przeciw owadom OK'),
  };
}

/**
 * Thunderstorm & Hail risk detector combining live CAPE (J/kg), WMO thunderstorm, heavy gusts/rain,
 * and IMGW storm/hail warnings.
 */
export function computeStormHailAdvice(city: WeatherCityData): StormHailAdvice | null {
  const warnings = city.imgwWarnings ?? [];
  const imgwStormOrHail = warnings.some((w) => {
    const t = `${w.event} ${w.description}`.toLowerCase();
    return (
      t.includes('burz') ||
      t.includes('grad') ||
      t.includes('thunder') ||
      t.includes('hail')
    );
  });
  const imgwHailExplicit = warnings.some((w) => {
    const t = `${w.event} ${w.description}`.toLowerCase();
    return t.includes('grad') || t.includes('hail');
  });
  const activeStorm = city.current.condition === 'thunderstorm';
  const next4h = city.hourly.slice(0, 4);
  const upcomingStormHour = next4h.find((h) => h.condition === 'thunderstorm');
  const peakRainChance4h = next4h.reduce((acc, h) => Math.max(acc, h.rainChance), 0);
  const cape = city.current.capeJkg ?? 0;

  const severeHailRisk =
    imgwHailExplicit ||
    (activeStorm &&
      (cape >= 1200 || city.current.rainRateMmH >= 8 || city.current.windGustKmh >= 55)) ||
    (cape >= 1800 && (activeStorm || upcomingStormHour != null || peakRainChance4h >= 50));

  if (severeHailRisk) {
    const capePart = cape >= 500 ? ` · CAPE ${cape} J/kg` : '';
    return {
      level: 2,
      headline: tr('Hail & Severe Storm Risk', 'Ryzyko gradu · silna burza'),
      detail: tr(
        `Seek covered parking if possible · heavy squalls${capePart}`,
        `Rozważ zadaszenie · silna komórka burzowa${capePart}`
      ),
      radarTag: tr('HAIL RISK · STORM', 'RYZYKO GRADU · BURZA'),
    };
  }

  const moderateStormWatch =
    activeStorm ||
    imgwStormOrHail ||
    upcomingStormHour != null ||
    (cape >= 800 && peakRainChance4h >= 45);

  if (moderateStormWatch) {
    const whenHint = activeStorm
      ? tr('Active thunderstorm nearby', 'Aktywna burza w okolicy')
      : upcomingStormHour != null
      ? tr(
          `Storm cell possible around ${upcomingStormHour.time}`,
          `Komórka burzowa możliwa ok. ${upcomingStormHour.time}`
        )
      : tr(
          `High storm instability (CAPE ${cape} J/kg)`,
          `Duża niestabilność burzowa (CAPE ${cape} J/kg)`
        );
    return {
      level: 1,
      headline: tr('Thunderstorm Watch', 'Uwaga na burze'),
      detail: whenHint,
      radarTag: tr('STORM ZONE', 'STREFA BURZOWA'),
    };
  }

  return null;
}
