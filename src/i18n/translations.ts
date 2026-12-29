import type {
  RainIntensity,
  RainMinutePoint,
  RoadCondition,
  WeatherCondition,
} from '../types/weather';

/**
 * Automatic English / Polish localization driven by the browser/device language.
 * When the phone or browser language is Polish (pl / pl-PL), the app automatically
 * switches to Polish; otherwise it renders in English.
 */
export function isPolishLocale(): boolean {
  if (typeof navigator === 'undefined') return false;
  const primary = (navigator.languages && navigator.languages[0]) || navigator.language || '';
  return primary.toLowerCase().startsWith('pl');
}

export function getApiLang(): 'pl' | 'en' {
  return isPolishLocale() ? 'pl' : 'en';
}

export function getLocaleTag(): 'pl-PL' | 'en-US' {
  return isPolishLocale() ? 'pl-PL' : 'en-US';
}

export function tr(en: string, pl: string): string {
  return isPolishLocale() ? pl : en;
}

export function translateCondition(condition: WeatherCondition, fallbackEn = ''): string {
  if (!isPolishLocale()) {
    if (fallbackEn) return fallbackEn;
    switch (condition) {
      case 'clear':
        return 'Clear Skies';
      case 'partly-cloudy':
        return 'Partly Cloudy';
      case 'cloudy':
        return 'Overcast';
      case 'drizzle':
        return 'Light Drizzle';
      case 'rain':
        return 'Steady Rain';
      case 'heavy-rain':
        return 'Heavy Rain';
      case 'sleet':
        return 'Rain & Snow';
      case 'snow':
        return 'Snowfall';
      case 'thunderstorm':
        return 'Thunderstorm';
      case 'fog':
        return 'Fog & Mist';
    }
  }
  switch (condition) {
    case 'clear':
      return 'Bezchmurnie';
    case 'partly-cloudy':
      return 'Częściowe zachmurzenie';
    case 'cloudy':
      return 'Pochmurno';
    case 'drizzle':
      return 'Lekka mżawka';
    case 'rain':
      return 'Opady deszczu';
    case 'heavy-rain':
      return 'Silny deszcz';
    case 'sleet':
      return 'Śnieg z deszczem';
    case 'snow':
      return 'Opady śniegu';
    case 'thunderstorm':
      return 'Burza';
    case 'fog':
      return 'Mgła i zamglenia';
  }
}

export function translateRoadCondition(road: RoadCondition | string): string {
  if (!isPolishLocale()) return road;
  switch (road) {
    case 'Dry':
      return 'Sucha';
    case 'Damp':
      return 'Wilgotna';
    case 'Wet':
      return 'Mokra';
    case 'Standing Water':
      return 'Kałuże';
    case 'Slushy':
      return 'Błoto pośniegowe';
    case 'Snowy':
      return 'Zaśnieżona';
    case 'Icy':
      return 'Oblodzona';
    default:
      return road;
  }
}

export function translateWiper(wiper: string): string {
  if (!isPolishLocale()) return wiper;
  switch (wiper) {
    case 'Off':
      return 'Wył.';
    case 'Intermittent':
      return 'Przerywane';
    case 'Normal':
      return 'Normalne';
    case 'High':
      return 'Szybkie';
    default:
      return wiper;
  }
}

export function translateIntensity(intensity: RainIntensity): string {
  if (!isPolishLocale()) {
    switch (intensity) {
      case 'none':
        return 'No rain';
      case 'light':
        return 'Light Rain';
      case 'moderate':
        return 'Moderate Rain';
      case 'heavy':
        return 'Heavy Rain';
    }
  }
  switch (intensity) {
    case 'none':
      return 'Brak opadów';
    case 'light':
      return 'Lekki deszcz';
    case 'moderate':
      return 'Umiark. deszcz';
    case 'heavy':
      return 'Silny deszcz';
  }
}

export function translateVisibilityStatus(visKm: number): string {
  if (visKm < 1.0) return tr('Very Low', 'Bardzo słaba');
  if (visKm < 5) return tr('Reduced', 'Ograniczona');
  if (visKm < 9) return tr('Moderate', 'Umiarkowana');
  return tr('Clear', 'Dobra');
}

export function translateWindDir(dir: string): string {
  if (!isPolishLocale()) return dir;
  return dir
    .replace(/W/g, 'Z')
    .replace(/E/g, 'W')
    .replace(/N/g, 'Pn')
    .replace(/S/g, 'Pd');
}

export function translateDayName(day: string): string {
  if (!isPolishLocale()) return day;
  switch (day) {
    case 'Today':
      return 'Dziś';
    case 'Mon':
      return 'Pon';
    case 'Tue':
      return 'Wt';
    case 'Wed':
      return 'Śr';
    case 'Thu':
      return 'Czw';
    case 'Fri':
      return 'Pt';
    case 'Sat':
      return 'Sob';
    case 'Sun':
      return 'Ndz';
    default:
      return day;
  }
}

export function translateHourLabel(label: string): string {
  if (!isPolishLocale()) return label;
  return label.toLowerCase() === 'now' ? 'Teraz' : label;
}

/** What a daily total in millimetres means, in one word. */
export function rainAmountWord(totalMm: number): string {
  if (totalMm < 0.1) return tr('Dry', 'Sucho');
  if (totalMm < 1) return tr('Almost none', 'Prawie nic');
  if (totalMm < 4) return tr('A little', 'Mało');
  if (totalMm < 10) return tr('Moderate', 'Umiarkowanie');
  if (totalMm < 20) return tr('A lot', 'Dużo');
  return tr('Very much', 'Bardzo dużo');
}

export function translateRainWindow(windowText: string): string {
  if (!isPolishLocale()) return windowText;
  const lower = windowText.toLowerCase();
  if (lower === 'dry all day') return 'Sucho cały dzień';
  if (lower === 'most of day') return 'Większość dnia';
  if (lower === 'showers likely') return 'Możliwe opady';
  if (lower === 'intermittent showers') return 'Przelotne opady';
  if (lower === 'late evening') return 'Późny wieczór';
  if (lower === 'morning') return 'Rano';
  if (lower === 'all evening') return 'Cały wieczór';
  if (lower === 'before sunrise') return 'Przed świtem';
  if (lower === 'evening') return 'Wieczorem';
  if (windowText.startsWith('Around ')) return `Około ${windowText.slice('Around '.length)}`;
  return windowText;
}

export function translateRainHeadline(headline: string): string {
  if (!isPolishLocale()) return headline;
  const lower = headline.toLowerCase();
  if (lower === 'no rain expected this hour') return 'Brak deszczu w tej godzinie';
  if (lower === 'no snow expected this hour') return 'Brak śniegu w tej godzinie';
  if (lower === 'dense fog · low visibility') return 'Gęsta mgła · słaba widoczność';
  if (lower === 'fog · reduced visibility') return 'Mgła · ograniczona widoczność';
  if (lower === 'rain & snow mix possible') return 'Możliwy śnieg z deszczem';
  if (lower === 'steady rain & snow this hour') return 'Ciągły śnieg z deszczem';
  if (lower === 'heavy rain & snow this hour') return 'Silny śnieg z deszczem';
  if (lower === 'light snow flurries possible') return 'Możliwy przelotny śnieg';
  if (lower === 'steady rain for the next hour') return 'Ciągły deszcz przez godzinę';
  if (lower === 'heavy rain for the next hour') return 'Silny deszcz przez godzinę';
  if (lower === 'steady snow for the next hour') return 'Ciągły śnieg przez godzinę';
  if (lower === 'heavy snow for the next hour') return 'Silny śnieg przez godzinę';
  if (lower.startsWith('rain & snow in ')) {
    const mins = headline.slice('Rain & snow in '.length).replace(/\s*min$/i, '');
    return `Śnieg z deszczem za ${mins} min`;
  }
  if (lower.startsWith('rain & snow ending in ')) {
    const mins = headline.slice('Rain & snow ending in '.length).replace(/\s*min$/i, '');
    return `Koniec śniegu z deszczem za ${mins} min`;
  }
  if (lower.startsWith('snow starting in ')) {
    const mins = headline.slice('Snow starting in '.length).replace(/\s*min$/i, '');
    return `Śnieg za ${mins} min`;
  }
  if (lower.startsWith('light snow ending in ')) {
    const mins = headline.slice('Light snow ending in '.length).replace(/\s*min$/i, '');
    return `Koniec śniegu za ${mins} min`;
  }
  if (lower.startsWith('snow ending in ')) {
    const mins = headline.slice('Snow ending in '.length).replace(/\s*min$/i, '');
    return `Koniec śniegu za ${mins} min`;
  }
  if (lower.startsWith('rain starting in ')) {
    const mins = headline.slice('Rain starting in '.length).replace(/\s*min$/i, '');
    return `Deszcz za ${mins} min`;
  }
  if (lower.startsWith('light rain ending in ')) {
    const mins = headline.slice('Light rain ending in '.length).replace(/\s*min$/i, '');
    return `Koniec mżawki za ${mins} min`;
  }
  if (lower.startsWith('rain ending in ')) {
    const mins = headline.slice('Rain ending in '.length).replace(/\s*min$/i, '');
    return `Koniec deszczu za ${mins} min`;
  }
  if (lower.startsWith('heavy downpour in ')) {
    const mins = headline.slice('Heavy downpour in '.length).replace(/\s*min$/i, '');
    return `Ulewa za ${mins} min`;
  }
  return headline;
}

export function translatePlaceType(raw?: string): string {
  if (!raw) return '';
  if (!isPolishLocale()) return raw;
  switch (raw.toLowerCase()) {
    case 'city':
      return 'Miasto';
    case 'town':
      return 'Miasteczko';
    case 'village':
      return 'Wieś';
    case 'airport':
    case 'aerodrome':
      return 'Lotnisko';
    case 'suburb':
    case 'neighbourhood':
      return 'Dzielnica';
    case 'current location':
      return 'Bieżąca lokalizacja';
    default:
      return 'Miejsce';
  }
}

export function deriveLocalizedRainHeadline(
  nowcast: RainMinutePoint[],
  cityName: string,
  condition: WeatherCondition = 'cloudy',
  visibilityKm = 10
): { headline: string; subtext: string } {
  const isSnow = condition === 'snow';
  const isSleet = condition === 'sleet';
  const isFog = condition === 'fog';
  const isDrizzleOrRain =
    condition === 'drizzle' ||
    condition === 'rain' ||
    condition === 'heavy-rain' ||
    condition === 'thunderstorm';
  const current = nowcast[0]?.mmPerHour ?? 0;
  const peakPoint = nowcast.reduce(
    (best, pt) => (pt.mmPerHour > best.mmPerHour ? pt : best),
    nowcast[0]
  );
  const peak = peakPoint?.mmPerHour ?? 0;

  if (peak < 0.08) {
    if (isFog && visibilityKm < 1.0) {
      return {
        headline: tr('Dense fog · low visibility', 'Gęsta mgła · słaba widoczność'),
        subtext: tr(
          `Visibility ${visibilityKm.toFixed(1)} km across ${cityName}; use fog lights and reduce speed.`,
          `Widoczność ${visibilityKm.toFixed(1)} km w ${cityName}; włącz światła przeciwmgłowe i zwolnij.`
        ),
      };
    }
    if (isFog) {
      return {
        headline: tr('Fog · reduced visibility', 'Mgła · ograniczona widoczność'),
        subtext: tr(
          `Visibility ${visibilityKm.toFixed(1)} km across ${cityName}; use dipped headlights and widen distance.`,
          `Widoczność ${visibilityKm.toFixed(1)} km w ${cityName}; włącz światła mijania i zachowaj dystans.`
        ),
      };
    }
    if (isSleet) {
      return {
        headline: tr('Rain & snow mix possible', 'Możliwy śnieg z deszczem'),
        subtext: tr(
          `Wet slush and slick patches possible across ${cityName}.`,
          `Możliwe błoto pośniegowe i śliska nawierzchnia w ${cityName}.`
        ),
      };
    }
    if (isSnow) {
      return {
        headline: tr('Light snow flurries possible', 'Możliwy przelotny śnieg'),
        subtext: tr(
          `Cold conditions across ${cityName}; watch for slick patches.`,
          `Zimowe warunki w ${cityName}; uwaga na śliskie odcinki.`
        ),
      };
    }
    if (isDrizzleOrRain) {
      return {
        headline: tr('Light drizzle this hour', 'Lekka mżawka w tej godzinie'),
        subtext: tr(
          `Damp pavement across ${cityName}; watch for reduced grip.`,
          `Wilgotna nawierzchnia w ${cityName}; zachowaj ostrożność.`
        ),
      };
    }
    return {
      headline: tr('No rain expected this hour', 'Brak deszczu w tej godzinie'),
      subtext: tr(
        `No precipitation expected across ${cityName} for the next 60 minutes.`,
        `Brak opadów w ${cityName} przez najbliższe 60 minut.`
      ),
    };
  }

  if (current < 0.08) {
    const startPt = nowcast.find((p) => p.mmPerHour >= 0.08);
    const startMin = startPt?.minuteOffset ?? 15;
    return {
      headline: isSleet
        ? tr(`Rain & snow in ${startMin} min`, `Śnieg z deszczem za ${startMin} min`)
        : isSnow
        ? tr(`Snow starting in ${startMin} min`, `Śnieg za ${startMin} min`)
        : tr(`Rain starting in ${startMin} min`, `Deszcz za ${startMin} min`),
      subtext: tr(
        `Precipitation peaking at ${peak.toFixed(1)} mm/h around +${peakPoint.minuteOffset}m.`,
        `Maks. opady około ${peak.toFixed(1)} mm/h w okolicach +${peakPoint.minuteOffset}m.`
      ),
    };
  }

  const endPt = nowcast.find((p, idx) => idx > 0 && p.mmPerHour < 0.08);
  if (endPt) {
    if (isSleet) {
      return {
        headline: tr(
          `Rain & snow ending in ${endPt.minuteOffset} min`,
          `Koniec śniegu z deszczem za ${endPt.minuteOffset} min`
        ),
        subtext: tr(
          `Tapering from ${current.toFixed(1)} mm/h; watch for wet slush after +${endPt.minuteOffset}m.`,
          `Opady słabną z ${current.toFixed(1)} mm/h; uwaga na błoto pośniegowe.`
        ),
      };
    }
    if (isSnow) {
      return {
        headline: isPolishLocale()
          ? `Koniec śniegu za ${endPt.minuteOffset} min`
          : `${current >= 1.5 ? 'Snow' : 'Light snow'} ending in ${endPt.minuteOffset} min`,
        subtext: tr(
          `Tapering from ${current.toFixed(1)} mm/h; easing after +${endPt.minuteOffset}m.`,
          `Opady słabną z ${current.toFixed(1)} mm/h; spokojniej po +${endPt.minuteOffset}m.`
        ),
      };
    }
    return {
      headline: isPolishLocale()
        ? `${current >= 2.2 ? 'Koniec deszczu' : 'Koniec mżawki'} za ${endPt.minuteOffset} min`
        : `${current >= 2.2 ? 'Rain' : 'Light rain'} ending in ${endPt.minuteOffset} min`,
      subtext: tr(
        `Tapering from ${current.toFixed(1)} mm/h; drier pavement expected after +${endPt.minuteOffset}m.`,
        `Słabnie z ${current.toFixed(1)} mm/h; suchsze drogi po +${endPt.minuteOffset}m.`
      ),
    };
  }

  if (isSleet) {
    return {
      headline:
        peak >= 3.5
          ? tr('Heavy rain & snow this hour', 'Silny śnieg z deszczem')
          : tr('Steady rain & snow this hour', 'Ciągły śnieg z deszczem'),
      subtext: tr(
        `Mixed sleet peaking around ${peak.toFixed(1)} mm/h across ${cityName}.`,
        `Opady mieszane do ${peak.toFixed(1)} mm/h w ${cityName}; śliska nawierzchnia.`
      ),
    };
  }

  if (isSnow) {
    return {
      headline:
        peak >= 3.5
          ? tr('Heavy snow for the next hour', 'Silny śnieg przez godzinę')
          : tr('Steady snow for the next hour', 'Ciągły śnieg przez godzinę'),
      subtext: tr(
        `Continuous snowfall peaking around ${peak.toFixed(1)} mm/h across ${cityName}.`,
        `Ciągłe opady śniegu do ${peak.toFixed(1)} mm/h w ${cityName}.`
      ),
    };
  }

  return {
    headline:
      peak >= 6.5
        ? tr('Heavy rain for the next hour', 'Silny deszcz przez godzinę')
        : tr('Steady rain for the next hour', 'Ciągły deszcz przez godzinę'),
    subtext: tr(
      `Continuous rainfall peaking around ${peak.toFixed(1)} mm/h across ${cityName}.`,
      `Ciągłe opady do ${peak.toFixed(1)} mm/h w ${cityName}.`
    ),
  };
}

export function deriveLocalizedDrivingAdvisory(
  road: RoadCondition,
  visKm: number,
  gustKmh: number,
  tempC: number,
  condition: WeatherCondition = 'cloudy'
): string {
  if (road === 'Icy') {
    return tr(
      'Icy road surface; watch for black ice on bridges and reduce speed.',
      'Oblodzona nawierzchnia; uwaga na gołoledź na mostach, zwolnij.'
    );
  }
  if (condition === 'sleet' || road === 'Slushy') {
    return tr(
      'Rain & snow mix with wet slush; high skid risk, slow down and keep extra distance.',
      'Śnieg z deszczem i błoto pośniegowe; wysokie ryzyko poślizgu, zwolnij i zachowaj dystans.'
    );
  }
  if (condition === 'fog' && tempC <= 0) {
    return tr(
      `Freezing fog (${visKm.toFixed(1)} km vis); use fog lights and watch for black ice.`,
      `Marznąca mgła (widoczność ${visKm.toFixed(1)} km); użyj świateł przeciwmgłowych, uwaga na gołoledź.`
    );
  }
  if (condition === 'fog' && visKm < 1.0) {
    return tr(
      `Dense fog (${visKm.toFixed(1)} km vis); use fog lights, slow down and widen distance.`,
      `Gęsta mgła (widoczność ${visKm.toFixed(1)} km); włącz światła przeciwmgłowe, zwolnij i zachowaj odstęp.`
    );
  }
  if (condition === 'fog') {
    return tr(
      `Fog & mist (${visKm.toFixed(1)} km vis); use dipped headlights and watch for slowdowns.`,
      `Mgła i zamglenia (widoczność ${visKm.toFixed(1)} km); włącz światła mijania i zachowaj dystans.`
    );
  }
  if (road === 'Snowy') {
    return tr(
      'Snow-covered roads; reduce speed and allow longer braking distance.',
      'Zaśnieżona nawierzchnia; zwolnij i zachowaj duży odstęp przy hamowaniu.'
    );
  }
  if (tempC <= 1 && road !== 'Dry') {
    return tr(
      'Near-freezing wet roads; watch for black ice on bridges and overpasses.',
      'Mokra droga blisko 0°C; uwaga na gołoledź na mostach i wiaduktach.'
    );
  }
  if (road === 'Standing Water') {
    return tr(
      'Heavy spray and pooling risk; reduce expressway speed to avoid hydroplaning.',
      'Dużo wody na jezdni i ryzyko aquaplaningu; zwolnij na trasie.'
    );
  }
  if (visKm < 1.0) {
    return tr(
      `Very low visibility (${visKm.toFixed(1)} km); use fog lights and reduce speed.`,
      `Bardzo słaba widoczność (${visKm.toFixed(1)} km); włącz światła przeciwmgłowe i zwolnij.`
    );
  }
  if (visKm < 3.5) {
    return tr(
      `Reduced visibility (${visKm.toFixed(1)} km); use dipped headlights and widen following distance.`,
      `Ograniczona widoczność (${visKm.toFixed(1)} km); włącz światła mijania i zachowaj dystans.`
    );
  }
  if (gustKmh >= 45) {
    return tr(
      `Strong crosswind gusts up to ${Math.round(gustKmh)} km/h on bridges and open highways.`,
      `Silne podmuchy wiatru do ${Math.round(gustKmh)} km/h na mostach i otwartych odcinkach.`
    );
  }
  if (road === 'Wet') {
    return tr(
      'Wet tarmac with moderate tire spray; allow extra braking distance.',
      'Mokry asfalt; zachowaj większy odstęp przy hamowaniu.'
    );
  }
  if (road === 'Damp' && tempC <= 2) {
    return tr(
      'Damp road near freezing; watch for slick patches on bridges.',
      'Wilgotna nawierzchnia blisko 0°C; uwaga na lokalną śliskość i mosty.'
    );
  }
  if (
    road === 'Damp' &&
    condition !== 'drizzle' &&
    condition !== 'rain' &&
    condition !== 'heavy-rain' &&
    condition !== 'thunderstorm'
  ) {
    return tr(
      'Damp road surface after recent precipitation; allow extra braking distance.',
      'Wilgotna nawierzchnia po wcześniejszych opadach; zachowaj ostrożność.'
    );
  }
  if (road === 'Damp') {
    return tr(
      'Slightly slick surface markings; drive with care.',
      'Lekko śliska nawierzchnia; zachowaj ostrożność.'
    );
  }
  return tr(
    'Good driving visibility and dry road surface along main routes.',
    'Dobra widoczność i sucha nawierzchnia na głównych trasach.'
  );
}

export function cleanRegionName(raw: string): string {
  const trimmed = raw.trim();
  if (!trimmed) return trimmed;
  const stripped = trimmed.replace(/^(?:wojew[oó]dztwo|woj\.?)\s+/i, '').trim();
  if (!stripped) return trimmed;
  return stripped.charAt(0).toUpperCase() + stripped.slice(1);
}
