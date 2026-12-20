import 'dotenv/config';
import express, { type Request, type Response } from 'express';
import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { GoogleGenAI, ThinkingLevel } from '@google/genai';

const GEMINI_TEXT_MODEL = 'gemini-4-hydrogen';
const GEMINI_TTS_MODEL = 'gemini-3.8-flash-lite-tts';
const GEMINI_HEADERS = { 'User-Agent': 'aistudio-build' };

let cachedGeminiKey = '';
let geminiAi: GoogleGenAI | null = null;
let geminiTtsAi: GoogleGenAI | null = null;

function getGeminiApiKey(): string {
  const raw = (process.env.GEMINI_API_KEY || '').trim();
  if (!raw || raw === 'MY_GEMINI_API_KEY') return '';
  return raw;
}

function getGeminiClients(): { ai: GoogleGenAI; ttsAi: GoogleGenAI } | null {
  const apiKey = getGeminiApiKey();
  if (!apiKey) return null;
  if (!geminiAi || !geminiTtsAi || cachedGeminiKey !== apiKey) {
    cachedGeminiKey = apiKey;
    geminiAi = new GoogleGenAI({
      apiKey,
      httpOptions: { headers: GEMINI_HEADERS },
    });
    geminiTtsAi = new GoogleGenAI({
      apiKey,
      apiVersion: 'v1beta',
      httpOptions: { headers: GEMINI_HEADERS },
    });
  }
  return { ai: geminiAi, ttsAi: geminiTtsAi };
}

function sanitizeShortText(raw: unknown, maxLen: number): string {
  if (typeof raw !== 'string') return '';
  return raw.replace(/[\r\n\t]+/g, ' ').trim().slice(0, maxLen);
}

function sanitizeFiniteNumber(raw: unknown, fallback = 0): number {
  const n = Number(raw);
  return Number.isFinite(n) ? n : fallback;
}

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const PORT = Number(process.env.PORT || 3000);
const IS_PROD = process.env.NODE_ENV === 'production';

// Hardcoded HTTPS upstream allowlist to prevent SSRF
const OPEN_METEO_WEATHER_BASE = 'https://api.open-meteo.com/v1/forecast';
const OPEN_METEO_GEOCODE_BASE = 'https://geocoding-api.open-meteo.com/v1/search';
const RAINVIEWER_MANIFEST_URL = 'https://api.rainviewer.com/public/weather-maps.json';
const OWM_ONECALL_BASE = 'https://api.openweathermap.org/data/3.0/onecall';
const OWM_CURRENT_BASE = 'https://api.openweathermap.org/data/2.5/weather';
const OWM_FORECAST_BASE = 'https://api.openweathermap.org/data/2.5/forecast';
const OWM_GEOCODE_BASE = 'https://api.openweathermap.org/geo/1.0/direct';
const OWM_REVERSE_GEOCODE_BASE = 'https://api.openweathermap.org/geo/1.0/reverse';
const OWM_TILE_BASE = 'https://tile.openweathermap.org/map/precipitation_new';
const NOMINATIM_SEARCH_BASE = 'https://nominatim.openstreetmap.org/search';
const NOMINATIM_REVERSE_BASE = 'https://nominatim.openstreetmap.org/reverse';
const IMGW_METEO_URL = 'https://danepubliczne.imgw.pl/api/data/meteo';
const IMGW_WARNINGS_URL = 'https://danepubliczne.imgw.pl/api/data/warningsmeteo';
const IMGW_TMS_XML_URL = 'https://tilesources-a.imgw.pl/vector/tms.xml';
const IMGW_GRS_BASE_URL = 'https://modele.imgw.pl/wp-content/uploads/production/GRS';
const OPEN_METEO_AIR_QUALITY_BASE = 'https://air-quality-api.open-meteo.com/v1/air-quality';
const GIOS_STATIONS_URL = 'https://api.gios.gov.pl/pjp-api/v1/rest/station/findAll?size=500&page=0';
const GIOS_AQINDEX_BASE = 'https://api.gios.gov.pl/pjp-api/v1/rest/aqindex/getIndex';
const GOOGLE_WEATHER_CURRENT_BASE = 'https://weather.googleapis.com/v1/currentConditions:lookup';
const GOOGLE_WEATHER_HOURS_BASE = 'https://weather.googleapis.com/v1/forecast/hours:lookup';
const GOOGLE_WEATHER_DAYS_BASE = 'https://weather.googleapis.com/v1/forecast/days:lookup';
const GOOGLE_MAPS_SOLUTION_HEADER = {
  'X-Goog-Maps-Solution-ID': 'gmp_mcp_codeassist_v1_aistudio',
};

interface ImgwStationRecord {
  name: string;
  lat: number;
  lng: number;
  tempC: number | null;
  rain10MinMm: number | null;
  windMs: number | null;
  gustMs: number | null;
  windDirDeg: number | null;
  humidity: number | null;
}

interface RawImgwWarningRecord {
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

interface PublicImgwWarning {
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

interface GiosStationRecord {
  id: number;
  name: string;
  lat: number;
  lng: number;
}

interface PublicAirQuality {
  level: 0 | 1 | 2 | 3 | 4 | 5;
  labelPl: string;
  labelEn: string;
  eaqi: number | null;
  pm25: number | null;
  pm10: number | null;
  source: 'GIOŚ' | 'Open-Meteo';
  stationName?: string;
  pollenLevel?: 0 | 1 | 2 | 3 | 4 | null;
  pollenLabelPl?: string;
  pollenLabelEn?: string;
  dominantPollenPl?: string;
  dominantPollenEn?: string;
  dominantPollenGrains?: number | null;
}

const POLAND_TERYT_ANCHORS: ReadonlyArray<{
  lat: number;
  lng: number;
  teryt4: string;
  voiv2: string;
  aliases: string[];
}> = [
  { lat: 52.2297, lng: 21.0122, teryt4: '1465', voiv2: '14', aliases: ['warszawa', 'warsaw'] },
  { lat: 50.0647, lng: 19.945, teryt4: '1261', voiv2: '12', aliases: ['krakow', 'cracow'] },
  { lat: 51.1079, lng: 17.0385, teryt4: '0264', voiv2: '02', aliases: ['wroclaw'] },
  { lat: 51.7592, lng: 19.456, teryt4: '1061', voiv2: '10', aliases: ['lodz'] },
  { lat: 52.4064, lng: 16.9252, teryt4: '3064', voiv2: '30', aliases: ['poznan'] },
  { lat: 54.352, lng: 18.6466, teryt4: '2261', voiv2: '22', aliases: ['gdansk'] },
  { lat: 54.5189, lng: 18.5305, teryt4: '2262', voiv2: '22', aliases: ['gdynia'] },
  { lat: 54.4416, lng: 18.5601, teryt4: '2264', voiv2: '22', aliases: ['sopot'] },
  { lat: 53.4285, lng: 14.5528, teryt4: '3262', voiv2: '32', aliases: ['szczecin'] },
  { lat: 53.1235, lng: 18.0084, teryt4: '0461', voiv2: '04', aliases: ['bydgoszcz'] },
  { lat: 53.0138, lng: 18.5984, teryt4: '0463', voiv2: '04', aliases: ['torun'] },
  { lat: 51.2465, lng: 22.5684, teryt4: '0663', voiv2: '06', aliases: ['lublin'] },
  { lat: 53.1325, lng: 23.1688, teryt4: '2061', voiv2: '20', aliases: ['bialystok'] },
  { lat: 50.2649, lng: 19.0238, teryt4: '2469', voiv2: '24', aliases: ['katowice'] },
  { lat: 50.2945, lng: 18.6714, teryt4: '2466', voiv2: '24', aliases: ['gliwice'] },
  { lat: 50.3249, lng: 18.7857, teryt4: '2478', voiv2: '24', aliases: ['zabrze'] },
  { lat: 50.3484, lng: 18.9157, teryt4: '2462', voiv2: '24', aliases: ['bytom'] },
  { lat: 50.2863, lng: 19.1041, teryt4: '2475', voiv2: '24', aliases: ['sosnowiec'] },
  { lat: 50.8118, lng: 19.1203, teryt4: '2464', voiv2: '24', aliases: ['czestochowa'] },
  { lat: 49.8224, lng: 19.0444, teryt4: '2461', voiv2: '24', aliases: ['bielsko-biala', 'bielsko biala'] },
  { lat: 50.0971, lng: 18.5463, teryt4: '2473', voiv2: '24', aliases: ['rybnik'] },
  { lat: 50.1372, lng: 18.9664, teryt4: '2477', voiv2: '24', aliases: ['tychy'] },
  { lat: 50.0412, lng: 21.9991, teryt4: '1863', voiv2: '18', aliases: ['rzeszow'] },
  { lat: 50.8661, lng: 20.6286, teryt4: '2661', voiv2: '26', aliases: ['kielce'] },
  { lat: 53.7784, lng: 20.4801, teryt4: '2862', voiv2: '28', aliases: ['olsztyn'] },
  { lat: 50.6751, lng: 17.9213, teryt4: '1661', voiv2: '16', aliases: ['opole'] },
  { lat: 52.7325, lng: 15.2369, teryt4: '0861', voiv2: '08', aliases: ['gorzow wielkopolski', 'gorzow'] },
  { lat: 51.9356, lng: 15.5062, teryt4: '0862', voiv2: '08', aliases: ['zielona gora'] },
  { lat: 51.4027, lng: 21.1471, teryt4: '1463', voiv2: '14', aliases: ['radom'] },
  { lat: 52.5463, lng: 19.7065, teryt4: '1462', voiv2: '14', aliases: ['plock'] },
  { lat: 52.1676, lng: 22.2902, teryt4: '1464', voiv2: '14', aliases: ['siedlce'] },
  { lat: 53.0844, lng: 21.5754, teryt4: '1461', voiv2: '14', aliases: ['ostroleka'] },
  { lat: 49.2992, lng: 19.9496, teryt4: '1217', voiv2: '12', aliases: ['zakopane'] },
  { lat: 50.0121, lng: 20.9858, teryt4: '1263', voiv2: '12', aliases: ['tarnow'] },
  { lat: 49.625, lng: 20.697, teryt4: '1262', voiv2: '12', aliases: ['nowy sacz'] },
  { lat: 54.1943, lng: 16.1715, teryt4: '3261', voiv2: '32', aliases: ['koszalin'] },
  { lat: 53.9105, lng: 14.2471, teryt4: '3263', voiv2: '32', aliases: ['swinoujscie'] },
  { lat: 54.4641, lng: 17.0285, teryt4: '2263', voiv2: '22', aliases: ['slupsk'] },
  { lat: 54.1561, lng: 19.4045, teryt4: '2861', voiv2: '28', aliases: ['elblag'] },
  { lat: 51.7673, lng: 18.0853, teryt4: '3061', voiv2: '30', aliases: ['kalisz'] },
  { lat: 52.223, lng: 18.2511, teryt4: '3062', voiv2: '30', aliases: ['konin'] },
  { lat: 51.8403, lng: 16.5749, teryt4: '3063', voiv2: '30', aliases: ['leszno'] },
  { lat: 51.207, lng: 16.1553, teryt4: '0262', voiv2: '02', aliases: ['legnica'] },
  { lat: 50.9044, lng: 15.7194, teryt4: '0261', voiv2: '02', aliases: ['jelenia gora'] },
  { lat: 50.7714, lng: 16.2843, teryt4: '0265', voiv2: '02', aliases: ['walbrzych'] },
  { lat: 52.6483, lng: 19.0677, teryt4: '0464', voiv2: '04', aliases: ['wloclawek'] },
  { lat: 53.4837, lng: 18.7536, teryt4: '0462', voiv2: '04', aliases: ['grudziadz'] },
  { lat: 50.7231, lng: 23.252, teryt4: '0664', voiv2: '06', aliases: ['zamosc'] },
  { lat: 51.1431, lng: 23.4712, teryt4: '0662', voiv2: '06', aliases: ['chelm'] },
  { lat: 52.0324, lng: 23.1165, teryt4: '0661', voiv2: '06', aliases: ['biala podlaska'] },
  { lat: 49.7839, lng: 22.7678, teryt4: '1862', voiv2: '18', aliases: ['przemysl'] },
  { lat: 49.6887, lng: 21.7706, teryt4: '1861', voiv2: '18', aliases: ['krosno'] },
  { lat: 50.573, lng: 21.6794, teryt4: '1864', voiv2: '18', aliases: ['tarnobrzeg'] },
  { lat: 53.1781, lng: 22.059, teryt4: '2062', voiv2: '20', aliases: ['lomza'] },
  { lat: 54.1115, lng: 22.9308, teryt4: '2063', voiv2: '20', aliases: ['suwalki'] },
  { lat: 51.4052, lng: 19.703, teryt4: '1062', voiv2: '10', aliases: ['piotrkow trybunalski', 'piotrkow'] },
  { lat: 51.9548, lng: 20.1584, teryt4: '1063', voiv2: '10', aliases: ['skierniewice'] },
];

const VOIVODESHIP_PREFIX_MAP: ReadonlyArray<{ voiv2: string; keywords: string[] }> = [
  { voiv2: '02', keywords: ['dolnoslask', 'lower silesia'] },
  { voiv2: '04', keywords: ['kujawsko', 'kuyavian'] },
  { voiv2: '06', keywords: ['lubelsk', 'lublin'] },
  { voiv2: '08', keywords: ['lubusk', 'lubusz'] },
  { voiv2: '10', keywords: ['lodzk', 'lodz'] },
  { voiv2: '12', keywords: ['malopolsk', 'lesser poland'] },
  { voiv2: '14', keywords: ['mazowieck', 'masovia', 'mazovia'] },
  { voiv2: '16', keywords: ['opolsk', 'opole'] },
  { voiv2: '18', keywords: ['podkarpack', 'subcarpathian'] },
  { voiv2: '20', keywords: ['podlask', 'podlaskie'] },
  { voiv2: '22', keywords: ['pomorsk', 'pomeranian'] },
  { voiv2: '24', keywords: ['slask', 'silesia'] },
  { voiv2: '26', keywords: ['swietokrzysk', 'holy cross'] },
  { voiv2: '28', keywords: ['warminsko', 'warmian'] },
  { voiv2: '30', keywords: ['wielkopolsk', 'greater poland'] },
  { voiv2: '32', keywords: ['zachodniopomorsk', 'west pomeranian'] },
];

let cachedImgwStations: ImgwStationRecord[] = [];
let cachedImgwStationsAt = 0;
let cachedImgwWarnings: RawImgwWarningRecord[] = [];
let cachedImgwWarningsAt = 0;
let cachedImgwRadarManifest: {
  incaFrames: Array<{ time: number; layer: string; isNowcast: boolean }>;
  grsFrames: Array<{ time: number; key: string; label: string }>;
  fetchedAt: number;
} | null = null;

function haversineKm(lat1: number, lon1: number, lat2: number, lon2: number): number {
  const toRad = (deg: number) => (deg * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLon = toRad(lon2 - lon1);
  const a =
    Math.sin(dLat / 2) ** 2 +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLon / 2) ** 2;
  return 2 * 6371 * Math.atan2(Math.sqrt(a), Math.sqrt(Math.max(0, 1 - a)));
}

function parseOptionalNum(raw: unknown): number | null {
  if (raw === null || raw === undefined || raw === '') return null;
  const n = Number(raw);
  return Number.isFinite(n) ? n : null;
}

function formatImgwStationName(raw: string): string {
  return raw
    .trim()
    .toLowerCase()
    .split(/(\s+|-)/)
    .map((part) => (part.length > 0 && !/^[\s-]+$/.test(part) ? part[0].toUpperCase() + part.slice(1) : part))
    .join('');
}

async function getImgwStationsCached(): Promise<ImgwStationRecord[]> {
  const now = Date.now();
  if (cachedImgwStations.length > 0 && now - cachedImgwStationsAt < 300_000) {
    return cachedImgwStations;
  }
  const upstream = await fetchJsonWithTimeout(IMGW_METEO_URL, 9000);
  if (upstream.status >= 200 && upstream.status < 300 && Array.isArray(upstream.data)) {
    const parsed: ImgwStationRecord[] = [];
    for (const item of upstream.data as Array<Record<string, unknown>>) {
      const lat = parseOptionalNum(item.lat);
      const lng = parseOptionalNum(item.lon);
      const rawName = typeof item.nazwa_stacji === 'string' ? item.nazwa_stacji.trim() : '';
      if (lat === null || lng === null || !rawName) continue;
      parsed.push({
        name: formatImgwStationName(rawName),
        lat,
        lng,
        tempC: parseOptionalNum(item.temperatura_powietrza),
        rain10MinMm: parseOptionalNum(item.opad_10min),
        windMs: parseOptionalNum(item.wiatr_srednia_predkosc),
        gustMs: parseOptionalNum(item.wiatr_poryw_10min) ?? parseOptionalNum(item.wiatr_predkosc_maksymalna),
        windDirDeg: parseOptionalNum(item.wiatr_kierunek),
        humidity: parseOptionalNum(item.wilgotnosc_wzgledna),
      });
    }
    if (parsed.length > 0) {
      cachedImgwStations = parsed;
      cachedImgwStationsAt = now;
    }
  }
  return cachedImgwStations;
}

function foldPolishAscii(raw: string): string {
  return raw
    .toLowerCase()
    .replace(/ł/g, 'l')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .trim();
}

function parseImgwTimestampMs(raw: string): number {
  const m = /^(\d{4})-(\d{2})-(\d{2})[ T](\d{2}):(\d{2})(?::(\d{2}))?/.exec(raw.trim());
  if (!m) return 0;
  // IMGW timestamps are in Europe/Warsaw local time (UTC+1 winter / UTC+2 summer)
  const month = Number(m[2]);
  const tzOffsetHours = month >= 4 && month <= 10 ? 2 : 1;
  return Date.UTC(
    Number(m[1]),
    month - 1,
    Number(m[3]),
    Number(m[4]) - tzOffsetHours,
    Number(m[5]),
    Number(m[6] || '0')
  );
}

function formatImgwShortTime(raw: string): string {
  const m = /^(\d{4})-(\d{2})-(\d{2})[ T](\d{2}):(\d{2})/.exec(raw.trim());
  if (!m) return raw.slice(0, 16);
  return `${m[3]}.${m[2]} ${m[4]}:${m[5]}`;
}

async function getImgwWarningsCached(): Promise<RawImgwWarningRecord[]> {
  const now = Date.now();
  if (cachedImgwWarnings.length > 0 && now - cachedImgwWarningsAt < 300_000) {
    return cachedImgwWarnings;
  }
  const upstream = await fetchJsonWithTimeout(IMGW_WARNINGS_URL, 9000);
  if (upstream.status >= 200 && upstream.status < 300 && Array.isArray(upstream.data)) {
    const parsed: RawImgwWarningRecord[] = [];
    for (const item of upstream.data as Array<Record<string, unknown>>) {
      const event = sanitizeShortText(item.nazwa_zdarzenia, 80);
      if (!event) continue;
      const rawLevel = Number(item.stopien);
      const level: 1 | 2 | 3 = rawLevel >= 3 ? 3 : rawLevel === 2 ? 2 : 1;
      const probability = Math.max(0, Math.min(100, Math.round(Number(item.prawdopodobienstwo) || 0)));
      const validFrom = sanitizeShortText(item.obowiazuje_od, 32);
      const validTo = sanitizeShortText(item.obowiazuje_do, 32);
      const terytRaw = Array.isArray(item.teryt) ? item.teryt : [];
      const teryt = terytRaw
        .map((code) => (typeof code === 'string' ? code.trim() : ''))
        .filter((code) => /^\d{4}$/.test(code));
      if (teryt.length === 0) continue;
      parsed.push({
        id: sanitizeShortText(item.id, 48) || `${event}-${validFrom}`,
        event,
        level,
        probability,
        validFrom,
        validTo,
        validFromShort: formatImgwShortTime(validFrom),
        validToShort: formatImgwShortTime(validTo),
        validFromMs: parseImgwTimestampMs(validFrom),
        validToMs: parseImgwTimestampMs(validTo),
        description: sanitizeShortText(item.tresc, 320),
        comment: sanitizeShortText(item.komentarz, 180),
        office: sanitizeShortText(item.biuro, 120),
        teryt,
      });
    }
    cachedImgwWarnings = parsed;
    cachedImgwWarningsAt = now;
  }
  return cachedImgwWarnings;
}

function isInsidePolandBounds(lat: number, lng: number): boolean {
  return lat >= 48.9 && lat <= 55.0 && lng >= 14.0 && lng <= 24.3;
}

function matchImgwWarningsForLocation(
  warnings: RawImgwWarningRecord[],
  lat: number,
  lng: number,
  cityName = '',
  regionName = ''
): PublicImgwWarning[] {
  if (!isInsidePolandBounds(lat, lng) || warnings.length === 0) return [];

  const now = Date.now();
  const activeWarnings = warnings.filter((w) => w.validToMs === 0 || w.validToMs > now - 600_000);
  if (activeWarnings.length === 0) return [];

  const normCity = foldPolishAscii(cityName);
  const normRegion = foldPolishAscii(regionName);

  let exactTeryt4: string | null = null;
  let voiv2: string | null = null;

  // 1. Exact city name match
  if (normCity) {
    const byName = POLAND_TERYT_ANCHORS.find((a) =>
      a.aliases.some((alias) => normCity === alias || normCity.includes(alias))
    );
    if (byName) {
      exactTeryt4 = byName.teryt4;
      voiv2 = byName.voiv2;
    }
  }

  // 2. Voivodeship keyword match from region string (e.g. Mazowieckie / Masovian)
  if (!voiv2 && normRegion) {
    const byRegion = VOIVODESHIP_PREFIX_MAP.find((v) =>
      v.keywords.some((kw) => normRegion.includes(kw))
    );
    if (byRegion) {
      voiv2 = byRegion.voiv2;
    }
  }

  // 3. Nearest Polish city anchor by GPS coordinates
  let nearestAnchor = POLAND_TERYT_ANCHORS[0];
  let bestDistKm = Infinity;
  for (const anchor of POLAND_TERYT_ANCHORS) {
    const d = haversineKm(lat, lng, anchor.lat, anchor.lng);
    if (d < bestDistKm) {
      bestDistKm = d;
      nearestAnchor = anchor;
    }
  }
  if (!exactTeryt4 && bestDistKm <= 26) {
    exactTeryt4 = nearestAnchor.teryt4;
  }
  if (!voiv2) {
    voiv2 = nearestAnchor.voiv2;
  }

  // Prefer exact 4-digit powiat TERYT match when known; otherwise fall back to voivodeship prefix match
  const matched = activeWarnings.filter((w) => {
    if (exactTeryt4 && w.teryt.includes(exactTeryt4)) return true;
    if (!exactTeryt4 && voiv2 && w.teryt.some((code) => code.startsWith(voiv2!))) return true;
    return false;
  });

  // Sort by highest severity level (3 > 2 > 1), currently active before upcoming, then probability
  matched.sort((a, b) => {
    if (b.level !== a.level) return b.level - a.level;
    const aActive = a.validFromMs <= now ? 1 : 0;
    const bActive = b.validFromMs <= now ? 1 : 0;
    if (bActive !== aActive) return bActive - aActive;
    return b.probability - a.probability;
  });

  // Deduplicate identical event+level entries keeping the most immediate one
  const deduped: PublicImgwWarning[] = [];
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

async function getImgwRadarManifestCached() {
  const now = Date.now();
  if (cachedImgwRadarManifest && now - cachedImgwRadarManifest.fetchedAt < 180_000) {
    return cachedImgwRadarManifest;
  }

  const incaFrames: Array<{ time: number; layer: string; isNowcast: boolean }> = [];
  const grsFrames: Array<{ time: number; key: string; label: string }> = [];

  // 1. Parse live IMGW INCA 10-min precipitation tiles from tilesources-a.imgw.pl
  const tmsController = new AbortController();
  const tmsTimer = setTimeout(() => tmsController.abort(), 8000);
  try {
    const tmsRes = await fetch(IMGW_TMS_XML_URL, { signal: tmsController.signal });
    if (tmsRes.ok) {
      const xml = await tmsRes.text();
      const re = /title="(inca-prec-0-sfc-(\d{4})(\d{2})(\d{2})T(\d{2})(\d{2})(\d{2})Z)"/g;
      const all: Array<{ time: number; layer: string; isNowcast: boolean }> = [];
      let m: RegExpExecArray | null;
      while ((m = re.exec(xml)) !== null) {
        const layer = m[1];
        const tsMs = Date.UTC(
          Number(m[2]),
          Number(m[3]) - 1,
          Number(m[4]),
          Number(m[5]),
          Number(m[6]),
          Number(m[7])
        );
        const timeSec = Math.floor(tsMs / 1000);
        all.push({ time: timeSec, layer, isNowcast: tsMs > now });
      }
      all.sort((a, b) => a.time - b.time);
      const minWindow = Math.floor((now - 45 * 60_000) / 1000);
      const maxWindow = Math.floor((now + 110 * 60_000) / 1000);
      const windowed = all.filter((f) => f.time >= minWindow && f.time <= maxWindow);
      const chosen = windowed.length > 0 ? windowed : all.slice(-12);
      incaFrames.push(...chosen);
    }
  } catch {
    // ignore transient TMS failure
  } finally {
    clearTimeout(tmsTimer);
  }

  // 2. Probe live IMGW RainGRS 10-min frames (VIDEO_GRS10) from modele.imgw.pl
  const pad = (n: number) => String(n).padStart(2, '0');
  const floored = Math.floor(now / 600_000) * 600_000;
  const candidateDates: Array<{ ms: number; key: string; label: string }> = [];
  for (let i = 0; i < 10; i++) {
    const ms = floored - i * 600_000;
    const d = new Date(ms);
    const key = `${d.getUTCFullYear()}-${pad(d.getUTCMonth() + 1)}-${pad(d.getUTCDate())}_${pad(
      d.getUTCHours()
    )}_${pad(d.getUTCMinutes())}_00`;
    const label = `${pad(d.getUTCHours())}:${pad(d.getUTCMinutes())} UTC`;
    candidateDates.push({ ms, key, label });
  }
  const probeResults = await Promise.all(
    candidateDates.map(async (c) => {
      const ctrl = new AbortController();
      const t = setTimeout(() => ctrl.abort(), 5000);
      try {
        const r = await fetch(`${IMGW_GRS_BASE_URL}/RAIN_GRS_GRS_10_${c.key}.jpg`, {
          method: 'HEAD',
          signal: ctrl.signal,
        });
        return r.ok ? { time: Math.floor(c.ms / 1000), key: c.key, label: c.label } : null;
      } catch {
        return null;
      } finally {
        clearTimeout(t);
      }
    })
  );
  const validGrs = probeResults
    .filter((x): x is { time: number; key: string; label: string } => x !== null)
    .sort((a, b) => a.time - b.time)
    .slice(-6);
  grsFrames.push(...validGrs);

  cachedImgwRadarManifest = { incaFrames, grsFrames, fetchedAt: now };
  return cachedImgwRadarManifest;
}

const AIR_QUALITY_LABELS: ReadonlyArray<{ pl: string; en: string }> = [
  { pl: 'Bardzo dobry', en: 'Very Good' },
  { pl: 'Dobry', en: 'Good' },
  { pl: 'Umiarkowany', en: 'Moderate' },
  { pl: 'Dostateczny', en: 'Fair' },
  { pl: 'Zły', en: 'Poor' },
  { pl: 'Bardzo zły', en: 'Very Poor' },
];

function mapEaqiToLevel(eaqi: number): 0 | 1 | 2 | 3 | 4 | 5 {
  if (eaqi <= 20) return 0;
  if (eaqi <= 40) return 1;
  if (eaqi <= 60) return 2;
  if (eaqi <= 80) return 3;
  if (eaqi <= 100) return 4;
  return 5;
}

let cachedGiosStations: GiosStationRecord[] = [];
let cachedGiosStationsAt = 0;

const GIOS_HEADERS: Record<string, string> = {
  Accept: 'application/ld+json, application/json, */*',
};

function cleanRegionName(raw: string): string {
  const trimmed = raw.trim();
  if (!trimmed) return trimmed;
  const stripped = trimmed.replace(/^(?:wojew[oó]dztwo|woj\.?)\s+/i, '').trim();
  if (!stripped) return trimmed;
  return stripped.charAt(0).toUpperCase() + stripped.slice(1);
}

async function getGiosStationsCached(): Promise<GiosStationRecord[]> {
  const now = Date.now();
  if (cachedGiosStations.length > 0 && now - cachedGiosStationsAt < 6 * 60 * 60_000) {
    return cachedGiosStations;
  }
  const resp = await fetchJsonWithTimeout(GIOS_STATIONS_URL, 6500, GIOS_HEADERS);
  if (resp.status < 200 || resp.status >= 300 || !resp.data || typeof resp.data !== 'object') {
    return cachedGiosStations;
  }
  const list = (resp.data as Record<string, unknown>)['Lista stacji pomiarowych'];
  if (!Array.isArray(list)) return cachedGiosStations;

  const parsed: GiosStationRecord[] = [];
  for (const row of list) {
    if (!row || typeof row !== 'object') continue;
    const r = row as Record<string, unknown>;
    const id = Number(r['Identyfikator stacji']);
    const lat = Number(r['WGS84 φ N']);
    const lng = Number(r['WGS84 λ E']);
    const name = sanitizeShortText(r['Nazwa stacji'], 80);
    if (!Number.isInteger(id) || id <= 0 || !Number.isFinite(lat) || !Number.isFinite(lng)) continue;
    parsed.push({ id, name, lat, lng });
  }
  if (parsed.length > 0) {
    cachedGiosStations = parsed;
    cachedGiosStationsAt = now;
  }
  return cachedGiosStations;
}

async function fetchAirQualityForLocation(lat: number, lng: number): Promise<PublicAirQuality | null> {
  const aqUrl = new URL(OPEN_METEO_AIR_QUALITY_BASE);
  aqUrl.searchParams.set('latitude', lat.toFixed(4));
  aqUrl.searchParams.set('longitude', lng.toFixed(4));
  aqUrl.searchParams.set(
    'current',
    'european_aqi,pm2_5,pm10,alder_pollen,birch_pollen,grass_pollen,mugwort_pollen,ragweed_pollen'
  );

  const openMeteoPromise = fetchJsonWithTimeout(aqUrl.toString(), 5000).catch(() => null);

  const giosPromise: Promise<{ level: 0 | 1 | 2 | 3 | 4 | 5; stationName: string } | null> =
    isInsidePolandBounds(lat, lng)
      ? getGiosStationsCached()
          .then(async (stations) => {
            const candidates = stations
              .map((st) => ({ st, d: haversineKm(lat, lng, st.lat, st.lng) }))
              .filter((entry) => entry.d < 45)
              .sort((a, b) => a.d - b.d)
              .slice(0, 3);
            for (const { st } of candidates) {
              const idxRes = await fetchJsonWithTimeout(`${GIOS_AQINDEX_BASE}/${st.id}`, 4500, GIOS_HEADERS);
              if (idxRes.status < 200 || idxRes.status >= 300 || !idxRes.data || typeof idxRes.data !== 'object') {
                continue;
              }
              const aqIndex = (idxRes.data as Record<string, unknown>)['AqIndex'];
              if (!aqIndex || typeof aqIndex !== 'object') continue;
              const rawVal = Number((aqIndex as Record<string, unknown>)['Wartość indeksu']);
              if (Number.isInteger(rawVal) && rawVal >= 0 && rawVal <= 5) {
                return {
                  level: rawVal as 0 | 1 | 2 | 3 | 4 | 5,
                  stationName: st.name,
                };
              }
            }
            return null;
          })
          .catch(() => null)
      : Promise.resolve(null);

  const [omRes, gios] = await Promise.all([openMeteoPromise, giosPromise]);

  let eaqi: number | null = null;
  let pm25: number | null = null;
  let pm10: number | null = null;
  let pollenLevel: 0 | 1 | 2 | 3 | 4 | null = null;
  let pollenLabelPl = '';
  let pollenLabelEn = '';
  let dominantPollenPl = '';
  let dominantPollenEn = '';
  let dominantPollenGrains: number | null = null;

  if (omRes && omRes.status >= 200 && omRes.status < 300 && omRes.data && typeof omRes.data === 'object') {
    const cur = (omRes.data as Record<string, unknown>).current as Record<string, unknown> | undefined;
    if (cur && typeof cur === 'object') {
      const rawEaqi = Number(cur.european_aqi);
      const rawPm25 = Number(cur.pm2_5);
      const rawPm10 = Number(cur.pm10);
      if (Number.isFinite(rawEaqi) && rawEaqi >= 0) eaqi = Math.round(rawEaqi);
      if (Number.isFinite(rawPm25) && rawPm25 >= 0) pm25 = Math.round(rawPm25 * 10) / 10;
      if (Number.isFinite(rawPm10) && rawPm10 >= 0) pm10 = Math.round(rawPm10 * 10) / 10;

      const pollenSpecs = [
        { key: 'birch_pollen', pl: 'Brzoza', en: 'Birch', low: 5, mod: 20, high: 60, veryHigh: 150 },
        { key: 'grass_pollen', pl: 'Trawy', en: 'Grass', low: 2, mod: 8, high: 20, veryHigh: 50 },
        { key: 'alder_pollen', pl: 'Olcha', en: 'Alder', low: 5, mod: 20, high: 60, veryHigh: 150 },
        { key: 'mugwort_pollen', pl: 'Bylica', en: 'Mugwort', low: 2, mod: 8, high: 20, veryHigh: 50 },
        { key: 'ragweed_pollen', pl: 'Ambrozja', en: 'Ragweed', low: 2, mod: 8, high: 20, veryHigh: 50 },
      ];
      let anyPollen = false;
      let bestLvl: 0 | 1 | 2 | 3 | 4 = 0;
      let bestGrains = 0;
      let bestPl = '';
      let bestEn = '';
      for (const spec of pollenSpecs) {
        if (cur[spec.key] == null) continue;
        const val = Number(cur[spec.key]);
        if (!Number.isFinite(val) || val < 0) continue;
        anyPollen = true;
        const lvl: 0 | 1 | 2 | 3 | 4 =
          val >= spec.veryHigh ? 4 : val >= spec.high ? 3 : val >= spec.mod ? 2 : val >= spec.low ? 1 : 0;
        const rounded = Math.round(val);
        if (lvl > bestLvl || (lvl === bestLvl && rounded > bestGrains)) {
          bestLvl = lvl;
          bestGrains = rounded;
          bestPl = spec.pl;
          bestEn = spec.en;
        }
      }
      if (anyPollen) {
        pollenLevel = bestLvl;
        const labels: Record<0 | 1 | 2 | 3 | 4, { pl: string; en: string }> = {
          0: { pl: 'Brak', en: 'None' },
          1: { pl: 'Niskie', en: 'Low' },
          2: { pl: 'Umiarkowane', en: 'Moderate' },
          3: { pl: 'Wysokie', en: 'High' },
          4: { pl: 'Bardzo wysokie', en: 'Very High' },
        };
        pollenLabelPl = labels[bestLvl].pl;
        pollenLabelEn = labels[bestLvl].en;
        dominantPollenPl = bestLvl > 0 ? bestPl : '';
        dominantPollenEn = bestLvl > 0 ? bestEn : '';
        dominantPollenGrains = bestGrains;
      }
    }
  }

  const pollenExtras =
    pollenLevel !== null
      ? {
          pollenLevel,
          pollenLabelPl,
          pollenLabelEn,
          dominantPollenPl,
          dominantPollenEn,
          dominantPollenGrains,
        }
      : {};

  if (gios) {
    const lbl = AIR_QUALITY_LABELS[gios.level];
    return {
      level: gios.level,
      labelPl: lbl.pl,
      labelEn: lbl.en,
      eaqi,
      pm25,
      pm10,
      source: 'GIOŚ',
      stationName: gios.stationName || undefined,
      ...pollenExtras,
    };
  }

  if (eaqi !== null) {
    const level = mapEaqiToLevel(eaqi);
    const lbl = AIR_QUALITY_LABELS[level];
    return {
      level,
      labelPl: lbl.pl,
      labelEn: lbl.en,
      eaqi,
      pm25,
      pm10,
      source: 'Open-Meteo',
      ...pollenExtras,
    };
  }

  return null;
}

function parseLang(raw: unknown): 'pl' | 'en' {
  return raw === 'pl' ? 'pl' : 'en';
}

function getNominatimHeaders(lang: 'pl' | 'en'): Record<string, string> {
  return {
    'User-Agent': 'AutoWeather/1.2',
    'Accept-Language': lang,
  };
}

function getOwmApiKey(): string {
  return (process.env.OPENWEATHER_API_KEY || '').trim();
}

function getGoogleMapsApiKey(): string {
  return (process.env.GOOGLE_MAPS_API_KEY || process.env.VITE_GOOGLE_MAPS_API_KEY || '').trim();
}

function parseFiniteCoord(raw: unknown, min: number, max: number): number | null {
  if (typeof raw !== 'string' && typeof raw !== 'number') return null;
  const num = Number(raw);
  if (!Number.isFinite(num) || num < min || num > max) return null;
  return num;
}

function parseIntInRange(raw: unknown, min: number, max: number): number | null {
  if (typeof raw !== 'string') return null;
  if (!/^\d+$/.test(raw)) return null;
  const num = Number.parseInt(raw, 10);
  if (!Number.isSafeInteger(num) || num < min || num > max) return null;
  return num;
}

async function fetchJsonWithTimeout(
  url: string,
  timeoutMs = 10000,
  extraHeaders?: Record<string, string>
): Promise<{ status: number; data: unknown }> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    const res = await fetch(url, {
      signal: controller.signal,
      headers: { Accept: 'application/json', ...(extraHeaders || {}) },
    });
    const text = await res.text();
    let parsed: unknown = null;
    try {
      parsed = JSON.parse(text);
    } catch {
      parsed = { raw: text.slice(0, 200) };
    }
    return { status: res.status, data: parsed };
  } finally {
    clearTimeout(timer);
  }
}

async function startServer() {
  const app = express();
  const httpServer = http.createServer(app);
  app.disable('x-powered-by');
  app.use(express.json({ limit: '64kb' }));

  // 1. Provider capability status (never leaks secrets)
  app.get('/api/providers', (_req: Request, res: Response) => {
    res.json({
      openMeteoConfigured: true,
      rainViewerConfigured: true,
      openWeatherConfigured: getOwmApiKey().length > 0,
      googleWeatherConfigured: getGoogleMapsApiKey().length > 0,
    });
  });

  // 2. Live Weather proxy (Open-Meteo, IMGW-PIB, OpenWeatherMap, or Google Maps Weather API)
  app.get('/api/weather', async (req: Request, res: Response) => {
    const provider =
      req.query.provider === 'openweathermap'
        ? 'openweathermap'
        : req.query.provider === 'google-weather'
        ? 'google-weather'
        : req.query.provider === 'imgw'
        ? 'imgw'
        : 'open-meteo';
    const lang = parseLang(req.query.lang);
    const lat = parseFiniteCoord(req.query.lat, -90, 90);
    const lng = parseFiniteCoord(req.query.lng, -180, 180);

    if (lat === null || lng === null) {
      res.status(400).json({ error: 'Invalid latitude or longitude.' });
      return;
    }

    const cityName = sanitizeShortText(req.query.city, 64);
    const regionName = sanitizeShortText(req.query.region, 64);

    const imgwWarningsPromise: Promise<PublicImgwWarning[]> = isInsidePolandBounds(lat, lng)
      ? getImgwWarningsCached()
          .then((all) => matchImgwWarningsForLocation(all, lat, lng, cityName, regionName))
          .catch(() => [])
      : Promise.resolve([]);

    const airQualityPromise: Promise<PublicAirQuality | null> = fetchAirQualityForLocation(lat, lng).catch(
      () => null
    );

    try {
      if (provider === 'open-meteo' || provider === 'imgw') {
        const url = new URL(OPEN_METEO_WEATHER_BASE);
        url.searchParams.set('latitude', lat.toFixed(4));
        url.searchParams.set('longitude', lng.toFixed(4));
        url.searchParams.set('timezone', 'auto');
        url.searchParams.set('forecast_days', '7');
        url.searchParams.set('past_hours', '12');
        url.searchParams.set(
          'current',
          [
            'temperature_2m',
            'apparent_temperature',
            'relative_humidity_2m',
            'dew_point_2m',
            'precipitation',
            'rain',
            'weather_code',
            'pressure_msl',
            'surface_pressure',
            'wind_speed_10m',
            'wind_direction_10m',
            'wind_gusts_10m',
            'visibility',
            'uv_index',
            'is_day',
          ].join(',')
        );
        url.searchParams.set('minutely_15', 'precipitation,weather_code');
        url.searchParams.set('forecast_minutely_15', '8');
        url.searchParams.set(
          'hourly',
          'temperature_2m,apparent_temperature,relative_humidity_2m,dew_point_2m,pressure_msl,precipitation_probability,precipitation,weather_code,wind_speed_10m,visibility,is_day,cape'
        );
        url.searchParams.set(
          'daily',
          'weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,precipitation_probability_max,wind_speed_10m_max,sunrise,sunset'
        );

        const [upstream, imgwStations, imgwWarnings, airQuality] = await Promise.all([
          fetchJsonWithTimeout(url.toString()),
          provider === 'imgw' ? getImgwStationsCached().catch(() => []) : Promise.resolve([]),
          imgwWarningsPromise,
          airQualityPromise,
        ]);
        if (upstream.status < 200 || upstream.status >= 300) {
          res.status(502).json({ error: 'Open-Meteo service unavailable.' });
          return;
        }
        let imgwStation: ImgwStationRecord | null = null;
        if (provider === 'imgw' && imgwStations.length > 0) {
          let bestDist = 85;
          for (const st of imgwStations) {
            if (st.tempC === null && st.rain10MinMm === null) continue;
            const d = haversineKm(lat, lng, st.lat, st.lng);
            if (d < bestDist) {
              bestDist = d;
              imgwStation = st;
            }
          }
        }
        res.setHeader('Cache-Control', 'public, max-age=180');
        res.json({
          provider,
          apiVersion: provider === 'imgw' ? 'imgw-pib-v1' : 'v1',
          payload: upstream.data,
          imgwStation,
          imgwWarnings,
          airQuality,
        });
        return;
      }

      if (provider === 'google-weather') {
        const gmKey = getGoogleMapsApiKey();
        if (!gmKey) {
          res.status(503).json({
            error: 'GOOGLE_WEATHER_API_KEY_MISSING',
            message: 'Configure GOOGLE_MAPS_API_KEY in Settings -> Secrets to enable Google Maps Weather.',
          });
          return;
        }

        const curUrl = new URL(GOOGLE_WEATHER_CURRENT_BASE);
        curUrl.searchParams.set('key', gmKey);
        curUrl.searchParams.set('location.latitude', lat.toFixed(4));
        curUrl.searchParams.set('location.longitude', lng.toFixed(4));
        curUrl.searchParams.set('unitsSystem', 'METRIC');
        curUrl.searchParams.set('languageCode', lang);

        const hrUrl = new URL(GOOGLE_WEATHER_HOURS_BASE);
        hrUrl.searchParams.set('key', gmKey);
        hrUrl.searchParams.set('location.latitude', lat.toFixed(4));
        hrUrl.searchParams.set('location.longitude', lng.toFixed(4));
        hrUrl.searchParams.set('unitsSystem', 'METRIC');
        hrUrl.searchParams.set('hours', '24');
        hrUrl.searchParams.set('pageSize', '24');
        hrUrl.searchParams.set('languageCode', lang);

        const dyUrl = new URL(GOOGLE_WEATHER_DAYS_BASE);
        dyUrl.searchParams.set('key', gmKey);
        dyUrl.searchParams.set('location.latitude', lat.toFixed(4));
        dyUrl.searchParams.set('location.longitude', lng.toFixed(4));
        dyUrl.searchParams.set('unitsSystem', 'METRIC');
        dyUrl.searchParams.set('days', '7');
        dyUrl.searchParams.set('pageSize', '7');
        dyUrl.searchParams.set('languageCode', lang);

        const [curRes, hrRes, dyRes] = await Promise.all([
          fetchJsonWithTimeout(curUrl.toString(), 10000, GOOGLE_MAPS_SOLUTION_HEADER),
          fetchJsonWithTimeout(hrUrl.toString(), 10000, GOOGLE_MAPS_SOLUTION_HEADER),
          fetchJsonWithTimeout(dyUrl.toString(), 10000, GOOGLE_MAPS_SOLUTION_HEADER),
        ]);

        if (curRes.status === 429 || hrRes.status === 429 || dyRes.status === 429) {
          res.status(429).json({
            error: 'GOOGLE_WEATHER_QUOTA_EXCEEDED',
            message: 'Unable to load Google Maps Weather data. Please check your network or API quota.',
          });
          return;
        }
        if (
          curRes.status === 401 ||
          curRes.status === 403 ||
          hrRes.status === 401 ||
          hrRes.status === 403 ||
          dyRes.status === 401 ||
          dyRes.status === 403
        ) {
          res.status(403).json({
            error: 'GOOGLE_WEATHER_API_KEY_INVALID',
            message:
              'Google Maps Weather API rejected the configured key. Verify the Weather API is enabled on your project.',
          });
          return;
        }
        if (
          curRes.status < 200 ||
          curRes.status >= 300 ||
          hrRes.status < 200 ||
          hrRes.status >= 300 ||
          dyRes.status < 200 ||
          dyRes.status >= 300
        ) {
          res.status(502).json({ error: 'Google Maps Weather API service unavailable.' });
          return;
        }

        const [imgwWarnings, airQuality] = await Promise.all([imgwWarningsPromise, airQualityPromise]);
        res.setHeader('Cache-Control', 'public, max-age=180');
        res.json({
          provider: 'google-weather',
          apiVersion: 'google-weather-v1',
          payload: {
            current: curRes.data,
            hours: hrRes.data,
            days: dyRes.data,
          },
          imgwWarnings,
          airQuality,
        });
        return;
      }

      // OpenWeatherMap (server-side API key only)
      const apiKey = getOwmApiKey();
      if (!apiKey) {
        res.status(503).json({
          error: 'OPENWEATHER_API_KEY_MISSING',
          message: 'Configure OPENWEATHER_API_KEY in Settings -> Secrets to enable OpenWeatherMap.',
        });
        return;
      }

      // Try One Call 3.0 first (true 1-minute rain + 48h hourly + 8-day daily)
      const oneCallUrl = new URL(OWM_ONECALL_BASE);
      oneCallUrl.searchParams.set('lat', lat.toFixed(4));
      oneCallUrl.searchParams.set('lon', lng.toFixed(4));
      oneCallUrl.searchParams.set('units', 'metric');
      oneCallUrl.searchParams.set('lang', lang);
      oneCallUrl.searchParams.set('appid', apiKey);

      const oneCall = await fetchJsonWithTimeout(oneCallUrl.toString());
      if (oneCall.status >= 200 && oneCall.status < 300) {
        const [imgwWarnings, airQuality] = await Promise.all([imgwWarningsPromise, airQualityPromise]);
        res.setHeader('Cache-Control', 'public, max-age=180');
        res.json({
          provider: 'openweathermap',
          apiVersion: 'onecall-3.0',
          payload: oneCall.data,
          imgwWarnings,
          airQuality,
        });
        return;
      }

      // Seamless fallback to Free-Tier OpenWeatherMap 2.5 (Current + 5-day/3-hour forecast)
      const currentUrl = new URL(OWM_CURRENT_BASE);
      currentUrl.searchParams.set('lat', lat.toFixed(4));
      currentUrl.searchParams.set('lon', lng.toFixed(4));
      currentUrl.searchParams.set('units', 'metric');
      currentUrl.searchParams.set('lang', lang);
      currentUrl.searchParams.set('appid', apiKey);

      const forecastUrl = new URL(OWM_FORECAST_BASE);
      forecastUrl.searchParams.set('lat', lat.toFixed(4));
      forecastUrl.searchParams.set('lon', lng.toFixed(4));
      forecastUrl.searchParams.set('units', 'metric');
      forecastUrl.searchParams.set('lang', lang);
      forecastUrl.searchParams.set('appid', apiKey);

      const [curRes, fcRes, imgwWarnings, airQuality] = await Promise.all([
        fetchJsonWithTimeout(currentUrl.toString()),
        fetchJsonWithTimeout(forecastUrl.toString()),
        imgwWarningsPromise,
        airQualityPromise,
      ]);

      if (curRes.status === 401 || fcRes.status === 401) {
        res.status(401).json({
          error: 'OPENWEATHER_API_KEY_INVALID',
          message: 'OpenWeatherMap rejected the configured OPENWEATHER_API_KEY.',
        });
        return;
      }
      if (curRes.status < 200 || curRes.status >= 300 || fcRes.status < 200 || fcRes.status >= 300) {
        res.status(502).json({ error: 'OpenWeatherMap service unavailable.' });
        return;
      }

      res.setHeader('Cache-Control', 'public, max-age=180');
      res.json({
        provider: 'openweathermap',
        apiVersion: '2.5',
        payload: {
          current: curRes.data,
          forecast: fcRes.data,
        },
        imgwWarnings,
        airQuality,
      });
    } catch {
      res.status(502).json({ error: 'Unable to fetch weather data from upstream provider.' });
    }
  });

  // 2b. Official IMGW-PIB live meteorological warnings proxy (filtered by Poland location / TERYT)
  app.get('/api/imgw/warnings', async (req: Request, res: Response) => {
    const lat = parseFiniteCoord(req.query.lat, -90, 90);
    const lng = parseFiniteCoord(req.query.lng, -180, 180);
    if (lat === null || lng === null) {
      res.status(400).json({ error: 'Invalid latitude or longitude.' });
      return;
    }
    const cityName = sanitizeShortText(req.query.city, 64);
    const regionName = sanitizeShortText(req.query.region, 64);
    try {
      if (!isInsidePolandBounds(lat, lng)) {
        res.setHeader('Cache-Control', 'public, max-age=300');
        res.json({ warnings: [] });
        return;
      }
      const all = await getImgwWarningsCached();
      const warnings = matchImgwWarningsForLocation(all, lat, lng, cityName, regionName);
      res.setHeader('Cache-Control', 'public, max-age=180');
      res.json({ warnings });
    } catch {
      res.status(502).json({ error: 'Unable to fetch IMGW meteorological warnings.', warnings: [] });
    }
  });

  // 3. RainViewer live radar manifest proxy
  app.get('/api/radar/rainviewer', async (_req: Request, res: Response) => {
    try {
      const upstream = await fetchJsonWithTimeout(RAINVIEWER_MANIFEST_URL);
      if (upstream.status < 200 || upstream.status >= 300) {
        res.status(502).json({ error: 'RainViewer radar manifest unavailable.' });
        return;
      }
      res.setHeader('Cache-Control', 'public, max-age=120');
      res.json(upstream.data);
    } catch {
      res.status(502).json({ error: 'Unable to fetch RainViewer manifest.' });
    }
  });

  // 3b. IMGW-PIB live INCA + RainGRS 10m (VIDEO_GRS10) radar manifest
  app.get('/api/radar/imgw', async (_req: Request, res: Response) => {
    try {
      const manifest = await getImgwRadarManifestCached();
      res.setHeader('Cache-Control', 'public, max-age=120');
      res.json(manifest);
    } catch {
      res.status(502).json({ error: 'Unable to fetch IMGW-PIB radar manifest.' });
    }
  });

  // 3c. IMGW-PIB RainGRS 10m frame proxy (strict timestamp key validation prevents SSRF)
  app.get('/api/radar/imgw-grs/:key', async (req: Request, res: Response) => {
    const key = typeof req.params.key === 'string' ? req.params.key : '';
    if (!/^\d{4}-\d{2}-\d{2}_\d{2}_\d{2}_00$/.test(key)) {
      res.status(400).json({ error: 'Invalid IMGW RainGRS timestamp key.' });
      return;
    }
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 8000);
    try {
      const upstream = await fetch(`${IMGW_GRS_BASE_URL}/RAIN_GRS_GRS_10_${key}.jpg`, {
        signal: controller.signal,
      });
      if (!upstream.ok) {
        res.status(502).end();
        return;
      }
      const buf = Buffer.from(await upstream.arrayBuffer());
      res.setHeader('Content-Type', 'image/jpeg');
      res.setHeader('Cache-Control', 'public, max-age=600');
      res.send(buf);
    } catch {
      res.status(502).end();
    } finally {
      clearTimeout(timer);
    }
  });

  // 4. OpenWeatherMap Precipitation Tile proxy (keeps API key strictly on server)
  app.get('/api/radar/owm-tile/:z/:x/:y', async (req: Request, res: Response) => {
    const apiKey = getOwmApiKey();
    if (!apiKey) {
      res.status(503).json({ error: 'OPENWEATHER_API_KEY_MISSING' });
      return;
    }

    const z = parseIntInRange(req.params.z, 1, 12);
    if (z === null) {
      res.status(400).json({ error: 'Invalid zoom level.' });
      return;
    }
    const maxTile = (1 << z) - 1;
    const x = parseIntInRange(req.params.x, 0, maxTile);
    const y = parseIntInRange(req.params.y, 0, maxTile);
    if (x === null || y === null) {
      res.status(400).json({ error: 'Invalid tile coordinates.' });
      return;
    }

    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 8000);
    try {
      const tileUrl = new URL(`${OWM_TILE_BASE}/${z}/${x}/${y}.png`);
      tileUrl.searchParams.set('appid', apiKey);
      const upstream = await fetch(tileUrl.toString(), { signal: controller.signal });
      if (!upstream.ok) {
        res.status(502).end();
        return;
      }
      const buf = Buffer.from(await upstream.arrayBuffer());
      res.setHeader('Content-Type', 'image/png');
      res.setHeader('Cache-Control', 'public, max-age=300');
      res.send(buf);
    } catch {
      res.status(502).end();
    } finally {
      clearTimeout(timer);
    }
  });

  // 5. Cities & Places Geocoding proxy (Open-Meteo / OpenWeatherMap + Nominatim place fallback)
  app.get('/api/geocode', async (req: Request, res: Response) => {
    const rawQuery = typeof req.query.q === 'string' ? req.query.q.trim() : '';
    if (rawQuery.length < 2 || rawQuery.length > 80) {
      res.status(400).json({ error: 'Query must be between 2 and 80 characters.' });
      return;
    }
    const provider = req.query.provider === 'openweathermap' ? 'openweathermap' : 'open-meteo';
    const lang = parseLang(req.query.lang);

    type PlaceItem = {
      name: string;
      region: string;
      country: string;
      lat: number;
      lng: number;
      placeType?: string;
    };

    const collected: PlaceItem[] = [];
    const pushUnique = (item: PlaceItem) => {
      if (!Number.isFinite(item.lat) || !Number.isFinite(item.lng)) return;
      const cleanName = item.name.trim();
      if (!cleanName) return;
      const dup = collected.some(
        (existing) =>
          existing.name.toLowerCase() === cleanName.toLowerCase() &&
          Math.abs(existing.lat - item.lat) < 0.06 &&
          Math.abs(existing.lng - item.lng) < 0.06
      );
      if (!dup) {
        collected.push({
          ...item,
          name: cleanName.slice(0, 60),
          region: item.region.trim().slice(0, 60),
          country: item.country.trim().slice(0, 50),
        });
      }
    };

    try {
      const apiKey = getOwmApiKey();
      if (provider === 'openweathermap' && apiKey) {
        const url = new URL(OWM_GEOCODE_BASE);
        url.searchParams.set('q', rawQuery);
        url.searchParams.set('limit', '6');
        url.searchParams.set('appid', apiKey);
        const upstream = await fetchJsonWithTimeout(url.toString());
        if (upstream.status >= 200 && upstream.status < 300 && Array.isArray(upstream.data)) {
          (upstream.data as Array<Record<string, unknown>>).forEach((item) => {
            pushUnique({
              name: String(item.name || rawQuery),
              region: String(item.state || item.country || ''),
              country: String(item.country || ''),
              lat: Number(item.lat),
              lng: Number(item.lon),
              placeType: 'City',
            });
          });
        }
      }

      if (collected.length < 4) {
        const url = new URL(OPEN_METEO_GEOCODE_BASE);
        url.searchParams.set('name', rawQuery);
        url.searchParams.set('count', '6');
        url.searchParams.set('language', lang);
        url.searchParams.set('format', 'json');
        const upstream = await fetchJsonWithTimeout(url.toString());
        if (upstream.status >= 200 && upstream.status < 300) {
          const body = upstream.data as { results?: Array<Record<string, unknown>> };
          (body.results || []).forEach((item) => {
            pushUnique({
              name: String(item.name || rawQuery),
              region: String(item.admin1 || item.admin2 || item.country || ''),
              country: String(item.country || ''),
              lat: Number(item.latitude),
              lng: Number(item.longitude),
              placeType: 'City',
            });
          });
        }
      }

      // Supplement with Nominatim so landmarks, districts, towns, airports, and places resolve accurately
      if (collected.length < 3) {
        const nomUrl = new URL(NOMINATIM_SEARCH_BASE);
        nomUrl.searchParams.set('q', rawQuery);
        nomUrl.searchParams.set('format', 'jsonv2');
        nomUrl.searchParams.set('addressdetails', '1');
        nomUrl.searchParams.set('limit', '5');
        const nomRes = await fetchJsonWithTimeout(nomUrl.toString(), 8000, getNominatimHeaders(lang));
        if (nomRes.status >= 200 && nomRes.status < 300 && Array.isArray(nomRes.data)) {
          (nomRes.data as Array<Record<string, unknown>>).forEach((item) => {
            const addr = (item.address || {}) as Record<string, unknown>;
            const displayFirst = String(item.name || String(item.display_name || '').split(',')[0] || rawQuery);
            const locality =
              String(
                addr.city ||
                  addr.town ||
                  addr.village ||
                  addr.municipality ||
                  addr.state ||
                  addr.county ||
                  ''
              );
            const country = String(addr.country || '');
            const region =
              locality && locality.toLowerCase() !== displayFirst.toLowerCase()
                ? locality
                : String(addr.state || addr.county || country || 'Saved Place');
            const rawType = String(item.type || item.category || 'Place');
            const prettyType = rawType
              .replace(/_/g, ' ')
              .replace(/\b\w/g, (ch) => ch.toUpperCase())
              .slice(0, 24);
            pushUnique({
              name: displayFirst,
              region: cleanRegionName(region),
              country,
              lat: Number(item.lat),
              lng: Number(item.lon),
              placeType: prettyType,
            });
          });
        }
      }

      res.setHeader('Cache-Control', 'public, max-age=300');
      res.json({ results: collected.slice(0, 6) });
    } catch {
      res.status(502).json({ error: 'Unable to search cities and places.' });
    }
  });

  // 6. Reverse Geocoding proxy for Current Location (GPS -> readable city/place name)
  app.get('/api/reverse-geocode', async (req: Request, res: Response) => {
    const lat = parseFiniteCoord(req.query.lat, -90, 90);
    const lng = parseFiniteCoord(req.query.lng, -180, 180);
    if (lat === null || lng === null) {
      res.status(400).json({ error: 'Invalid latitude or longitude.' });
      return;
    }
    const provider = req.query.provider === 'openweathermap' ? 'openweathermap' : 'open-meteo';
    const lang = parseLang(req.query.lang);

    try {
      const apiKey = getOwmApiKey();
      if (provider === 'openweathermap' && apiKey) {
        const owmUrl = new URL(OWM_REVERSE_GEOCODE_BASE);
        owmUrl.searchParams.set('lat', lat.toFixed(5));
        owmUrl.searchParams.set('lon', lng.toFixed(5));
        owmUrl.searchParams.set('limit', '1');
        owmUrl.searchParams.set('appid', apiKey);
        const owmRes = await fetchJsonWithTimeout(owmUrl.toString(), 8000);
        if (owmRes.status >= 200 && owmRes.status < 300 && Array.isArray(owmRes.data) && owmRes.data.length > 0) {
          const first = owmRes.data[0] as Record<string, unknown>;
          res.setHeader('Cache-Control', 'public, max-age=300');
          res.json({
            place: {
              name: String(first.name || 'Current Location').slice(0, 60),
              region: String(first.state || first.country || 'GPS Location').slice(0, 60),
              country: String(first.country || '').slice(0, 50),
              lat,
              lng,
              placeType: 'Current Location',
            },
          });
          return;
        }
      }

      const nomUrl = new URL(NOMINATIM_REVERSE_BASE);
      nomUrl.searchParams.set('lat', lat.toFixed(5));
      nomUrl.searchParams.set('lon', lng.toFixed(5));
      nomUrl.searchParams.set('format', 'jsonv2');
      nomUrl.searchParams.set('zoom', '14');
      nomUrl.searchParams.set('addressdetails', '1');
      const nomRes = await fetchJsonWithTimeout(nomUrl.toString(), 8000, getNominatimHeaders(lang));
      if (nomRes.status >= 200 && nomRes.status < 300 && nomRes.data && typeof nomRes.data === 'object') {
        const body = nomRes.data as Record<string, unknown>;
        const addr = (body.address || {}) as Record<string, unknown>;
        const cityLike = String(
          addr.city ||
            addr.town ||
            addr.village ||
            addr.municipality ||
            addr.suburb ||
            addr.neighbourhood ||
            addr.county ||
            body.name ||
            'Current Location'
        ).trim();
        const region = String(
          addr.state || addr.region || addr.county || addr.country || 'GPS Location'
        ).trim();
        const country = String(addr.country || '').trim();
        res.setHeader('Cache-Control', 'public, max-age=300');
        res.json({
          place: {
            name: (cityLike || 'Current Location').slice(0, 60),
            region: cleanRegionName(region || 'GPS Location').slice(0, 60),
            country: country.slice(0, 50),
            lat,
            lng,
            placeType: 'Current Location',
          },
        });
        return;
      }

      res.json({
        place: {
          name: 'Current Location',
          region: `${lat.toFixed(2)}°, ${lng.toFixed(2)}°`,
          country: '',
          lat,
          lng,
          placeType: 'Current Location',
        },
      });
    } catch {
      res.json({
        place: {
          name: 'Current Location',
          region: `${lat.toFixed(2)}°, ${lng.toFixed(2)}°`,
          country: '',
          lat,
          lng,
          placeType: 'Current Location',
        },
      });
    }
  });

  // 7. Gemini spoken forecast & rain briefing (text summary + natural Gemini TTS audio)
  app.post('/api/gemini/briefing', async (req: Request, res: Response) => {
    const clients = getGeminiClients();
    if (!clients) {
      res.status(503).json({
        error: 'GEMINI_API_KEY_MISSING',
        message: 'GEMINI_API_KEY is not configured in Settings -> Secrets.',
      });
      return;
    }

    const body = (req.body && typeof req.body === 'object' ? req.body : {}) as Record<string, unknown>;
    const lang = body.lang === 'pl' ? 'pl' : 'en';
    const units = body.units === 'imperial' ? 'imperial' : 'metric';
    const cityName = sanitizeShortText(body.cityName, 64);
    if (!cityName) {
      res.status(400).json({ error: 'INVALID_REQUEST', message: 'cityName is required.' });
      return;
    }

    const tempC = sanitizeFiniteNumber(body.tempC, 0);
    const feelsLikeC = sanitizeFiniteNumber(body.feelsLikeC, tempC);
    const condition = sanitizeShortText(body.condition, 32) || 'cloudy';
    const conditionLabel = sanitizeShortText(body.conditionLabel, 64) || condition;
    const rainRateMmH = Math.max(0, sanitizeFiniteNumber(body.rainRateMmH, 0));
    const rainHeadline = sanitizeShortText(body.rainSummaryHeadline, 140);
    const rainSubtext = sanitizeShortText(body.rainSummarySubtext, 220);
    const roadCondition = sanitizeShortText(body.roadCondition, 48);
    const wiperRec = sanitizeShortText(body.wiperRecommendation, 48);
    const drivingAdvisory = sanitizeShortText(body.drivingAdvisory, 200);
    const visibilityKm = Math.max(0, sanitizeFiniteNumber(body.visibilityKm, 10));
    const windKmh = Math.max(0, sanitizeFiniteNumber(body.windKmh, 0));
    const windGustKmh = Math.max(0, sanitizeFiniteNumber(body.windGustKmh, windKmh));
    const highC = sanitizeFiniteNumber(body.highC, tempC);
    const lowC = sanitizeFiniteNumber(body.lowC, tempC);

    const nowcastArr = Array.isArray(body.nowcast60m)
      ? body.nowcast60m.slice(0, 12).map((slot) => {
          const item = (slot && typeof slot === 'object' ? slot : {}) as Record<string, unknown>;
          return {
            min: sanitizeFiniteNumber(item.minuteOffset, 0),
            mmH: Math.max(0, sanitizeFiniteNumber(item.rateMmH, 0)),
            prob: Math.max(0, Math.min(100, Math.round(sanitizeFiniteNumber(item.probability, 0)))),
          };
        })
      : [];

    const nextHoursArr = Array.isArray(body.nextHours)
      ? body.nextHours.slice(0, 6).map((slot) => {
          const item = (slot && typeof slot === 'object' ? slot : {}) as Record<string, unknown>;
          return {
            time: sanitizeShortText(item.time, 16),
            tempC: sanitizeFiniteNumber(item.tempC, tempC),
            condition: sanitizeShortText(item.condition, 24),
            precipProb: Math.max(0, Math.min(100, Math.round(sanitizeFiniteNumber(item.precipProb, 0)))),
            mmH: Math.max(0, sanitizeFiniteNumber(item.precipMmH, 0)),
          };
        })
      : [];

    const peakNowcast = nowcastArr.reduce((acc, s) => (s.mmH > acc ? s.mmH : acc), 0);
    const tempUnit = units === 'imperial' ? 'Fahrenheit' : 'Celsius';
    const speedUnit = units === 'imperial' ? 'mph' : 'km/h';
    const displayTemp = units === 'imperial' ? Math.round((tempC * 9) / 5 + 32) : Math.round(tempC);
    const displayFeels = units === 'imperial' ? Math.round((feelsLikeC * 9) / 5 + 32) : Math.round(feelsLikeC);
    const displayHigh = units === 'imperial' ? Math.round((highC * 9) / 5 + 32) : Math.round(highC);
    const displayLow = units === 'imperial' ? Math.round((lowC * 9) / 5 + 32) : Math.round(lowC);
    const displayWind = units === 'imperial' ? Math.round(windKmh * 0.621371) : Math.round(windKmh);
    const displayGust = units === 'imperial' ? Math.round(windGustKmh * 0.621371) : Math.round(windGustKmh);
    const displayVis =
      units === 'imperial' ? `${(visibilityKm * 0.621371).toFixed(1)} miles` : `${visibilityKm.toFixed(1)} km`;

    const imgwWarningsArr = Array.isArray(body.imgwWarnings)
      ? body.imgwWarnings.slice(0, 3).map((entry) => {
          const item = (entry && typeof entry === 'object' ? entry : {}) as Record<string, unknown>;
          return {
            event: sanitizeShortText(item.event, 80),
            level: Math.max(1, Math.min(3, Math.round(sanitizeFiniteNumber(item.level, 1)))),
            probability: Math.max(0, Math.min(100, Math.round(sanitizeFiniteNumber(item.probability, 0)))),
            validTo: sanitizeShortText(item.validToShort || item.validTo, 32),
            description: sanitizeShortText(item.description, 220),
          };
        })
      : [];

    const languageDirective =
      lang === 'pl'
        ? 'Speak naturally in Polish (polski). Use natural Polish phrasing for temperatures, rain timing, and road safety.'
        : 'Speak naturally in English. Use clear, concise phrasing for temperatures, rain timing, and road safety.';

    const systemInstruction = [
      'You are an in-car Android Auto weather voice copilot.',
      languageDirective,
      'Produce ONLY the spoken weather and rain briefing in 2 to 3 short, natural sentences (max 60 words).',
      'Always cover: (1) current temperature and condition, (2) 60-minute rain, snow, sleet, or fog outlook with timing if any is expected, and (3) any active IMGW meteorological warning (if present) or a quick road/visibility tip.',
      'Plain spoken prose only: no markdown, no bullet points, no emojis, no introductory greetings like "Hello driver".',
    ].join(' ');

    const telemetryPrompt = JSON.stringify({
      city: cityName,
      units: { tempUnit, speedUnit },
      current: {
        temp: displayTemp,
        feelsLike: displayFeels,
        todayHigh: displayHigh,
        todayLow: displayLow,
        condition,
        conditionLabel,
        rainRateMmH: Number(rainRateMmH.toFixed(1)),
        peakNextHourMmH: Number(peakNowcast.toFixed(1)),
        rainHeadline,
        rainSubtext,
        roadCondition,
        wiperRecommendation: wiperRec,
        drivingAdvisory,
        visibility: displayVis,
        wind: `${displayWind} ${speedUnit}`,
        gusts: `${displayGust} ${speedUnit}`,
      },
      nowcast60m: nowcastArr,
      nextHours: nextHoursArr,
      imgwWarnings: imgwWarningsArr,
    });

    try {
      const textResp = await clients.ai.models.generateContent({
        model: GEMINI_TEXT_MODEL,
        contents: `Generate a concise spoken driving weather and precipitation briefing from this live telemetry:\n${telemetryPrompt}`,
        config: {
          systemInstruction,
          thinkingConfig: { thinkingLevel: ThinkingLevel.LOW },
        },
      });

      const script = (textResp.text || '').replace(/\s+/g, ' ').trim();
      if (!script) {
        res.status(502).json({
          error: 'GEMINI_EMPTY_RESPONSE',
          message: 'Gemini did not return a weather briefing script.',
        });
        return;
      }

      // Synthesize natural voice audio with gemini-3.8-flash-lite-tts (v1beta unary WAV)
      let audioBase64: string | null = null;
      let mimeType: string | null = null;
      try {
        const ttsResp = await clients.ttsAi.models.generateContent({
          model: GEMINI_TTS_MODEL,
          contents: script,
          config: {
            responseModalities: ['AUDIO'],
            speechConfig: {
              voiceConfig: {
                prebuiltVoiceConfig: { voiceName: 'Kore' },
              },
            },
            speechMetadata: {
              style: 'Calm, crisp, helpful in-car Android Auto weather copilot',
            },
          } as Record<string, unknown>,
        });

        const parts = ttsResp.candidates?.[0]?.content?.parts || [];
        for (const part of parts) {
          if (part.inlineData?.data) {
            audioBase64 = part.inlineData.data;
            mimeType = part.inlineData.mimeType || 'audio/wav';
            break;
          }
        }
      } catch (ttsErr) {
        console.warn('Gemini TTS synthesis failed, returning script for client speech fallback:', ttsErr);
      }

      res.json({
        script,
        audioBase64,
        mimeType,
        model: GEMINI_TEXT_MODEL,
        ttsModel: GEMINI_TTS_MODEL,
      });
    } catch (err) {
      const status =
        typeof (err as { status?: number })?.status === 'number'
          ? (err as { status: number }).status
          : 502;
      const errMsg =
        err instanceof Error ? err.message : 'Unable to generate Gemini weather briefing.';
      console.error('Gemini briefing error:', errMsg);
      res.status(status >= 400 && status < 600 ? status : 502).json({
        error: 'GEMINI_BRIEFING_FAILED',
        message: errMsg.slice(0, 220),
      });
    }
  });

  if (!IS_PROD) {
    // Purge any stale dev-sw.js previously registered by vite-plugin-pwa devOptions
    app.get('/dev-sw.js', (_req: Request, res: Response) => {
      res.setHeader('Content-Type', 'application/javascript; charset=utf-8');
      res.setHeader('Cache-Control', 'no-store');
      res.send(
        `self.addEventListener('install', () => self.skipWaiting());
self.addEventListener('activate', (event) => {
  event.waitUntil((async () => {
    try {
      const keys = await caches.keys();
      await Promise.all(keys.map((k) => caches.delete(k)));
      await self.registration.unregister();
    } catch (_) {}
  })());
});`
      );
    });

    const { createServer: createViteServer } = await import('vite');
    const vite = await createViteServer({
      server: {
        middlewareMode: true,
        allowedHosts: true,
        hmr: process.env.DISABLE_HMR === 'true' ? false : { server: httpServer },
      },
      appType: 'spa',
    });
    app.use(vite.middlewares);
  } else {
    const distDir = path.resolve(__dirname, 'dist');
    app.use(express.static(distDir));
    app.get('*', (_req: Request, res: Response) => {
      const indexFile = path.join(distDir, 'index.html');
      if (fs.existsSync(indexFile)) {
        res.sendFile(indexFile);
      } else {
        res.status(404).send('Build output not found.');
      }
    });
  }

  httpServer.listen(PORT, '0.0.0.0', () => {
    console.log(`Auto Weather server running on http://0.0.0.0:${PORT}`);
  });
}

startServer();
