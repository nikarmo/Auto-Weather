import type {
  RainIntensity,
  RainMinutePoint,
  UnitSystem,
  WeatherCityData,
  WeatherCondition,
} from '../types/weather';

export function classifyRainIntensity(mmPerHour: number): RainIntensity {
  if (mmPerHour < 0.08) return 'none';
  if (mmPerHour < 2.2) return 'light';
  if (mmPerHour < 6.5) return 'moderate';
  return 'heavy';
}

export function getWiperForRain(
  mmPerHour: number,
  condition?: WeatherCondition
): 'Off' | 'Intermittent' | 'Normal' | 'High' {
  const byRate: 'Off' | 'Intermittent' | 'Normal' | 'High' =
    mmPerHour >= 6.5 ? 'High' : mmPerHour >= 2.2 ? 'Normal' : mmPerHour >= 0.08 ? 'Intermittent' : 'Off';
  if (condition === 'heavy-rain' || condition === 'thunderstorm') {
    return byRate === 'High' ? 'High' : 'Normal';
  }
  if (condition === 'drizzle' || condition === 'rain' || condition === 'sleet' || condition === 'snow') {
    return byRate === 'Off' ? 'Intermittent' : byRate;
  }
  return byRate;
}

export function formatTemp(tempC: number, units: UnitSystem): string {
  const val = units === 'imperial' ? (tempC * 9) / 5 + 32 : tempC;
  return `${Math.round(val)}°`;
}

export function formatTempValue(tempC: number, units: UnitSystem): number {
  return Math.round(units === 'imperial' ? (tempC * 9) / 5 + 32 : tempC);
}

export function formatRainRate(mmPerHour: number, units: UnitSystem): string {
  if (units === 'imperial') {
    const inches = mmPerHour / 25.4;
    return `${inches.toFixed(2)} in/h`;
  }
  return `${mmPerHour.toFixed(1)} mm/h`;
}

export function formatRainAmount(mm: number, units: UnitSystem): string {
  if (units === 'imperial') {
    const inches = mm / 25.4;
    return `${inches.toFixed(2)} in`;
  }
  return `${mm.toFixed(1)} mm`;
}

/** A daily total for a chart bar: whole millimetres, empty when it stays dry. */
export function formatRainBar(mm: number, units: UnitSystem): string {
  if (mm < 0.1) return '';
  if (units === 'imperial') return mm < 2.54 ? '<0.1 in' : `${(mm / 25.4).toFixed(1)} in`;
  return mm < 1 ? '<1 mm' : `${Math.round(mm)} mm`;
}

export function formatSpeed(kmh: number, units: UnitSystem): string {
  if (units === 'imperial') {
    return `${Math.round(kmh * 0.621371)} mph`;
  }
  return `${Math.round(kmh)} km/h`;
}

export function formatDistance(km: number, units: UnitSystem): string {
  if (units === 'imperial') {
    return `${(km * 0.621371).toFixed(1)} mi`;
  }
  return `${km.toFixed(1)} km`;
}

function buildNowcast(rates: number[], probs: number[]): RainMinutePoint[] {
  return rates.map((mmPerHour, index) => {
    const minuteOffset = index * 5;
    return {
      minuteOffset,
      label: minuteOffset === 0 ? 'Now' : `+${minuteOffset}m`,
      mmPerHour,
      probability: probs[index] ?? 0,
      intensity: classifyRainIntensity(mmPerHour),
    };
  });
}

export const INITIAL_CITIES: WeatherCityData[] = [
  {
    id: 'seattle',
    name: 'Seattle',
    region: 'Washington',
    country: 'United States',
    routeCorridor: 'I-5 North · Downtown Corridor',
    coordinates: { lat: 47.6062, lng: -122.3321 },
    localTimeLabel: '11:20 AM',
    current: {
      tempC: 11,
      feelsLikeC: 9,
      highC: 13,
      lowC: 7,
      condition: 'rain',
      conditionLabel: 'Rain Approaching',
      humidity: 86,
      dewPointC: 8,
      windKmh: 24,
      windGustKmh: 36,
      windDirection: 'SW',
      windDeg: 225,
      visibilityKm: 6.4,
      pressureHpa: 1006,
      uvIndex: 1,
      rainRateMmH: 0.4,
      rainSummaryHeadline: 'Rain starting in 15 min',
      rainSummarySubtext: 'Moderate rainfall peaking at 6.8 mm/h along I-5 between +25m and +45m.',
      roadCondition: 'Wet',
      wiperRecommendation: 'Normal',
      drivingAdvisory: 'Expect spray on expressway lanes; allow extra following distance past Mercer St.',
    },
    nowcast60m: buildNowcast(
      [0.0, 0.0, 0.2, 1.4, 3.2, 5.4, 6.8, 6.4, 5.1, 3.9, 2.8, 1.9, 1.2],
      [15, 25, 45, 72, 85, 92, 95, 94, 88, 82, 74, 66, 58]
    ),
    hourly: [
      { time: 'Now', tempC: 11, condition: 'drizzle', rainChance: 65, rainMm: 0.8, windKmh: 24 },
      { time: '12:00', tempC: 11, condition: 'rain', rainChance: 95, rainMm: 4.9, windKmh: 28 },
      { time: '13:00', tempC: 12, condition: 'heavy-rain', rainChance: 90, rainMm: 6.2, windKmh: 30 },
      { time: '14:00', tempC: 12, condition: 'rain', rainChance: 80, rainMm: 3.1, windKmh: 26 },
      { time: '15:00', tempC: 13, condition: 'drizzle', rainChance: 55, rainMm: 1.0, windKmh: 20 },
      { time: '16:00', tempC: 12, condition: 'cloudy', rainChance: 35, rainMm: 0.2, windKmh: 18 },
      { time: '17:00', tempC: 11, condition: 'cloudy', rainChance: 30, rainMm: 0.0, windKmh: 16 },
      { time: '18:00', tempC: 10, condition: 'drizzle', rainChance: 45, rainMm: 0.5, windKmh: 15 },
      { time: '19:00', tempC: 9, condition: 'rain', rainChance: 70, rainMm: 2.3, windKmh: 19 },
      { time: '20:00', tempC: 9, condition: 'rain', rainChance: 75, rainMm: 2.8, windKmh: 21 },
      { time: '21:00', tempC: 8, condition: 'drizzle', rainChance: 50, rainMm: 0.7, windKmh: 17 },
      { time: '22:00', tempC: 8, condition: 'cloudy', rainChance: 25, rainMm: 0.0, windKmh: 14 },
    ],
    daily: [
      { day: 'Today', date: 'Dec 3', condition: 'rain', conditionLabel: 'Afternoon Rain', lowC: 7, highC: 13, rainChance: 95, rainTotalMm: 18.4, rainWindow: '11:30 – 15:30', windKmh: 28 },
      { day: 'Fri', date: 'Dec 4', condition: 'heavy-rain', conditionLabel: 'Heavy Showers', lowC: 6, highC: 11, rainChance: 90, rainTotalMm: 24.2, rainWindow: '08:00 – 17:00', windKmh: 34 },
      { day: 'Sat', date: 'Dec 5', condition: 'drizzle', conditionLabel: 'Morning Drizzle', lowC: 5, highC: 10, rainChance: 55, rainTotalMm: 4.1, rainWindow: '06:00 – 10:30', windKmh: 16 },
      { day: 'Sun', date: 'Dec 6', condition: 'partly-cloudy', conditionLabel: 'Partly Cloudy', lowC: 4, highC: 11, rainChance: 15, rainTotalMm: 0.0, rainWindow: 'Dry all day', windKmh: 12 },
      { day: 'Mon', date: 'Dec 7', condition: 'cloudy', conditionLabel: 'Overcast', lowC: 6, highC: 12, rainChance: 30, rainTotalMm: 0.8, rainWindow: 'Late evening', windKmh: 18 },
      { day: 'Tue', date: 'Dec 8', condition: 'rain', conditionLabel: 'Steady Rain', lowC: 7, highC: 11, rainChance: 85, rainTotalMm: 15.6, rainWindow: '10:00 – 20:00', windKmh: 26 },
      { day: 'Wed', date: 'Dec 9', condition: 'partly-cloudy', conditionLabel: 'Clearing Skies', lowC: 5, highC: 12, rainChance: 20, rainTotalMm: 0.4, rainWindow: 'Brief AM mist', windKmh: 14 },
    ],
    radarCells: [
      { id: 'sea-1', x: -0.36, y: 0.28, vx: 0.72, vy: -0.52, radiusX: 0.42, radiusY: 0.28, rotation: -0.45, intensity: 0.88 },
      { id: 'sea-2', x: -0.68, y: 0.56, vx: 0.70, vy: -0.50, radiusX: 0.46, radiusY: 0.30, rotation: -0.38, intensity: 0.68 },
      { id: 'sea-3', x: -0.15, y: 0.62, vx: 0.65, vy: -0.48, radiusX: 0.32, radiusY: 0.22, rotation: -0.25, intensity: 0.52 },
      { id: 'sea-4', x: 0.48, y: -0.45, vx: 0.68, vy: -0.46, radiusX: 0.28, radiusY: 0.22, rotation: -0.55, intensity: 0.42 },
    ],
    mapRoads: [
      { label: 'I-5', isPrimary: true, points: [[-0.08, -1.0], [-0.02, -0.4], [0.0, 0.0], [0.06, 0.45], [0.14, 1.0]] },
      { label: 'I-90', isPrimary: true, points: [[-0.02, 0.14], [0.38, 0.18], [0.74, 0.26], [1.0, 0.34]] },
      { label: 'SR-520', isPrimary: false, points: [[-0.01, -0.18], [0.42, -0.22], [0.95, -0.35]] },
      { label: 'I-405', isPrimary: false, points: [[0.52, -1.0], [0.58, -0.35], [0.56, 0.22], [0.42, 0.98]] },
      { label: 'SR-99', isPrimary: false, points: [[-0.24, -0.98], [-0.15, -0.25], [-0.14, 0.35], [-0.08, 0.98]] },
    ],
    waterPolygon: [
      [-1.0, -1.0], [-0.36, -1.0], [-0.32, -0.58], [-0.42, -0.28],
      [-0.26, 0.05], [-0.38, 0.35], [-0.28, 0.72], [-0.46, 1.0], [-1.0, 1.0],
    ],
  },
  {
    id: 'london',
    name: 'London',
    region: 'Greater London',
    country: 'United Kingdom',
    routeCorridor: 'A40 Westway · Central Ring',
    coordinates: { lat: 51.5072, lng: -0.1276 },
    localTimeLabel: '7:20 PM',
    current: {
      tempC: 9,
      feelsLikeC: 7,
      highC: 11,
      lowC: 6,
      condition: 'drizzle',
      conditionLabel: 'Light Rain Clearing',
      humidity: 88,
      dewPointC: 7,
      windKmh: 19,
      windGustKmh: 28,
      windDirection: 'W',
      windDeg: 270,
      visibilityKm: 7.8,
      pressureHpa: 1012,
      uvIndex: 0,
      rainRateMmH: 1.8,
      rainSummaryHeadline: 'Light rain ending in 25 min',
      rainSummarySubtext: 'Steady drizzle tapering off by +25m; dry roads expected across Greater London afterward.',
      roadCondition: 'Damp',
      wiperRecommendation: 'Intermittent',
      drivingAdvisory: 'Damp tarmac and evening headlight glare near Thames bridges; visibility improving.',
    },
    nowcast60m: buildNowcast(
      [1.8, 1.6, 1.3, 0.9, 0.5, 0.2, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0],
      [85, 80, 72, 58, 40, 22, 12, 10, 8, 8, 5, 5, 5]
    ),
    hourly: [
      { time: 'Now', tempC: 9, condition: 'drizzle', rainChance: 85, rainMm: 1.4, windKmh: 19 },
      { time: '20:00', tempC: 9, condition: 'cloudy', rainChance: 25, rainMm: 0.1, windKmh: 16 },
      { time: '21:00', tempC: 8, condition: 'cloudy', rainChance: 15, rainMm: 0.0, windKmh: 14 },
      { time: '22:00', tempC: 8, condition: 'partly-cloudy', rainChance: 10, rainMm: 0.0, windKmh: 13 },
      { time: '23:00', tempC: 7, condition: 'partly-cloudy', rainChance: 10, rainMm: 0.0, windKmh: 12 },
      { time: '00:00', tempC: 7, condition: 'fog', rainChance: 15, rainMm: 0.0, windKmh: 10 },
      { time: '01:00', tempC: 6, condition: 'fog', rainChance: 20, rainMm: 0.0, windKmh: 9 },
      { time: '02:00', tempC: 6, condition: 'cloudy', rainChance: 20, rainMm: 0.0, windKmh: 11 },
      { time: '03:00', tempC: 6, condition: 'cloudy', rainChance: 25, rainMm: 0.0, windKmh: 12 },
      { time: '04:00', tempC: 6, condition: 'drizzle', rainChance: 40, rainMm: 0.4, windKmh: 15 },
      { time: '05:00', tempC: 7, condition: 'drizzle', rainChance: 50, rainMm: 0.6, windKmh: 17 },
      { time: '06:00', tempC: 7, condition: 'cloudy', rainChance: 30, rainMm: 0.1, windKmh: 16 },
    ],
    daily: [
      { day: 'Today', date: 'Dec 3', condition: 'drizzle', conditionLabel: 'Evening Drizzle', lowC: 6, highC: 11, rainChance: 85, rainTotalMm: 5.2, rainWindow: 'Ending 19:45', windKmh: 19 },
      { day: 'Fri', date: 'Dec 4', condition: 'cloudy', conditionLabel: 'Cloudy & Mild', lowC: 7, highC: 12, rainChance: 30, rainTotalMm: 0.9, rainWindow: 'Brief AM mist', windKmh: 18 },
      { day: 'Sat', date: 'Dec 5', condition: 'rain', conditionLabel: 'Passing Showers', lowC: 5, highC: 10, rainChance: 75, rainTotalMm: 8.6, rainWindow: '13:00 – 18:00', windKmh: 24 },
      { day: 'Sun', date: 'Dec 6', condition: 'partly-cloudy', conditionLabel: 'Bright Spells', lowC: 4, highC: 9, rainChance: 15, rainTotalMm: 0.0, rainWindow: 'Dry all day', windKmh: 14 },
      { day: 'Mon', date: 'Dec 7', condition: 'fog', conditionLabel: 'Morning Mist', lowC: 3, highC: 8, rainChance: 20, rainTotalMm: 0.2, rainWindow: 'Patchy fog AM', windKmh: 10 },
      { day: 'Tue', date: 'Dec 8', condition: 'rain', conditionLabel: 'Rainy Afternoon', lowC: 6, highC: 11, rainChance: 80, rainTotalMm: 11.4, rainWindow: '12:00 – 19:00', windKmh: 27 },
      { day: 'Wed', date: 'Dec 9', condition: 'partly-cloudy', conditionLabel: 'Cool & Clear', lowC: 4, highC: 9, rainChance: 10, rainTotalMm: 0.0, rainWindow: 'Dry all day', windKmh: 15 },
    ],
    radarCells: [
      { id: 'lon-1', x: 0.06, y: -0.04, vx: 0.84, vy: -0.14, radiusX: 0.44, radiusY: 0.32, rotation: 0.12, intensity: 0.48 },
      { id: 'lon-2', x: 0.46, y: 0.22, vx: 0.82, vy: -0.10, radiusX: 0.36, radiusY: 0.25, rotation: 0.2, intensity: 0.62 },
      { id: 'lon-3', x: -0.82, y: -0.45, vx: 0.78, vy: -0.12, radiusX: 0.26, radiusY: 0.18, rotation: 0.05, intensity: 0.34 },
    ],
    mapRoads: [
      { label: 'M25', isPrimary: true, points: [[-0.78, -0.52], [0.0, -0.78], [0.76, -0.48], [0.82, 0.28], [0.12, 0.76], [-0.74, 0.42], [-0.78, -0.52]] },
      { label: 'A40', isPrimary: true, points: [[-1.0, -0.18], [-0.35, -0.06], [0.0, 0.0], [0.55, -0.02], [1.0, -0.12]] },
      { label: 'M4', isPrimary: false, points: [[-1.0, 0.24], [-0.42, 0.16], [0.0, 0.06]] },
      { label: 'A2', isPrimary: false, points: [[0.0, 0.06], [0.46, 0.26], [1.0, 0.56]] },
      { label: 'M1', isPrimary: false, points: [[-0.22, -1.0], [-0.14, -0.46], [-0.04, -0.04]] },
    ],
    waterPolygon: [
      [-1.0, 0.14], [-0.52, 0.12], [-0.18, 0.06], [0.16, 0.08],
      [0.52, 0.04], [1.0, 0.10], [1.0, 0.17], [0.52, 0.11],
      [0.16, 0.14], [-0.18, 0.12], [-0.52, 0.18], [-1.0, 0.20],
    ],
  },
  {
    id: 'tokyo',
    name: 'Tokyo',
    region: 'Kanto',
    country: 'Japan',
    routeCorridor: 'Shuto Expy Bayshore · Shibuya',
    coordinates: { lat: 35.6762, lng: 139.6503 },
    localTimeLabel: '4:20 AM',
    current: {
      tempC: 15,
      feelsLikeC: 14,
      highC: 18,
      lowC: 12,
      condition: 'thunderstorm',
      conditionLabel: 'Heavy Squall Ahead',
      humidity: 91,
      dewPointC: 13,
      windKmh: 38,
      windGustKmh: 54,
      windDirection: 'SSE',
      windDeg: 155,
      visibilityKm: 3.2,
      pressureHpa: 998,
      uvIndex: 0,
      rainRateMmH: 3.6,
      rainSummaryHeadline: 'Heavy downpour in 30 min',
      rainSummarySubtext: 'Intense coastal rain core up to 11.4 mm/h crossing Tokyo Bay with 54 km/h gusts.',
      roadCondition: 'Standing Water',
      wiperRecommendation: 'High',
      drivingAdvisory: 'Crosswind alert on Bayshore elevated bridges. Reduce speed to avoid hydroplaning.',
    },
    nowcast60m: buildNowcast(
      [3.6, 4.2, 5.1, 6.8, 8.9, 10.6, 11.4, 10.8, 9.2, 7.1, 5.4, 3.8, 2.6],
      [90, 92, 95, 98, 99, 100, 100, 98, 95, 90, 84, 78, 70]
    ),
    hourly: [
      { time: 'Now', tempC: 15, condition: 'rain', rainChance: 95, rainMm: 4.8, windKmh: 38 },
      { time: '05:00', tempC: 15, condition: 'thunderstorm', rainChance: 100, rainMm: 11.4, windKmh: 44 },
      { time: '06:00', tempC: 14, condition: 'heavy-rain', rainChance: 95, rainMm: 8.2, windKmh: 36 },
      { time: '07:00', tempC: 15, condition: 'rain', rainChance: 80, rainMm: 3.4, windKmh: 28 },
      { time: '08:00', tempC: 16, condition: 'drizzle', rainChance: 55, rainMm: 0.9, windKmh: 22 },
      { time: '09:00', tempC: 17, condition: 'cloudy', rainChance: 30, rainMm: 0.2, windKmh: 18 },
      { time: '10:00', tempC: 18, condition: 'partly-cloudy', rainChance: 15, rainMm: 0.0, windKmh: 15 },
      { time: '11:00', tempC: 18, condition: 'clear', rainChance: 10, rainMm: 0.0, windKmh: 14 },
      { time: '12:00', tempC: 18, condition: 'clear', rainChance: 5, rainMm: 0.0, windKmh: 13 },
      { time: '13:00', tempC: 17, condition: 'clear', rainChance: 5, rainMm: 0.0, windKmh: 12 },
      { time: '14:00', tempC: 16, condition: 'partly-cloudy', rainChance: 10, rainMm: 0.0, windKmh: 12 },
      { time: '15:00', tempC: 15, condition: 'partly-cloudy', rainChance: 10, rainMm: 0.0, windKmh: 11 },
    ],
    daily: [
      { day: 'Today', date: 'Dec 3', condition: 'thunderstorm', conditionLabel: 'Early Storm, Sunny PM', lowC: 12, highC: 18, rainChance: 100, rainTotalMm: 31.5, rainWindow: '04:00 – 08:30', windKmh: 44 },
      { day: 'Fri', date: 'Dec 4', condition: 'clear', conditionLabel: 'Clear & Crisp', lowC: 9, highC: 16, rainChance: 5, rainTotalMm: 0.0, rainWindow: 'Dry all day', windKmh: 14 },
      { day: 'Sat', date: 'Dec 5', condition: 'clear', conditionLabel: 'Sunny', lowC: 8, highC: 15, rainChance: 5, rainTotalMm: 0.0, rainWindow: 'Dry all day', windKmh: 12 },
      { day: 'Sun', date: 'Dec 6', condition: 'partly-cloudy', conditionLabel: 'Mild Clouds', lowC: 10, highC: 16, rainChance: 20, rainTotalMm: 0.0, rainWindow: 'Dry all day', windKmh: 15 },
      { day: 'Mon', date: 'Dec 7', condition: 'rain', conditionLabel: 'Evening Rain', lowC: 11, highC: 15, rainChance: 75, rainTotalMm: 12.8, rainWindow: '16:00 – 23:00', windKmh: 24 },
      { day: 'Tue', date: 'Dec 8', condition: 'partly-cloudy', conditionLabel: 'Breezy & Bright', lowC: 9, highC: 14, rainChance: 15, rainTotalMm: 0.5, rainWindow: 'Before sunrise', windKmh: 21 },
      { day: 'Wed', date: 'Dec 9', condition: 'clear', conditionLabel: 'Clear Skies', lowC: 7, highC: 14, rainChance: 5, rainTotalMm: 0.0, rainWindow: 'Dry all day', windKmh: 11 },
    ],
    radarCells: [
      { id: 'tyo-1', x: 0.16, y: 0.44, vx: -0.32, vy: -0.82, radiusX: 0.48, radiusY: 0.34, rotation: 0.35, intensity: 1.0 },
      { id: 'tyo-2', x: -0.10, y: 0.10, vx: -0.30, vy: -0.78, radiusX: 0.38, radiusY: 0.26, rotation: 0.22, intensity: 0.72 },
      { id: 'tyo-3', x: 0.52, y: 0.68, vx: -0.34, vy: -0.80, radiusX: 0.40, radiusY: 0.30, rotation: 0.4, intensity: 0.85 },
    ],
    mapRoads: [
      { label: 'C1', isPrimary: true, points: [[-0.28, -0.22], [0.16, -0.26], [0.28, 0.12], [-0.14, 0.24], [-0.28, -0.22]] },
      { label: 'Bayshore', isPrimary: true, points: [[-0.65, 0.96], [-0.22, 0.42], [0.22, 0.18], [0.76, -0.16], [1.0, -0.28]] },
      { label: 'Tomei', isPrimary: false, points: [[-1.0, 0.48], [-0.45, 0.22], [-0.18, 0.12]] },
      { label: 'Tohoku', isPrimary: false, points: [[0.04, -1.0], [0.08, -0.45], [0.06, -0.22]] },
    ],
    waterPolygon: [
      [0.24, 1.0], [0.16, 0.54], [0.36, 0.26], [0.64, 0.02],
      [1.0, -0.12], [1.0, 1.0],
    ],
  },
  {
    id: 'bergen',
    name: 'Bergen',
    region: 'Vestland',
    country: 'Norway',
    routeCorridor: 'E39 South · Fjord Tunnel Approach',
    coordinates: { lat: 60.3913, lng: 5.3221 },
    localTimeLabel: '8:20 PM',
    current: {
      tempC: 6,
      feelsLikeC: 3,
      highC: 7,
      lowC: 4,
      condition: 'heavy-rain',
      conditionLabel: 'Continuous Rain',
      humidity: 94,
      dewPointC: 5,
      windKmh: 29,
      windGustKmh: 42,
      windDirection: 'WSW',
      windDeg: 248,
      visibilityKm: 4.5,
      pressureHpa: 994,
      uvIndex: 0,
      rainRateMmH: 4.4,
      rainSummaryHeadline: 'Steady rain for the next hour',
      rainSummarySubtext: 'Unbroken coastal band bringing 4.0–5.2 mm/h across E39 and fjord bridges.',
      roadCondition: 'Wet',
      wiperRecommendation: 'Normal',
      drivingAdvisory: 'Watch for surface runoff near tunnel exits and gusty winds over coastal viaducts.',
    },
    nowcast60m: buildNowcast(
      [4.4, 4.6, 4.9, 5.2, 4.8, 4.5, 4.3, 4.6, 5.0, 4.7, 4.2, 3.9, 4.1],
      [98, 98, 98, 99, 98, 96, 95, 96, 98, 96, 94, 92, 92]
    ),
    hourly: [
      { time: 'Now', tempC: 6, condition: 'rain', rainChance: 98, rainMm: 4.5, windKmh: 29 },
      { time: '21:00', tempC: 6, condition: 'heavy-rain', rainChance: 95, rainMm: 5.1, windKmh: 31 },
      { time: '22:00', tempC: 5, condition: 'rain', rainChance: 90, rainMm: 3.8, windKmh: 28 },
      { time: '23:00', tempC: 5, condition: 'rain', rainChance: 85, rainMm: 2.9, windKmh: 25 },
      { time: '00:00', tempC: 5, condition: 'drizzle', rainChance: 70, rainMm: 1.4, windKmh: 22 },
      { time: '01:00', tempC: 4, condition: 'drizzle', rainChance: 65, rainMm: 1.1, windKmh: 20 },
      { time: '02:00', tempC: 4, condition: 'rain', rainChance: 75, rainMm: 2.2, windKmh: 23 },
      { time: '03:00', tempC: 4, condition: 'rain', rainChance: 80, rainMm: 2.6, windKmh: 24 },
      { time: '04:00', tempC: 5, condition: 'rain', rainChance: 85, rainMm: 3.1, windKmh: 26 },
      { time: '05:00', tempC: 5, condition: 'drizzle', rainChance: 60, rainMm: 1.2, windKmh: 21 },
      { time: '06:00', tempC: 5, condition: 'cloudy', rainChance: 40, rainMm: 0.4, windKmh: 18 },
      { time: '07:00', tempC: 6, condition: 'cloudy', rainChance: 35, rainMm: 0.2, windKmh: 16 },
    ],
    daily: [
      { day: 'Today', date: 'Dec 3', condition: 'heavy-rain', conditionLabel: 'Persistent Rain', lowC: 4, highC: 7, rainChance: 98, rainTotalMm: 34.8, rainWindow: 'All evening', windKmh: 31 },
      { day: 'Fri', date: 'Dec 4', condition: 'rain', conditionLabel: 'Coastal Showers', lowC: 4, highC: 7, rainChance: 85, rainTotalMm: 19.2, rainWindow: '07:00 – 16:00', windKmh: 26 },
      { day: 'Sat', date: 'Dec 5', condition: 'rain', conditionLabel: 'Intermittent Rain', lowC: 3, highC: 6, rainChance: 80, rainTotalMm: 14.5, rainWindow: '10:00 – 21:00', windKmh: 22 },
      { day: 'Sun', date: 'Dec 6', condition: 'drizzle', conditionLabel: 'Light Showers', lowC: 2, highC: 5, rainChance: 60, rainTotalMm: 5.4, rainWindow: 'Morning & dusk', windKmh: 17 },
      { day: 'Mon', date: 'Dec 7', condition: 'cloudy', conditionLabel: 'Cold Overcast', lowC: 1, highC: 5, rainChance: 35, rainTotalMm: 1.2, rainWindow: 'Isolated drizzle', windKmh: 14 },
      { day: 'Tue', date: 'Dec 8', condition: 'partly-cloudy', conditionLabel: 'Crisp & Clear', lowC: 0, highC: 4, rainChance: 15, rainTotalMm: 0.0, rainWindow: 'Dry all day', windKmh: 12 },
      { day: 'Wed', date: 'Dec 9', condition: 'rain', conditionLabel: 'Rain Returning', lowC: 3, highC: 6, rainChance: 85, rainTotalMm: 16.0, rainWindow: '13:00 – 23:00', windKmh: 28 },
    ],
    radarCells: [
      { id: 'bgo-1', x: -0.08, y: 0.02, vx: 0.62, vy: -0.22, radiusX: 0.56, radiusY: 0.42, rotation: -0.2, intensity: 0.78 },
      { id: 'bgo-2', x: -0.62, y: 0.24, vx: 0.60, vy: -0.20, radiusX: 0.52, radiusY: 0.36, rotation: -0.15, intensity: 0.82 },
      { id: 'bgo-3', x: 0.48, y: -0.22, vx: 0.64, vy: -0.24, radiusX: 0.44, radiusY: 0.30, rotation: -0.22, intensity: 0.66 },
    ],
    mapRoads: [
      { label: 'E39', isPrimary: true, points: [[0.14, -1.0], [0.06, -0.38], [0.0, 0.0], [-0.04, 0.48], [0.08, 1.0]] },
      { label: 'E16', isPrimary: true, points: [[0.0, 0.0], [0.46, -0.14], [1.0, -0.26]] },
      { label: 'Rv555', isPrimary: false, points: [[-0.95, 0.14], [-0.36, 0.06], [0.0, 0.0]] },
    ],
    waterPolygon: [
      [-1.0, -1.0], [-0.26, -1.0], [-0.42, -0.52], [-0.14, -0.12],
      [-0.48, 0.26], [-0.28, 0.68], [-0.52, 1.0], [-1.0, 1.0],
    ],
  },
  {
    id: 'san-francisco',
    name: 'San Francisco',
    region: 'California',
    country: 'United States',
    routeCorridor: 'US-101 · Golden Gate Approach',
    coordinates: { lat: 37.7749, lng: -122.4194 },
    localTimeLabel: '11:20 AM',
    current: {
      tempC: 16,
      feelsLikeC: 15,
      highC: 18,
      lowC: 10,
      condition: 'partly-cloudy',
      conditionLabel: 'Dry Now · PM Showers',
      humidity: 64,
      dewPointC: 9,
      windKmh: 18,
      windGustKmh: 26,
      windDirection: 'WNW',
      windDeg: 292,
      visibilityKm: 16.0,
      pressureHpa: 1019,
      uvIndex: 4,
      rainRateMmH: 0.0,
      rainSummaryHeadline: 'No rain expected this hour',
      rainSummarySubtext: 'Dry pavement across the Bay Area now; light coastal showers arrive around 18:00.',
      roadCondition: 'Dry',
      wiperRecommendation: 'Off',
      drivingAdvisory: 'Clear driving visibility across US-101 and Bay Bridge. Light breeze near the coast.',
    },
    nowcast60m: buildNowcast(
      [0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.1],
      [5, 5, 5, 5, 5, 8, 8, 10, 10, 12, 12, 15, 18]
    ),
    hourly: [
      { time: 'Now', tempC: 16, condition: 'partly-cloudy', rainChance: 5, rainMm: 0.0, windKmh: 18 },
      { time: '12:00', tempC: 17, condition: 'clear', rainChance: 5, rainMm: 0.0, windKmh: 19 },
      { time: '13:00', tempC: 18, condition: 'clear', rainChance: 5, rainMm: 0.0, windKmh: 21 },
      { time: '14:00', tempC: 18, condition: 'partly-cloudy', rainChance: 10, rainMm: 0.0, windKmh: 22 },
      { time: '15:00', tempC: 17, condition: 'partly-cloudy', rainChance: 15, rainMm: 0.0, windKmh: 24 },
      { time: '16:00', tempC: 16, condition: 'cloudy', rainChance: 25, rainMm: 0.0, windKmh: 25 },
      { time: '17:00', tempC: 15, condition: 'cloudy', rainChance: 40, rainMm: 0.2, windKmh: 23 },
      { time: '18:00', tempC: 14, condition: 'drizzle', rainChance: 65, rainMm: 1.1, windKmh: 21 },
      { time: '19:00', tempC: 13, condition: 'rain', rainChance: 75, rainMm: 2.4, windKmh: 20 },
      { time: '20:00', tempC: 12, condition: 'drizzle', rainChance: 55, rainMm: 0.8, windKmh: 18 },
      { time: '21:00', tempC: 12, condition: 'cloudy', rainChance: 30, rainMm: 0.1, windKmh: 16 },
      { time: '22:00', tempC: 11, condition: 'partly-cloudy', rainChance: 15, rainMm: 0.0, windKmh: 14 },
    ],
    daily: [
      { day: 'Today', date: 'Dec 3', condition: 'partly-cloudy', conditionLabel: 'Evening Showers', lowC: 10, highC: 18, rainChance: 75, rainTotalMm: 4.6, rainWindow: '18:00 – 20:30', windKmh: 25 },
      { day: 'Fri', date: 'Dec 4', condition: 'clear', conditionLabel: 'Sunny & Mild', lowC: 9, highC: 17, rainChance: 5, rainTotalMm: 0.0, rainWindow: 'Dry all day', windKmh: 14 },
      { day: 'Sat', date: 'Dec 5', condition: 'clear', conditionLabel: 'Clear Skies', lowC: 10, highC: 18, rainChance: 5, rainTotalMm: 0.0, rainWindow: 'Dry all day', windKmh: 13 },
      { day: 'Sun', date: 'Dec 6', condition: 'fog', conditionLabel: 'Coastal Fog AM', lowC: 9, highC: 16, rainChance: 15, rainTotalMm: 0.0, rainWindow: 'Dry all day', windKmh: 18 },
      { day: 'Mon', date: 'Dec 7', condition: 'partly-cloudy', conditionLabel: 'Partly Cloudy', lowC: 10, highC: 17, rainChance: 20, rainTotalMm: 0.0, rainWindow: 'Dry all day', windKmh: 16 },
      { day: 'Tue', date: 'Dec 8', condition: 'drizzle', conditionLabel: 'Light Showers', lowC: 11, highC: 15, rainChance: 60, rainTotalMm: 3.8, rainWindow: '14:00 – 19:00', windKmh: 22 },
      { day: 'Wed', date: 'Dec 9', condition: 'clear', conditionLabel: 'Mostly Sunny', lowC: 9, highC: 16, rainChance: 10, rainTotalMm: 0.0, rainWindow: 'Dry all day', windKmh: 15 },
    ],
    radarCells: [
      { id: 'sf-1', x: -0.92, y: -0.24, vx: 0.42, vy: 0.14, radiusX: 0.34, radiusY: 0.24, rotation: 0.25, intensity: 0.44 },
      { id: 'sf-2', x: -1.18, y: 0.18, vx: 0.44, vy: 0.12, radiusX: 0.38, radiusY: 0.26, rotation: 0.18, intensity: 0.56 },
    ],
    mapRoads: [
      { label: 'US-101', isPrimary: true, points: [[-0.14, -1.0], [-0.08, -0.35], [0.0, 0.0], [0.16, 0.54], [0.34, 1.0]] },
      { label: 'I-80', isPrimary: true, points: [[0.0, 0.0], [0.42, -0.18], [0.85, -0.42], [1.0, -0.52]] },
      { label: 'I-280', isPrimary: false, points: [[-0.12, 0.12], [-0.02, 0.52], [0.12, 1.0]] },
      { label: 'I-880', isPrimary: false, points: [[0.56, -0.26], [0.68, 0.36], [0.82, 1.0]] },
    ],
    waterPolygon: [
      [-1.0, -1.0], [-0.28, -1.0], [-0.24, -0.22], [-0.34, 0.28],
      [-0.22, 1.0], [-1.0, 1.0],
    ],
  },
];

export const QUICK_ADD_PRESETS: Array<{
  name: string;
  region: string;
  country: string;
  lat: number;
  lng: number;
}> = [
  { name: 'Warsaw', region: 'Masovia', country: 'Poland', lat: 52.2297, lng: 21.0122 },
  { name: 'Seoul', region: 'Seoul', country: 'South Korea', lat: 37.5665, lng: 126.978 },
  { name: 'Chicago', region: 'Illinois', country: 'United States', lat: 41.8781, lng: -87.6298 },
  { name: 'Amsterdam', region: 'North Holland', country: 'Netherlands', lat: 52.3676, lng: 4.9041 },
  { name: 'Vancouver', region: 'British Columbia', country: 'Canada', lat: 49.2827, lng: -123.1207 },
  { name: 'Munich', region: 'Bavaria', country: 'Germany', lat: 48.1351, lng: 11.582 },
];

/** Deterministic base city generator so newly added locations render immediately while live API loads */
export function createCustomCityData(
  cityName: string,
  region = 'Metro Area',
  country = 'Custom Route',
  coordinates?: { lat: number; lng: number }
): WeatherCityData {
  const cleanName = cityName.trim();
  const seed = cleanName.split('').reduce((acc, ch) => acc + ch.charCodeAt(0), 0);
  const scenarios: Array<{
    cond: WeatherCondition;
    label: string;
    temp: number;
    rates: number[];
    headline: string;
    subtext: string;
    road: 'Dry' | 'Damp' | 'Wet' | 'Standing Water';
    advisory: string;
  }> = [
    {
      cond: 'rain',
      label: 'Passing Showers',
      temp: 13,
      rates: [0.6, 1.4, 2.8, 4.1, 4.8, 3.6, 2.2, 1.2, 0.5, 0.1, 0.0, 0.0, 0.0],
      headline: 'Rain peaking in 20 min',
      subtext: 'Short convective shower band crossing downtown arterial roads, clearing by +45m.',
      road: 'Wet',
      advisory: 'Moderate surface spray during peak shower; clearing shortly after.',
    },
    {
      cond: 'drizzle',
      label: 'Light Drizzle',
      temp: 10,
      rates: [0.0, 0.2, 0.6, 1.1, 1.5, 1.7, 1.4, 1.0, 0.8, 0.5, 0.3, 0.2, 0.0],
      headline: 'Light rain starting in 10 min',
      subtext: 'Gentle drizzle moving across the metro ring for about 45 minutes.',
      road: 'Damp',
      advisory: 'Slightly slick road markings; intermittent wipers recommended.',
    },
    {
      cond: 'heavy-rain',
      label: 'Heavy Rain Band',
      temp: 17,
      rates: [2.2, 3.8, 5.6, 7.9, 8.8, 7.4, 5.5, 3.9, 2.6, 1.8, 1.2, 0.8, 0.4],
      headline: 'Heavy rain in 15 min',
      subtext: 'Fast-moving downpour reaching 8.8 mm/h along main expressways.',
      road: 'Standing Water',
      advisory: 'Watch for pooling in right-hand lanes and reduced visibility.',
    },
  ];

  const picked = scenarios[seed % scenarios.length];
  const peak = Math.max(...picked.rates);
  const currentRate = picked.rates[0];

  return {
    id: `custom-${cleanName.toLowerCase().replace(/[^a-z0-9]+/g, '-')}-${seed}`,
    name: cleanName,
    region,
    country,
    routeCorridor: `${cleanName} Ring Road · Express`,
    coordinates: coordinates ?? { lat: 40 + (seed % 15), lng: -100 + (seed % 80) },
    localTimeLabel: 'Local',
    current: {
      tempC: picked.temp,
      feelsLikeC: picked.temp - 2,
      highC: picked.temp + 3,
      lowC: picked.temp - 4,
      condition: picked.cond,
      conditionLabel: picked.label,
      humidity: 82 + (seed % 12),
      dewPointC: picked.temp - 3,
      windKmh: 16 + (seed % 16),
      windGustKmh: 26 + (seed % 18),
      windDirection: ['SW', 'W', 'NW', 'SE'][seed % 4],
      windDeg: (seed * 47) % 360,
      visibilityKm: Number((4.5 + (seed % 5) * 0.9).toFixed(1)),
      pressureHpa: 1004 + (seed % 12),
      uvIndex: 2,
      rainRateMmH: currentRate,
      rainSummaryHeadline: picked.headline,
      rainSummarySubtext: picked.subtext,
      roadCondition: picked.road,
      wiperRecommendation: getWiperForRain(Math.max(currentRate, peak * 0.5)),
      drivingAdvisory: picked.advisory,
    },
    nowcast60m: buildNowcast(
      picked.rates,
      picked.rates.map((r) => Math.min(98, Math.round(r > 0 ? 45 + r * 8 : 15)))
    ),
    hourly: [
      { time: 'Now', tempC: picked.temp, condition: picked.cond, rainChance: 85, rainMm: Number(peak.toFixed(1)), windKmh: 20 },
      { time: '+1h', tempC: picked.temp, condition: 'rain', rainChance: 75, rainMm: 2.8, windKmh: 22 },
      { time: '+2h', tempC: picked.temp + 1, condition: 'drizzle', rainChance: 50, rainMm: 0.9, windKmh: 18 },
      { time: '+3h', tempC: picked.temp + 2, condition: 'cloudy', rainChance: 30, rainMm: 0.1, windKmh: 16 },
      { time: '+4h', tempC: picked.temp + 2, condition: 'partly-cloudy', rainChance: 15, rainMm: 0.0, windKmh: 14 },
      { time: '+5h', tempC: picked.temp + 1, condition: 'partly-cloudy', rainChance: 15, rainMm: 0.0, windKmh: 13 },
      { time: '+6h', tempC: picked.temp, condition: 'cloudy', rainChance: 25, rainMm: 0.0, windKmh: 14 },
      { time: '+7h', tempC: picked.temp - 1, condition: 'drizzle', rainChance: 45, rainMm: 0.6, windKmh: 16 },
    ],
    daily: [
      { day: 'Today', date: 'Dec 3', condition: picked.cond, conditionLabel: picked.label, lowC: picked.temp - 4, highC: picked.temp + 3, rainChance: 85, rainTotalMm: 12.4, rainWindow: 'Next 2 hrs', windKmh: 22 },
      { day: 'Fri', date: 'Dec 4', condition: 'cloudy', conditionLabel: 'Cloudy', lowC: picked.temp - 5, highC: picked.temp + 2, rainChance: 35, rainTotalMm: 1.2, rainWindow: 'Late afternoon', windKmh: 16 },
      { day: 'Sat', date: 'Dec 5', condition: 'partly-cloudy', conditionLabel: 'Partly Cloudy', lowC: picked.temp - 4, highC: picked.temp + 4, rainChance: 15, rainTotalMm: 0.0, rainWindow: 'Dry all day', windKmh: 12 },
      { day: 'Sun', date: 'Dec 6', condition: 'rain', conditionLabel: 'Showers', lowC: picked.temp - 3, highC: picked.temp + 1, rainChance: 75, rainTotalMm: 9.8, rainWindow: '11:00 – 17:00', windKmh: 24 },
      { day: 'Mon', date: 'Dec 7', condition: 'clear', conditionLabel: 'Sunny', lowC: picked.temp - 5, highC: picked.temp + 3, rainChance: 10, rainTotalMm: 0.0, rainWindow: 'Dry all day', windKmh: 13 },
      { day: 'Tue', date: 'Dec 8', condition: 'partly-cloudy', conditionLabel: 'Mild Clouds', lowC: picked.temp - 4, highC: picked.temp + 2, rainChance: 20, rainTotalMm: 0.0, rainWindow: 'Dry all day', windKmh: 15 },
      { day: 'Wed', date: 'Dec 9', condition: 'drizzle', conditionLabel: 'Light Rain', lowC: picked.temp - 3, highC: picked.temp + 1, rainChance: 60, rainTotalMm: 4.5, rainWindow: 'Morning commute', windKmh: 19 },
    ],
    radarCells: [
      { id: `${cleanName}-c1`, x: -0.28, y: 0.22, vx: 0.68, vy: -0.42, radiusX: 0.42, radiusY: 0.28, rotation: -0.3, intensity: Math.min(0.95, 0.45 + peak * 0.06) },
      { id: `${cleanName}-c2`, x: -0.66, y: 0.48, vx: 0.66, vy: -0.40, radiusX: 0.36, radiusY: 0.24, rotation: -0.25, intensity: 0.58 },
    ],
    mapRoads: [
      { label: 'Ring Rd', isPrimary: true, points: [[-0.68, -0.44], [0.0, -0.68], [0.68, -0.42], [0.72, 0.28], [0.06, 0.68], [-0.66, 0.38], [-0.68, -0.44]] },
      { label: 'Expy 1', isPrimary: true, points: [[-1.0, 0.04], [0.0, 0.0], [1.0, -0.06]] },
      { label: 'Expy 2', isPrimary: false, points: [[-0.08, -1.0], [0.0, 0.0], [0.12, 1.0]] },
    ],
  };
}
