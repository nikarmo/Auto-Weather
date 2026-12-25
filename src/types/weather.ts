export type WeatherCondition =
  | 'clear'
  | 'partly-cloudy'
  | 'cloudy'
  | 'drizzle'
  | 'rain'
  | 'heavy-rain'
  | 'sleet'
  | 'snow'
  | 'thunderstorm'
  | 'fog';

export type RainIntensity = 'none' | 'light' | 'moderate' | 'heavy';

export type RoadCondition = 'Dry' | 'Damp' | 'Wet' | 'Standing Water' | 'Slushy' | 'Snowy' | 'Icy';

export type WiperSpeed = 'Off' | 'Intermittent' | 'Normal' | 'High';

export type AutoView = 'dashboard' | 'radar' | 'forecast' | 'locations' | 'aa-preview';

export type UnitSystem = 'metric' | 'imperial';

export type WeatherProvider = 'open-meteo' | 'imgw' | 'openweathermap' | 'google-weather';

export interface ProviderAvailability {
  openMeteoConfigured: boolean;
  rainViewerConfigured: boolean;
  openWeatherConfigured: boolean;
  googleWeatherConfigured: boolean;
  hasBackendProxy: boolean;
}

export interface RainViewerFrame {
  time: number;
  path: string;
  isNowcast: boolean;
}

export interface RainViewerManifest {
  host: string;
  frames: RainViewerFrame[];
  fetchedAt: number;
}

export interface ImgwIncaFrame {
  time: number;
  layer: string;
  isNowcast: boolean;
}

export interface ImgwGrsFrame {
  time: number;
  key: string;
  label: string;
}

export interface ImgwRadarManifest {
  incaFrames: ImgwIncaFrame[];
  grsFrames: ImgwGrsFrame[];
  fetchedAt: number;
}

export interface DayRainSlot {
  hourLabel: string;
  mmPerHour: number;
  rainChance: number;
}

export interface DayTempSlot {
  hourLabel: string;
  tempC: number;
  feelsLikeC: number;
}

export interface RainMinutePoint {
  minuteOffset: number;
  label: string;
  mmPerHour: number;
  probability: number;
  intensity: RainIntensity;
}

export interface HourlyForecastItem {
  time: string;
  tempC: number;
  condition: WeatherCondition;
  rainChance: number;
  rainMm: number;
  windKmh: number;
  gustKmh?: number;
  visibilityKm?: number;
  /** Estimated from rain, drying and condensation; missing when the provider lacks the data. */
  roadWet?: boolean;
}

export interface DailyForecastItem {
  day: string;
  date: string;
  condition: WeatherCondition;
  conditionLabel: string;
  lowC: number;
  highC: number;
  rainChance: number;
  rainTotalMm: number;
  rainWindow: string;
  windKmh: number;
  dayRainSlots?: DayRainSlot[];
  dayTempSlots?: DayTempSlot[];
}

export interface RadarCell {
  id: string;
  /** Normalized map coordinates at t = 0 min (-1.0 to 1.0, where 0,0 is driver position) */
  x: number;
  y: number;
  /** Normalized drift per 60 minutes */
  vx: number;
  vy: number;
  radiusX: number;
  radiusY: number;
  rotation: number;
  /** Peak intensity from 0.2 (light drizzle) to 1.0 (heavy downpour) */
  intensity: number;
}

export interface RadarRoadSegment {
  label?: string;
  isPrimary?: boolean;
  points: Array<[number, number]>;
}

export interface ImgwWarning {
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

export interface AirQualityInfo {
  /** 0 = Very Good / Bardzo dobry ... 5 = Very Poor / Bardzo zły */
  level: 0 | 1 | 2 | 3 | 4 | 5;
  labelPl: string;
  labelEn: string;
  eaqi?: number | null;
  pm25?: number | null;
  pm10?: number | null;
  source: 'GIOŚ' | 'Open-Meteo';
  stationName?: string;
  pollenLevel?: 0 | 1 | 2 | 3 | 4 | null;
  pollenLabelPl?: string;
  pollenLabelEn?: string;
  dominantPollenPl?: string;
  dominantPollenEn?: string;
  dominantPollenGrains?: number | null;
}

export interface WeatherCityData {
  id: string;
  name: string;
  region: string;
  country: string;
  routeCorridor: string;
  coordinates: {
    lat: number;
    lng: number;
  };
  localTimeLabel: string;
  isCurrentLocation?: boolean;
  dataSource?: WeatherProvider | 'sample';
  apiVersion?: string;
  lastUpdatedIso?: string;
  current: {
    tempC: number;
    feelsLikeC: number;
    highC: number;
    lowC: number;
    condition: WeatherCondition;
    conditionLabel: string;
    humidity: number;
    dewPointC: number;
    windKmh: number;
    windGustKmh: number;
    windDirection: string;
    windDeg: number;
    visibilityKm: number;
    pressureHpa: number;
    pressureTrend?: 'Rising' | 'Falling' | 'Steady';
    pressureDelta3h?: number;
    uvIndex: number;
    rainRateMmH: number;
    rainSummaryHeadline: string;
    rainSummarySubtext: string;
    roadCondition: RoadCondition;
    wiperRecommendation: WiperSpeed;
    drivingAdvisory: string;
    isDay?: boolean;
    sunriseTime?: string;
    sunsetTime?: string;
    daylightMinutesLeft?: number | null;
    daylightProgress?: number | null;
    capeJkg?: number;
  };
  nowcast60m: RainMinutePoint[];
  hourly: HourlyForecastItem[];
  daily: DailyForecastItem[];
  radarCells: RadarCell[];
  mapRoads: RadarRoadSegment[];
  waterPolygon?: Array<[number, number]>;
  imgwWarnings?: ImgwWarning[];
  /** True when IMGW could not be asked, so an empty list does not mean there are no warnings. */
  imgwWarningsUnavailable?: boolean;
  airQuality?: AirQualityInfo | null;
}

