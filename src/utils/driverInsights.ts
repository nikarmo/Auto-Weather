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

export interface DriverBiometAdvice {
  /** 0 = Favorable / Korzystny, 1 = Moderate / Obojętny, 2 = Unfavorable / Niekorzystny (Fatigue Risk) */
  level: 0 | 1 | 2;
  /** 15..100 driver alertness & biomet comfort index */
  score: number;
  statusLabel: string;
  headline: string;
  shortTag: string;
  factorsText: string;
  advice: string;
  spokenText: string;
}

/**
 * Biomet & Driver Fatigue index combining barometric pressure drops, cabin heat stress,
 * muggy dew point / humidity, foehn/strong wind gusts, and storm/night driving load.
 */
export function computeDriverBiometAdvice(
  city: WeatherCityData,
  units: UnitSystem
): DriverBiometAdvice {
  const c = city.current;
  let penalty = 0;
  const factors: string[] = [];

  const delta3h = typeof c.pressureDelta3h === 'number' && Number.isFinite(c.pressureDelta3h)
    ? c.pressureDelta3h
    : c.pressureTrend === 'Falling'
    ? -2.0
    : c.pressureTrend === 'Rising'
    ? 1.5
    : 0;

  if (delta3h <= -3.0) {
    penalty += 34;
    factors.push(
      tr(
        `Sharp drop ${delta3h.toFixed(1)} hPa/3h`,
        `Gwałtowny spadek ${delta3h.toFixed(1)} hPa/3h`
      )
    );
  } else if (delta3h <= -1.6 || c.pressureTrend === 'Falling') {
    penalty += 18;
    factors.push(
      delta3h <= -1.0
        ? tr(`Falling ${delta3h.toFixed(1)} hPa/3h`, `Spadek ${delta3h.toFixed(1)} hPa/3h`)
        : tr('Falling pressure', 'Spadające ciśnienie')
    );
  } else if (delta3h >= 3.5) {
    penalty += 12;
    factors.push(tr(`Rapid rise +${delta3h.toFixed(1)} hPa/3h`, `Nagły wzrost +${delta3h.toFixed(1)} hPa/3h`));
  }

  if (c.pressureHpa < 996) {
    penalty += 12;
    factors.push(tr(`Low pressure ${c.pressureHpa} hPa`, `Niskie ciśnienie ${c.pressureHpa} hPa`));
  }

  const heatStress = c.tempC >= 30 || c.feelsLikeC >= 32;
  const warmStress = !heatStress && (c.tempC >= 26 || c.feelsLikeC >= 28);
  if (heatStress) {
    penalty += 30;
    factors.push(tr(`Heat ${formatTemp(c.tempC, units)}`, `Upał ${formatTemp(c.tempC, units)}`));
  } else if (warmStress) {
    penalty += 14;
    factors.push(tr(`Warm cabin ${formatTemp(c.tempC, units)}`, `Ciepło ${formatTemp(c.tempC, units)}`));
  } else if (c.tempC <= -10) {
    penalty += 12;
    factors.push(tr(`Bitter cold ${formatTemp(c.tempC, units)}`, `Silny mróz ${formatTemp(c.tempC, units)}`));
  }

  const muggy = c.dewPointC >= 18 || (c.tempC >= 23 && c.humidity >= 72);
  const mildMuggy = !muggy && c.dewPointC >= 15 && c.tempC >= 21;
  if (muggy) {
    penalty += 22;
    factors.push(tr(`Muggy · dew ${formatTemp(c.dewPointC, units)}`, `Duchota · rosa ${formatTemp(c.dewPointC, units)}`));
  } else if (mildMuggy) {
    penalty += 10;
    factors.push(tr(`Humid ${c.humidity}%`, `Parno ${c.humidity}%`));
  }

  if (c.windGustKmh >= 55) {
    penalty += 18;
    factors.push(tr('Strong gusty wind', 'Silne porywy / wiatr fenowy'));
  } else if (c.windGustKmh >= 42) {
    penalty += 8;
  }

  if (c.condition === 'thunderstorm' || c.condition === 'fog' || c.condition === 'heavy-rain') {
    penalty += 14;
    factors.push(
      c.condition === 'thunderstorm'
        ? tr('Storm front', 'Front burzowy')
        : c.condition === 'fog'
        ? tr('Fatiguing fog', 'Męcząca mgła')
        : tr('Heavy rain focus load', 'Ulewa · duże skupienie')
    );
  }

  if (c.isDay === false && penalty >= 18) {
    penalty += 8;
    factors.push(tr('Night driving', 'Jazda nocą'));
  }

  const score = Math.max(15, Math.min(100, 100 - penalty));
  const level: 0 | 1 | 2 = score < 50 ? 2 : score < 76 ? 1 : 0;

  if (level === 2) {
    const primaryFactor = factors[0] ?? tr('Weather stress', 'Obciążenie pogodowe');
    const shortTag =
      delta3h <= -3.0
        ? tr('Biomet ⚠ · Pressure drop', 'Biomet ⚠ · Spadek ciśn.')
        : heatStress || muggy
        ? tr('Biomet ⚠ · Heat/Stuffy', 'Biomet ⚠ · Duchota/Upał')
        : tr('Biomet ⚠ · Fatigue risk', 'Biomet ⚠ · Senność');

    return {
      level: 2,
      score,
      statusLabel: tr('Unfavorable', 'Niekorzystny'),
      headline: tr(
        'Unfavorable biomet · driver fatigue risk',
        'Biomet niekorzystny · ryzyko zmęczenia'
      ),
      shortTag,
      factorsText: factors.slice(0, 2).join(' · ') || primaryFactor,
      advice:
        heatStress || muggy
          ? tr(
              'Cool cabin to 20–21°C, hydrate, and plan a short break every 90 min.',
              'Ustaw klimatyzację na 20–21°C, pij wodę i zaplanuj przerwę co 90 min.'
            )
          : tr(
              'Reaction time may slow down — refresh cabin air and take a break on long drives.',
              'Czas reakcji może być wolniejszy — przewietrz kabinę i zrób przerwę w trasie.'
            ),
      spokenText: tr(
        `Unfavorable biomet conditions near ${city.name}: ${primaryFactor}. Keep cabin air cool and take a short break on longer drives.`,
        `Uwaga, niekorzystny biomet w okolicy ${city.name}. ${primaryFactor} może obniżać koncentrację — zadbaj o chłodny nawiew i przerwę w trasie.`
      ),
    };
  }

  if (level === 1) {
    const primaryFactor = factors[0] ?? tr('Mild pressure change', 'Wahania ciśnienia');
    return {
      level: 1,
      score,
      statusLabel: tr('Neutral', 'Obojętny'),
      headline: tr(
        'Moderate biomet · keep cabin fresh',
        'Biomet obojętny · dbaj o koncentrację'
      ),
      shortTag:
        delta3h <= -1.6 || c.pressureTrend === 'Falling'
          ? tr('Biomet · Falling hPa', 'Biomet · Spadek hPa')
          : muggy || warmStress
          ? tr('Biomet · Warm/Humid', 'Biomet · Parno/Ciepło')
          : tr('Biomet neutral', 'Biomet obojętny'),
      factorsText: factors.slice(0, 2).join(' · ') || primaryFactor,
      advice: tr(
        'Keep fresh airflow at 20–21°C to prevent drowsiness on longer stretches.',
        'Utrzymuj świeży nawiew 20–21°C, aby uniknąć znużenia na dłuższej trasie.'
      ),
      spokenText: '',
    };
  }

  return {
    level: 0,
    score,
    statusLabel: tr('Favorable', 'Korzystny'),
    headline: tr(
      'Favorable biomet · good driving focus',
      'Biomet korzystny · dobra koncentracja'
    ),
    shortTag: tr('Biomet OK', 'Biomet OK'),
    factorsText: tr(
      `Stable ${c.pressureHpa} hPa · comfortable air`,
      `Stabilne ${c.pressureHpa} hPa · komfortowe warunki`
    ),
    advice: tr(
      'Good biometeorological conditions for focus and reaction time.',
      'Dobre warunki biometeorologiczne — sprzyjają koncentracji i refleksowi.'
    ),
    spokenText: '',
  };
}

