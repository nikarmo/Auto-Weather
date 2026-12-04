import 'dotenv/config';
import express, { type Request, type Response } from 'express';
import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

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
    });
  });

  // 2. Live Weather proxy (Open-Meteo or OpenWeatherMap)
  app.get('/api/weather', async (req: Request, res: Response) => {
    const provider = req.query.provider === 'openweathermap' ? 'openweathermap' : 'open-meteo';
    const lang = parseLang(req.query.lang);
    const lat = parseFiniteCoord(req.query.lat, -90, 90);
    const lng = parseFiniteCoord(req.query.lng, -180, 180);

    if (lat === null || lng === null) {
      res.status(400).json({ error: 'Invalid latitude or longitude.' });
      return;
    }

    try {
      if (provider === 'open-meteo') {
        const url = new URL(OPEN_METEO_WEATHER_BASE);
        url.searchParams.set('latitude', lat.toFixed(4));
        url.searchParams.set('longitude', lng.toFixed(4));
        url.searchParams.set('timezone', 'auto');
        url.searchParams.set('forecast_days', '7');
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
            'surface_pressure',
            'wind_speed_10m',
            'wind_direction_10m',
            'wind_gusts_10m',
            'visibility',
            'uv_index',
          ].join(',')
        );
        url.searchParams.set('minutely_15', 'precipitation,weather_code');
        url.searchParams.set('forecast_minutely_15', '8');
        url.searchParams.set(
          'hourly',
          'temperature_2m,apparent_temperature,precipitation_probability,precipitation,weather_code,wind_speed_10m,visibility'
        );
        url.searchParams.set(
          'daily',
          'weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,precipitation_probability_max,wind_speed_10m_max'
        );

        const upstream = await fetchJsonWithTimeout(url.toString());
        if (upstream.status < 200 || upstream.status >= 300) {
          res.status(502).json({ error: 'Open-Meteo service unavailable.' });
          return;
        }
        res.setHeader('Cache-Control', 'public, max-age=180');
        res.json({ provider: 'open-meteo', apiVersion: 'v1', payload: upstream.data });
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
        res.setHeader('Cache-Control', 'public, max-age=180');
        res.json({ provider: 'openweathermap', apiVersion: 'onecall-3.0', payload: oneCall.data });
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

      const [curRes, fcRes] = await Promise.all([
        fetchJsonWithTimeout(currentUrl.toString()),
        fetchJsonWithTimeout(forecastUrl.toString()),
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
      });
    } catch {
      res.status(502).json({ error: 'Unable to fetch weather data from upstream provider.' });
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
              region,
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
            region: (region || 'GPS Location').slice(0, 60),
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

  if (!IS_PROD) {
    const { createServer: createViteServer } = await import('vite');
    const vite = await createViteServer({
      server: {
        middlewareMode: true,
        allowedHosts: true,
        ws: { server: httpServer },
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
