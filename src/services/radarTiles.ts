import type { ImgwRadarManifest, RainViewerManifest, WeatherProvider } from '../types/weather';
import { latLngToTile } from './weatherApi';

type CacheEntry =
  | { status: 'loading' }
  | { status: 'error' }
  | { status: 'ready'; img: HTMLImageElement };

const MAX_CACHE_ENTRIES = 160;
const tileCache = new Map<string, CacheEntry>();

function requestTile(url: string, onLoaded?: () => void): HTMLImageElement | null {
  const existing = tileCache.get(url);
  if (existing) {
    if (existing.status === 'ready') return existing.img;
    return null;
  }

  if (tileCache.size >= MAX_CACHE_ENTRIES) {
    const oldestKey = tileCache.keys().next().value;
    if (oldestKey) tileCache.delete(oldestKey);
  }

  tileCache.set(url, { status: 'loading' });
  const img = new Image();
  img.crossOrigin = 'anonymous';
  img.onload = () => {
    tileCache.set(url, { status: 'ready', img });
    onLoaded?.();
  };
  img.onerror = () => {
    tileCache.set(url, { status: 'error' });
  };
  img.src = url;
  return null;
}

export interface TileLayerDrawResult {
  drewBasemap: boolean;
  drewRadar: boolean;
  activeFrameTimeLabel?: string;
}

/**
 * Draws real Esri Day/Night basemap tiles + live RainViewer, IMGW-PIB INCA/RainGRS, or OpenWeatherMap radar tiles
 * directly onto an HTML5 Canvas centered at (lat, lng).
 */
export function drawLiveMapAndRadarTiles(
  ctx: CanvasRenderingContext2D,
  width: number,
  height: number,
  lat: number,
  lng: number,
  zoomFactor: number,
  isDark: boolean,
  provider: WeatherProvider,
  rainViewerManifest: RainViewerManifest | null,
  offsetMinutes: number,
  openWeatherConfigured: boolean,
  onTileLoaded?: () => void,
  imgwManifest?: ImgwRadarManifest | null
): TileLayerDrawResult {
  const z = Math.max(5, Math.min(9, Math.round(6 + (zoomFactor - 1) * 2)));
  const tileSize = 256;
  const maxTile = (1 << z) - 1;
  const { tx: centerTx, ty: centerTy } = latLngToTile(lat, lng, z);

  const cx = width / 2;
  const cy = height / 2;
  const tilesX = Math.ceil(width / tileSize / 2) + 1;
  const tilesY = Math.ceil(height / tileSize / 2) + 1;

  const baseTx = Math.floor(centerTx);
  const baseTy = Math.floor(centerTy);
  const offsetX = (centerTx - baseTx) * tileSize;
  const offsetY = (centerTy - baseTy) * tileSize;

  const baseLayer = isDark ? 'World_Dark_Gray_Base' : 'World_Light_Gray_Base';
  const refLayer = isDark ? 'World_Dark_Gray_Reference' : 'World_Light_Gray_Reference';
  let drewBasemap = false;
  let drewRadar = false;

  // Select RainViewer or IMGW INCA frame corresponding to timeline offset (-30m .. +90m)
  let activeFramePath: string | null = null;
  let activeImgwLayer: string | null = null;
  let activeFrameTimeLabel: string | undefined;
  if (
    (provider === 'open-meteo' || provider === 'google-weather') &&
    rainViewerManifest &&
    rainViewerManifest.frames.length > 0
  ) {
    const norm = Math.max(0, Math.min(1, (offsetMinutes + 30) / 120));
    const idx = Math.min(
      rainViewerManifest.frames.length - 1,
      Math.floor(norm * rainViewerManifest.frames.length)
    );
    const frame = rainViewerManifest.frames[idx];
    activeFramePath = `${rainViewerManifest.host}${frame.path}`;
    const frameDate = new Date(frame.time * 1000);
    const hh = String(frameDate.getHours()).padStart(2, '0');
    const mm = String(frameDate.getMinutes()).padStart(2, '0');
    activeFrameTimeLabel = `${hh}:${mm}${frame.isNowcast ? ' (Nowcast)' : ''}`;
  } else if (provider === 'imgw' && imgwManifest && imgwManifest.incaFrames.length > 0) {
    const norm = Math.max(0, Math.min(1, (offsetMinutes + 30) / 120));
    const idx = Math.min(
      imgwManifest.incaFrames.length - 1,
      Math.floor(norm * imgwManifest.incaFrames.length)
    );
    const frame = imgwManifest.incaFrames[idx];
    activeImgwLayer = frame.layer;
    const frameDate = new Date(frame.time * 1000);
    const hh = String(frameDate.getHours()).padStart(2, '0');
    const mm = String(frameDate.getMinutes()).padStart(2, '0');
    activeFrameTimeLabel = `${hh}:${mm}${frame.isNowcast ? ' (INCA)' : ''}`;
  }

  for (let dx = -tilesX; dx <= tilesX; dx++) {
    for (let dy = -tilesY; dy <= tilesY; dy++) {
      const x = ((baseTx + dx) % (maxTile + 1) + (maxTile + 1)) % (maxTile + 1);
      const y = baseTy + dy;
      if (y < 0 || y > maxTile) continue;

      const drawX = Math.floor(cx - offsetX + dx * tileSize);
      const drawY = Math.floor(cy - offsetY + dy * tileSize);

      // 1. Key-free Esri Canvas Day/Night Basemap + City/Road Reference Labels (z/y/x order)
      const baseUrl = `https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/${baseLayer}/MapServer/tile/${z}/${y}/${x}`;
      const baseImg = requestTile(baseUrl, onTileLoaded);
      if (baseImg) {
        ctx.drawImage(baseImg, drawX, drawY, tileSize, tileSize);
        drewBasemap = true;
      }

      const refUrl = `https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/${refLayer}/MapServer/tile/${z}/${y}/${x}`;
      const refImg = requestTile(refUrl, onTileLoaded);
      if (refImg) {
        ctx.drawImage(refImg, drawX, drawY, tileSize, tileSize);
      }

      // 2. Live Doppler Radar Layer
      if ((provider === 'open-meteo' || provider === 'google-weather') && activeFramePath) {
        const rvUrl = `${activeFramePath}/256/${z}/${x}/${y}/2/1_1.png`;
        const rvImg = requestTile(rvUrl, onTileLoaded);
        if (rvImg) {
          ctx.save();
          ctx.globalAlpha = isDark ? 0.74 : 0.68;
          ctx.drawImage(rvImg, drawX, drawY, tileSize, tileSize);
          ctx.restore();
          drewRadar = true;
        }
      } else if (provider === 'imgw' && activeImgwLayer) {
        const imgwUrl = `https://tilesources-a.imgw.pl/tiles/${activeImgwLayer}/${z}/${x}/${y}.png`;
        const imgwImg = requestTile(imgwUrl, onTileLoaded);
        if (imgwImg) {
          ctx.save();
          ctx.globalAlpha = isDark ? 0.78 : 0.72;
          ctx.drawImage(imgwImg, drawX, drawY, tileSize, tileSize);
          ctx.restore();
          drewRadar = true;
        }
      } else if (provider === 'openweathermap' && openWeatherConfigured) {
        const owmUrl = `/api/radar/owm-tile/${z}/${x}/${y}`;
        const owmImg = requestTile(owmUrl, onTileLoaded);
        if (owmImg) {
          ctx.save();
          ctx.globalAlpha = isDark ? 0.8 : 0.72;
          ctx.drawImage(owmImg, drawX, drawY, tileSize, tileSize);
          ctx.restore();
          drewRadar = true;
        }
      }
    }
  }

  return { drewBasemap, drewRadar, activeFrameTimeLabel };
}
