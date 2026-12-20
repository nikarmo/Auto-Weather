import type { UnitSystem, WeatherCityData } from '../types/weather';
import { formatDistance, formatRainRate, formatSpeed, formatTemp } from '../data/weatherData';
import { tr, translateRoadCondition } from '../i18n/translations';
import {
  computeDriverBiometAdvice,
  computeStormHailAdvice,
  computeSunGlareAdvice,
} from './driverInsights';

export interface VoiceAlertPrefs {
  enabled: boolean;
  rainStorm: boolean;
  roadWind: boolean;
  biometSmog: boolean;
}

export interface WebInDriveAlert {
  id: string;
  severity: 1 | 2 | 3;
  category: 'rainStorm' | 'roadWind' | 'biometSmog';
  title: string;
  detail: string;
  spokenText: string;
}

const STORAGE_KEY = 'aa_voice_alert_prefs_v1';

export const DEFAULT_VOICE_ALERT_PREFS: VoiceAlertPrefs = {
  enabled: true,
  rainStorm: true,
  roadWind: true,
  biometSmog: true,
};

export function loadVoiceAlertPrefs(): VoiceAlertPrefs {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return { ...DEFAULT_VOICE_ALERT_PREFS };
    const parsed = JSON.parse(raw) as Partial<VoiceAlertPrefs>;
    return {
      enabled: parsed.enabled ?? true,
      rainStorm: parsed.rainStorm ?? true,
      roadWind: parsed.roadWind ?? true,
      biometSmog: parsed.biometSmog ?? true,
    };
  } catch {
    return { ...DEFAULT_VOICE_ALERT_PREFS };
  }
}

export function saveVoiceAlertPrefs(prefs: VoiceAlertPrefs): void {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(prefs));
  } catch {
    // ignore storage quota errors
  }
}

export function speakTtsAlert(text: string): boolean {
  if (typeof window === 'undefined' || !('speechSynthesis' in window)) {
    return false;
  }
  const clean = text.trim();
  if (!clean) return false;
  try {
    window.speechSynthesis.cancel();
    const utter = new SpeechSynthesisUtterance(clean);
    const langCode = tr('en-US', 'pl-PL');
    utter.lang = langCode;
    utter.rate = 1.02;
    utter.pitch = 1.0;
    const voices = window.speechSynthesis.getVoices();
    const match =
      voices.find((v) => v.lang.toLowerCase().startsWith(langCode.slice(0, 2))) ??
      voices.find((v) => v.lang.toLowerCase() === langCode.toLowerCase());
    if (match) {
      utter.voice = match;
    }
    window.speechSynthesis.speak(utter);
    return true;
  } catch {
    return false;
  }
}

export function stopTtsAlert(): void {
  if (typeof window === 'undefined' || !('speechSynthesis' in window)) return;
  try {
    window.speechSynthesis.cancel();
  } catch {
    // ignore
  }
}

/**
 * Mirrors MockWeatherRepository.evaluateInDriveSafetyAlert 1:1 for the Android Auto web simulator.
 */
export function evaluateWebInDriveAlert(
  city: WeatherCityData,
  units: UnitSystem,
  headingDeg: number | null,
  prefs: VoiceAlertPrefs
): WebInDriveAlert | null {
  const c = city.current;

  // 1. Active IMGW severe weather warning
  const topImgw = (city.imgwWarnings ?? []).reduce(
    (best, w) => (!best || w.level > best.level ? w : best),
    null as NonNullable<WeatherCityData['imgwWarnings']>[number] | null
  );
  if (topImgw && prefs.rainStorm) {
    return {
      id: `imgw:${city.id}:${topImgw.id || topImgw.event}`,
      severity: topImgw.level,
      category: 'rainStorm',
      title: `IMGW ${topImgw.level}° · ${topImgw.event}`,
      detail: topImgw.validToShort
        ? tr(`${city.name} · valid until ${topImgw.validToShort}`, `${city.name} · ważne do ${topImgw.validToShort}`)
        : city.name,
      spokenText: tr(
        `Weather warning level ${topImgw.level} for ${city.name}: ${topImgw.event}.`,
        `Uwaga, ostrzeżenie IMGW ${topImgw.level} stopnia dla ${city.name}: ${topImgw.event}.`
      ),
    };
  }

  // 2. Storm / Hail CAPE alert
  if (prefs.rainStorm) {
    const storm = computeStormHailAdvice(city);
    if (storm) {
      return {
        id: `storm:${city.id}:${storm.level}`,
        severity: storm.level >= 2 ? 3 : 2,
        category: 'rainStorm',
        title: storm.headline,
        detail: `${city.name} · ${storm.detail}`,
        spokenText:
          storm.level >= 2
            ? tr(
                `Severe thunderstorm and hail risk near ${city.name}. Consider seeking covered shelter.`,
                `Uwaga, silna burza i ryzyko gradu w okolicy ${city.name}. Rozważ postój pod zadaszeniem.`
              )
            : tr(
                `Thunderstorm activity near ${city.name}. Watch for sudden heavy rain and gusts.`,
                `Uwaga, aktywność burzowa w okolicy ${city.name}. Uważaj na nagłe ulewy i szkwały.`
              ),
      };
    }
  }

  // 3. Freezing / black-ice road risk
  const slickNearZero =
    c.tempC <= 1 &&
    (c.roadCondition === 'Icy' ||
      c.roadCondition === 'Slushy' ||
      c.roadCondition === 'Wet' ||
      c.roadCondition === 'Damp' ||
      c.roadCondition === 'Standing Water');
  if (slickNearZero && prefs.roadWind) {
    const tempTxt = formatTemp(c.tempC, units);
    const roadTxt = translateRoadCondition(c.roadCondition);
    return {
      id: `ice:${city.id}`,
      severity: 2,
      category: 'roadWind',
      title: tr(`Black Ice Risk · ${tempTxt}`, `Ryzyko gołoledzi · ${tempTxt}`),
      detail: tr(
        `${roadTxt} road in ${city.name} — watch bridges & ramps`,
        `Nawierzchnia: ${roadTxt} (${city.name}) — uwaga na mostach`
      ),
      spokenText: tr(
        `Caution, ${tempTxt} with ${roadTxt} road in ${city.name}. Watch for black ice on bridges.`,
        `Uwaga, ${tempTxt} i nawierzchnia ${roadTxt} w ${city.name}. Możliwa gołoledź na mostach.`
      ),
    };
  }

  // 4. Approaching rain in 5–20 min
  if (prefs.rainStorm && c.rainRateMmH < 0.4) {
    const incoming = city.nowcast60m.find(
      (pt) => pt.minuteOffset >= 5 && pt.minuteOffset <= 20 && (pt.mmPerHour >= 1.2 || pt.probability >= 70)
    );
    if (incoming) {
      const rateTxt = formatRainRate(incoming.mmPerHour, units);
      return {
        id: `rain:${city.id}`,
        severity: 1,
        category: 'rainStorm',
        title: tr(`Rain in ${incoming.minuteOffset} min`, `Opady za ${incoming.minuteOffset} min`),
        detail: tr(`${city.name} · up to ${rateTxt} approaching`, `${city.name} · nadciąga opad do ${rateTxt}`),
        spokenText: tr(
          `Rain arriving in ${incoming.minuteOffset} minutes near ${city.name}.`,
          `Uwaga, za ${incoming.minuteOffset} minut spodziewane opady w okolicy ${city.name}.`
        ),
      };
    }
  }

  // 5. Dense fog (< 0.8 km)
  if (prefs.roadWind && c.visibilityKm < 0.8) {
    const visTxt = formatDistance(c.visibilityKm, units);
    return {
      id: `fog:${city.id}`,
      severity: 2,
      category: 'roadWind',
      title: tr(`Dense Fog · ${visTxt}`, `Gęsta mgła · ${visTxt}`),
      detail: tr(
        `${city.name} · reduce speed and use fog lights`,
        `${city.name} · zwolnij i włącz światła przeciwmgłowe`
      ),
      spokenText: tr(
        `Caution, dense fog near ${city.name}, visibility ${visTxt}.`,
        `Uwaga, gęsta mgła w okolicy ${city.name}, widoczność ${visTxt}.`
      ),
    };
  }

  // 6. Strong crosswind gusts >= 55 km/h
  if (prefs.roadWind && c.windGustKmh >= 55) {
    const gustTxt = formatSpeed(c.windGustKmh, units);
    return {
      id: `wind:${city.id}`,
      severity: 1,
      category: 'roadWind',
      title: tr(`Strong Crosswind · ${gustTxt}`, `Silny wiatr boczny · ${gustTxt}`),
      detail: tr(
        `${city.name} · keep firm grip on bridges & open roads`,
        `${city.name} · uwaga na mostach i otwartych odcinkach`
      ),
      spokenText: tr(
        `Caution, strong crosswind gusts up to ${gustTxt} near ${city.name}.`,
        `Uwaga, silne podmuchy wiatru bocznego do ${gustTxt} w okolicy ${city.name}.`
      ),
    };
  }

  // 7. Severe smog -> cabin recirculation
  const aq = city.airQuality;
  if (prefs.biometSmog && aq && (aq.level >= 3 || (aq.pm25 ?? 0) >= 50 || (aq.pm10 ?? 0) >= 80)) {
    const pmPart = aq.pm25 != null ? `PM2.5 ${Math.round(aq.pm25)} µg/m³` : tr(aq.labelEn, aq.labelPl);
    return {
      id: `smog:${city.id}`,
      severity: 1,
      category: 'biometSmog',
      title: tr('Smog · Recirculate Air', 'Smog · Włącz obieg zamknięty'),
      detail: `${city.name} · ${pmPart}`,
      spokenText: tr(
        `Poor air quality near ${city.name}. Switch cabin air to recirculation mode.`,
        `Uwaga, słaba jakość powietrza w okolicy ${city.name}. Włącz obieg zamknięty w kabinie.`
      ),
    };
  }

  // 8. Low sun glare straight ahead
  if (prefs.biometSmog) {
    const glare = computeSunGlareAdvice(city, headingDeg);
    if (glare?.isActiveGlare) {
      return {
        id: `sunglare:${city.id}`,
        severity: 1,
        category: 'biometSmog',
        title: glare.shortTag,
        detail: glare.detail,
        spokenText: tr(
          `Low sun glare straight ahead from the ${glare.compassLabel}. Lower your sun visor.`,
          `Uwaga, niskie oślepiające słońce prosto przed maską. Opuść osłonę przeciwsłoneczną.`
        ),
      };
    }
  }

  // 9. Unfavorable Biomet / Driver Fatigue risk
  if (prefs.biometSmog) {
    const biomet = computeDriverBiometAdvice(city, units);
    if (biomet.level >= 2 && biomet.spokenText) {
      return {
        id: `biomet:${city.id}`,
        severity: 1,
        category: 'biometSmog',
        title: biomet.shortTag,
        detail: `${city.name} · ${biomet.factorsText}`,
        spokenText: biomet.spokenText,
      };
    }
  }

  return null;
}

/**
 * Builds a live or realistic sample voice alert so drivers can test TTS volume & voice instantly.
 */
export function buildSampleVoiceAlert(
  city: WeatherCityData,
  units: UnitSystem,
  headingDeg: number | null,
  prefs: VoiceAlertPrefs
): WebInDriveAlert {
  const live = evaluateWebInDriveAlert(city, units, headingDeg, prefs);
  if (live) return live;

  const biomet = computeDriverBiometAdvice(city, units);
  const tempTxt = formatTemp(city.current.tempC, units);
  const roadTxt = translateRoadCondition(city.current.roadCondition);
  return {
    id: `sample:${city.id}:${Date.now()}`,
    severity: 1,
    category: 'rainStorm',
    title: tr(`Voice Alerts Active · ${city.name}`, `Alerty głosowe aktywne · ${city.name}`),
    detail: `${tempTxt} · ${tr('Road', 'Droga')}: ${roadTxt} · ${biomet.shortTag}`,
    spokenText: tr(
      `Auto Weather voice alert test for ${city.name}. ${tempTxt}, ${roadTxt} road, ${biomet.statusLabel} biomet. Drive safely.`,
      `Test alertów głosowych dla ${city.name}. Temperatura ${tempTxt}, nawierzchnia ${roadTxt}, biomet ${biomet.statusLabel.toLowerCase()}. Szerokiej drogi.`
    ),
  };
}
