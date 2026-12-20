import {
  Droplets,
  Eye,
  Wind,
  Gauge,
  Navigation,
  ChevronRight,
  AlertTriangle,
  Sunrise,
  Sunset,
} from 'lucide-react';
import type {
  AutoView,
  ImgwRadarManifest,
  RainViewerManifest,
  UnitSystem,
  WeatherCityData,
  WeatherCondition,
  WeatherProvider,
} from '../types/weather';
import {
  formatDistance,
  formatRainAmount,
  formatRainRate,
  formatSpeed,
  formatTemp,
} from '../data/weatherData';
import { WeatherIcon } from './WeatherIcon';
import { RainNowcastCard } from './RainNowcastCard';
import { RainRadarCanvas } from './RainRadarCanvas';
import {
  cleanRegionName,
  tr,
  translateCondition,
  translateHourLabel,
  translateRoadCondition,
  translateVisibilityStatus,
  translateWindDir,
  translateWiper,
} from '../i18n/translations';
import { formatUpdatedAgo } from '../utils/weatherFormatters';
import {
  computeDriverBiometAdvice,
  computeStormHailAdvice,
  computeSunGlareAdvice,
} from '../utils/driverInsights';

interface DashboardViewProps {
  city: WeatherCityData;
  units: UnitSystem;
  isDark: boolean;
  provider: WeatherProvider;
  rainViewerManifest: RainViewerManifest | null;
  imgwManifest?: ImgwRadarManifest | null;
  openWeatherConfigured: boolean;
  onNavigate: (view: AutoView) => void;
}

const RAIN_STREAKS = [
  { left: '12%', dur: '1.25s', delay: '0s' },
  { left: '24%', dur: '1.5s', delay: '0.35s' },
  { left: '38%', dur: '1.15s', delay: '0.7s' },
  { left: '52%', dur: '1.4s', delay: '0.2s' },
  { left: '66%', dur: '1.3s', delay: '0.55s' },
  { left: '78%', dur: '1.45s', delay: '0.15s' },
  { left: '89%', dur: '1.2s', delay: '0.6s' },
];

function getHeroSkyClasses(condition: WeatherCondition, isDay = true): string {
  switch (condition) {
    case 'thunderstorm':
      return 'from-[#162038] via-[#1C2A48] to-[#0F172A] text-white';
    case 'heavy-rain':
      return 'from-[#172844] via-[#1D3557] to-[#111E33] text-white';
    case 'rain':
      return 'from-[#1B3A63] via-[#214B7D] to-[#162D4E] text-white';
    case 'drizzle':
      return 'from-[#28486B] via-[#315880] to-[#1D3550] text-white';
    case 'sleet':
      return 'from-[#1F3654] via-[#2E4E73] to-[#17273D] text-white';
    case 'snow':
      return 'from-[#274263] via-[#3A5D85] to-[#1E324B] text-white';
    case 'fog':
      return 'from-[#3B4D5E] via-[#51667A] to-[#293746] text-white';
    case 'clear':
      return isDay
        ? 'from-[#1E63B8] via-[#2A7AD4] to-[#1A4E94] text-white'
        : 'from-[#0B132B] via-[#162552] to-[#080D1F] text-white';
    case 'partly-cloudy':
      return isDay
        ? 'from-[#245B9E] via-[#2E6DB5] to-[#1E467A] text-white'
        : 'from-[#111B38] via-[#1C2C57] to-[#0D1429] text-white';
    default:
      return isDay
        ? 'from-[#334863] via-[#3E5573] to-[#24344A] text-white'
        : 'from-[#182236] via-[#23324D] to-[#111827] text-white';
  }
}

function isRainyCondition(condition: WeatherCondition): boolean {
  return (
    condition === 'drizzle' ||
    condition === 'rain' ||
    condition === 'heavy-rain' ||
    condition === 'thunderstorm'
  );
}

export function DashboardView({
  city,
  units,
  isDark,
  provider,
  rainViewerManifest,
  imgwManifest = null,
  openWeatherConfigured,
  onNavigate,
}: DashboardViewProps) {
  const { current } = city;
  const isDay = current.isDay ?? true;
  const showNightStars = !isDay && (current.condition === 'clear' || current.condition === 'partly-cloudy');
  const showRainStreaks = isRainyCondition(current.condition) || current.condition === 'sleet';
  const showSnowFlakes = current.condition === 'snow' || current.condition === 'sleet';
  const showFogBands = current.condition === 'fog';
  const nextRainHours = city.hourly.slice(0, 6);
  const imgwWarnings = city.imgwWarnings || [];
  const primaryImgw = imgwWarnings[0] ?? null;
  const advisoryIconColor = primaryImgw
    ? primaryImgw.level === 3
      ? 'text-red-300'
      : primaryImgw.level === 2
      ? 'text-orange-300'
      : 'text-amber-300'
    : 'text-amber-300';
  const imgwTextAccent = primaryImgw
    ? primaryImgw.level === 3
      ? 'text-red-200'
      : primaryImgw.level === 2
      ? 'text-orange-200'
      : 'text-amber-200'
    : 'text-amber-200';

  return (
    <div className="flex flex-col gap-5">
      {/* Row 1: One UI Atmospheric Weather Hero + 60-Min Rain Forecast Split */}
      <div className="grid grid-cols-1 xl:grid-cols-12 gap-5 items-stretch">
        {/* Dominant Focal Anchor: One UI Current Weather & Route Panel */}
        <section
          aria-label="Current Weather Summary"
          className={`xl:col-span-5 relative overflow-hidden rounded-[28px] p-6 sm:p-7 bg-gradient-to-br ${getHeroSkyClasses(
            current.condition,
            isDay
          )} flex flex-col justify-between gap-6`}
        >
          {/* Subtle starfield when clear or partly cloudy at night */}
          {showNightStars && (
            <div className="pointer-events-none absolute inset-0 overflow-hidden" aria-hidden="true">
              {[
                { top: '14%', left: '16%', size: 'w-1 h-1 opacity-70' },
                { top: '10%', left: '36%', size: 'w-1.5 h-1.5 opacity-55' },
                { top: '19%', left: '58%', size: 'w-1 h-1 opacity-75' },
                { top: '12%', left: '78%', size: 'w-1.5 h-1.5 opacity-60' },
                { top: '29%', left: '89%', size: 'w-1 h-1 opacity-65' },
                { top: '42%', left: '22%', size: 'w-1 h-1 opacity-45' },
                { top: '46%', left: '70%', size: 'w-1 h-1 opacity-50' },
              ].map((s, i) => (
                <span
                  key={i}
                  className={`absolute rounded-full bg-sky-100 ${s.size}`}
                  style={{ top: s.top, left: s.left }}
                />
              ))}
            </div>
          )}
          {/* Subtle animated rainfall streaks when raining */}
          {showRainStreaks && (
            <div className="pointer-events-none absolute inset-0 overflow-hidden" aria-hidden="true">
              {RAIN_STREAKS.map((streak, i) => (
                <span
                  key={i}
                  className="rain-streak absolute top-0 w-[1.5px] h-10 rounded-full bg-gradient-to-b from-transparent via-sky-200/70 to-sky-100/20"
                  style={
                    {
                      left: streak.left,
                      '--dur': streak.dur,
                      '--delay': streak.delay,
                    } as React.CSSProperties
                  }
                />
              ))}
            </div>
          )}

          {/* Subtle falling snow dots when snowing or sleet */}
          {showSnowFlakes && (
            <div className="pointer-events-none absolute inset-0 overflow-hidden" aria-hidden="true">
              {RAIN_STREAKS.map((streak, i) => (
                <span
                  key={i}
                  className="rain-streak absolute top-0 w-2 h-2 rounded-full bg-sky-100/70"
                  style={
                    {
                      left: streak.left,
                      '--dur': `${2.4 + (i % 3) * 0.5}s`,
                      '--delay': streak.delay,
                    } as React.CSSProperties
                  }
                />
              ))}
            </div>
          )}

          {/* Subtle drifting mist bands when foggy */}
          {showFogBands && (
            <div className="pointer-events-none absolute inset-0 overflow-hidden" aria-hidden="true">
              {[
                { top: '20%', left: '-6%', width: '82%', dur: '10s', delay: '0s', opacity: 'bg-slate-200/18' },
                { top: '46%', left: '14%', width: '88%', dur: '12s', delay: '-3s', opacity: 'bg-slate-100/22' },
                { top: '72%', left: '-4%', width: '86%', dur: '11s', delay: '-6s', opacity: 'bg-slate-200/16' },
              ].map((band, i) => (
                <span
                  key={i}
                  className={`fog-band absolute h-10 rounded-full blur-md ${band.opacity}`}
                  style={
                    {
                      top: band.top,
                      left: band.left,
                      width: band.width,
                      '--dur': band.dur,
                      '--delay': band.delay,
                    } as React.CSSProperties
                  }
                />
              ))}
            </div>
          )}

          {/* Top Location & Route Selector Trigger */}
          <div className="relative z-10 flex flex-col gap-0.5">
            <div className="flex items-center justify-between gap-3">
              <button
                type="button"
                onClick={() => onNavigate('locations')}
                className="group inline-flex items-center gap-1.5 text-left min-w-0 min-h-[40px] -ml-2 px-2 rounded-[14px] hover:bg-white/10 transition-colors focus-visible:outline-2 focus-visible:outline-white cursor-pointer"
              >
                <Navigation className="w-4 h-4 text-sky-200 shrink-0" />
                <span className="font-display text-2xl font-semibold tracking-tight truncate">
                  {city.name}
                </span>
                <ChevronRight className="w-5 h-5 text-white/70 group-hover:translate-x-0.5 transition-transform shrink-0" />
              </button>
              <div className="text-sm font-medium text-white/90 shrink-0 truncate max-w-[44%]">
                {cleanRegionName(city.region)}
              </div>
            </div>
            <div className="flex items-center justify-between gap-3">
              <p className="text-sm text-sky-100/80 truncate">
                {city.isCurrentLocation
                  ? `GPS · ${city.coordinates.lat.toFixed(2)}°, ${city.coordinates.lng.toFixed(2)}°`
                  : city.routeCorridor}
              </p>
              <div className="text-xs text-sky-100/80 tabular-nums shrink-0">
                {city.localTimeLabel} · {formatUpdatedAgo(city.lastUpdatedIso)}
              </div>
            </div>
          </div>

          {/* Center One UI Big Temperature & Condition */}
          <div className="relative z-10 flex flex-col gap-2.5 my-1">
            <div className="flex items-center justify-between gap-4">
              <div className="min-w-0">
                <div className="font-display text-[76px] sm:text-[86px] font-medium leading-none tracking-tight tabular-nums">
                  {formatTemp(current.tempC, units)}
                </div>
                <div className="mt-2 text-lg font-medium text-white">
                  {translateCondition(current.condition, current.conditionLabel)}
                </div>
              </div>

              <div className="shrink-0">
                <WeatherIcon condition={current.condition} size={86} isDay={isDay} />
              </div>
            </div>

            <div className="text-sm text-sky-100/85 tabular-nums truncate">
              {tr('Feels', 'Odczuw.')} {formatTemp(current.feelsLikeC, units)} · {tr('H', 'Maks.')}{' '}
              {formatTemp(current.highC, units)} / {tr('L', 'Min.')} {formatTemp(current.lowC, units)}
            </div>

            {city.airQuality && (
              <div className="flex flex-col gap-1.5">
                <div className="flex items-center justify-between gap-3">
                  <div className="inline-flex items-center gap-1.5 text-xs font-semibold text-white min-w-0">
                    <span
                      className={`w-2 h-2 rounded-full shrink-0 ${
                        city.airQuality.level <= 1
                          ? 'bg-emerald-400'
                          : city.airQuality.level === 2
                          ? 'bg-yellow-400'
                          : city.airQuality.level === 3
                          ? 'bg-orange-400'
                          : city.airQuality.level === 4
                          ? 'bg-red-400'
                          : 'bg-purple-400'
                      }`}
                    />
                    <span className="truncate">
                      {tr('Air', 'Powietrze')}: {tr(city.airQuality.labelEn, city.airQuality.labelPl)}
                    </span>
                  </div>
                  <div className="text-[11px] text-sky-100/80 tabular-nums shrink-0">
                    {city.airQuality.source === 'GIOŚ'
                      ? city.airQuality.pm25 != null
                        ? `GIOŚ · PM2.5 ${Math.round(city.airQuality.pm25)} µg/m³`
                        : 'GIOŚ'
                      : city.airQuality.eaqi != null && city.airQuality.pm25 != null
                      ? `AQI ${city.airQuality.eaqi} · PM2.5 ${Math.round(city.airQuality.pm25)} µg/m³`
                      : city.airQuality.eaqi != null
                      ? `AQI ${city.airQuality.eaqi}`
                      : city.airQuality.source}
                  </div>
                </div>

                {city.airQuality.pollenLevel != null && (
                  <div className="flex items-center justify-between gap-3">
                    <div
                      className={`inline-flex items-center gap-1.5 text-xs font-medium min-w-0 ${
                        city.airQuality.pollenLevel >= 3 ? 'text-amber-200' : 'text-sky-50/90'
                      }`}
                    >
                      <span
                        className={`w-2 h-2 rounded-full shrink-0 ${
                          city.airQuality.pollenLevel <= 1
                            ? 'bg-emerald-400'
                            : city.airQuality.pollenLevel === 2
                            ? 'bg-yellow-400'
                            : city.airQuality.pollenLevel === 3
                            ? 'bg-orange-400'
                            : 'bg-red-400'
                        }`}
                      />
                      <span className="truncate">
                        {tr('Pollen', 'Pyłki')}:{' '}
                        {tr(
                          city.airQuality.pollenLabelEn || 'Low',
                          city.airQuality.pollenLabelPl || 'Niskie'
                        )}
                      </span>
                    </div>
                    {(city.airQuality.dominantPollenPl || city.airQuality.dominantPollenGrains != null) && (
                      <div className="text-[11px] text-sky-100/80 tabular-nums shrink-0">
                        {city.airQuality.dominantPollenPl
                          ? `${tr(city.airQuality.dominantPollenEn || '', city.airQuality.dominantPollenPl)}${
                              city.airQuality.dominantPollenGrains
                                ? ` · ${city.airQuality.dominantPollenGrains}/m³`
                                : ''
                            }`
                          : `${city.airQuality.dominantPollenGrains ?? 0}/m³`}
                      </div>
                    )}
                  </div>
                )}
              </div>
            )}

            {(() => {
              const aq = city.airQuality;
              const isSmog =
                aq != null && (aq.level >= 3 || (aq.pm25 ?? 0) >= 35 || (aq.pm10 ?? 0) >= 55);
              const isHighPollen = !isSmog && aq != null && (aq.pollenLevel ?? 0) >= 3;
              const pollenName =
                aq && aq.dominantPollenPl
                  ? tr(aq.dominantPollenEn || 'pollen', aq.dominantPollenPl)
                  : tr('pollen', 'pyłki');
              const spread = current.tempC - current.dewPointC;
              const highFog =
                (current.tempC <= 1 && (current.humidity >= 85 || spread <= 2)) ||
                spread <= 2 ||
                (current.humidity >= 88 && current.tempC <= 14);
              if (!isSmog && !isHighPollen && !highFog) return null;

              const cabinText =
                isSmog && highFog
                  ? tr(
                      'Recirculate + A/C · Smog & fogging — turn on cabin recirculation with A/C on windshield',
                      'Obieg zamk. + A/C · Smog i parowanie — włącz obieg zamknięty z A/C na szybę'
                    )
                  : isSmog
                  ? tr(
                      'Recirculate air · Poor air quality (smog) — switch cabin to recirculation mode',
                      'Obieg zamknięty · Słabe powietrze (smog) — włącz obieg zamknięty w kabinie'
                    )
                  : isHighPollen && highFog
                  ? tr(
                      `Recirculate + A/C · High pollen (${pollenName}) & fogging — use cabin filter with A/C`,
                      `Obieg zamk. + A/C · Wysokie pylenie (${pollenName}) i parowanie — włącz obieg zamknięty z A/C`
                    )
                  : isHighPollen
                  ? tr(
                      `Recirculate · pollen · High ${pollenName} pollen — enable cabin recirculation / allergen filter`,
                      `Obieg zamk. · pyłki · Wysokie pylenie (${pollenName}) — włącz obieg zamknięty i filtr kabinowy`
                    )
                  : current.tempC <= 1
                  ? tr(
                      'Defrost + A/C · Frost & fogging risk — turn on windshield defrost with A/C',
                      'Nawiew szyb + A/C · Ryzyko szronu i parowania — włącz nawiew na szybę z A/C'
                    )
                  : tr(
                      'Defog + A/C · High fogging risk — turn on windshield vent with A/C',
                      'Nawiew szyb + A/C · Parowanie szyb — włącz nawiew na szybę z A/C (osuszanie)'
                    );

              return (
                <div className="flex items-center gap-2 rounded-xl bg-slate-950/25 px-3 py-2 text-xs font-medium text-amber-200 leading-snug">
                  <span
                    className={`w-2 h-2 rounded-full shrink-0 ${
                      isSmog || isHighPollen ? 'bg-orange-400' : 'bg-amber-300'
                    }`}
                  />
                  <span>{cabinText}</span>
                </div>
              );
            })()}

            {(() => {
              const storm = computeStormHailAdvice(city);
              const glare = computeSunGlareAdvice(city, null);
              const biomet = computeDriverBiometAdvice(city, units);
              if (!storm && !glare && biomet.level < 2) return null;
              return (
                <>
                  {storm && (
                    <div
                      className={`flex items-center gap-2 rounded-xl px-3 py-2 text-xs font-medium leading-snug ${
                        storm.level >= 2
                          ? 'bg-red-950/45 text-red-100'
                          : 'bg-amber-950/40 text-amber-100'
                      }`}
                    >
                      <span
                        className={`w-2 h-2 rounded-full shrink-0 ${
                          storm.level >= 2 ? 'bg-red-400' : 'bg-amber-400'
                        }`}
                      />
                      <span>
                        {storm.headline} · {storm.detail}
                      </span>
                    </div>
                  )}
                  {glare && (
                    <div className="flex items-center gap-2 rounded-xl bg-amber-950/35 px-3 py-2 text-xs font-medium text-amber-100 leading-snug">
                      <span
                        className={`w-2 h-2 rounded-full shrink-0 ${
                          glare.isActiveGlare ? 'bg-orange-400' : 'bg-amber-300'
                        }`}
                      />
                      <span>
                        {glare.shortTag} · {glare.detail}
                      </span>
                    </div>
                  )}
                  {biomet.level >= 2 && (
                    <div className="flex items-center gap-2 rounded-xl bg-rose-950/40 px-3 py-2 text-xs font-medium text-rose-100 leading-snug">
                      <span className="w-2 h-2 rounded-full shrink-0 bg-rose-400" />
                      <span>
                        {biomet.headline} · {biomet.factorsText}
                      </span>
                    </div>
                  )}
                </>
              );
            })()}
          </div>

          {/* Bottom Driving Road Advisory Line (with woven IMGW warning when active) */}
          <div className="relative z-10 pt-4 border-t border-white/15 flex items-start gap-3">
            <AlertTriangle className={`w-4 h-4 shrink-0 mt-0.5 ${advisoryIconColor}`} />
            <div className="text-sm text-sky-50/90 leading-snug space-y-1">
              <div>
                <span className="font-semibold text-white">
                  {tr('Road', 'Droga')} {translateRoadCondition(current.roadCondition)}:
                </span>{' '}
                {current.drivingAdvisory}
              </div>
              {primaryImgw && (
                <div className="text-xs text-sky-100/85 leading-snug">
                  <span className={`font-semibold ${imgwTextAccent}`}>
                    IMGW {primaryImgw.level}° · {primaryImgw.event}
                    {imgwWarnings.length > 1 ? ` (+${imgwWarnings.length - 1})` : ''}
                  </span>
                  {primaryImgw.validToShort ? ` (${tr('to', 'do')} ${primaryImgw.validToShort})` : ''}
                  {primaryImgw.description ? ` — ${primaryImgw.description}` : ''}
                </div>
              )}
            </div>
          </div>
        </section>

        {/* Primary Rain Nowcast Panel */}
        <div className="xl:col-span-7 flex flex-col">
          <RainNowcastCard
            city={city}
            units={units}
            onOpenRadar={() => onNavigate('radar')}
          />
        </div>
      </div>

      {/* Row 2: Live Rain Radar Preview + Driving Conditions & Next Hours */}
      <div className="grid grid-cols-1 xl:grid-cols-12 gap-5 items-stretch">
        {/* Compact Animated Radar Preview */}
        <div className="xl:col-span-6">
          <RainRadarCanvas
            city={city}
            units={units}
            isDark={isDark}
            provider={provider}
            rainViewerManifest={rainViewerManifest}
            imgwManifest={imgwManifest}
            openWeatherConfigured={openWeatherConfigured}
            headingDeg={35}
            compact
            onExpand={() => onNavigate('radar')}
          />
        </div>

        {/* Right Stack: Driving Metrics + Next 6 Hours Rain Strip */}
        <div className="xl:col-span-6 flex flex-col gap-5">
          {/* 4-Column Driving Telemetry Strip */}
          <section
            aria-label={tr('Driving Weather Conditions', 'Warunki drogowe')}
            className="bg-white dark:bg-[#151A23] rounded-[28px] p-5 sm:p-6 border border-slate-200/80 dark:border-white/[0.06]"
          >
            <div className="flex items-center justify-between gap-2 mb-4">
              <h3 className="font-display text-lg font-semibold text-slate-900 dark:text-white">
                {tr('Driving Conditions', 'Warunki drogowe')}
              </h3>
              <span className="text-xs text-slate-500 dark:text-slate-400 tabular-nums">
                {tr('Rain rate', 'Opady')} {formatRainRate(current.rainRateMmH, units)}
              </span>
            </div>

            {(() => {
              const crosswind =
                current.windGustKmh >= 60
                  ? { label: tr('Strong crosswind!', 'Silny wiatr boczny!'), high: true }
                  : current.windGustKmh >= 45
                    ? { label: tr('Crosswind gusts', 'Wiatr boczny'), high: false }
                    : null;
              const spread = current.tempC - current.dewPointC;
              const windshield =
                current.tempC <= 1 && (current.humidity >= 85 || spread <= 2)
                  ? { label: tr('Windshield frost risk', 'Ryzyko szronu szyb'), high: true }
                  : spread <= 2 || (current.humidity >= 88 && current.tempC <= 14)
                    ? { label: tr('Fogging risk', 'Parowanie szyb'), high: true }
                    : spread <= 4 && current.humidity >= 78
                      ? { label: tr('Mild fogging', 'Możliwe parowanie'), high: false }
                      : null;
              const pressureTrendText =
                current.pressureTrend === 'Rising'
                  ? tr('↗ Rising', '↗ Rośnie')
                  : current.pressureTrend === 'Falling'
                    ? tr('↘ Falling', '↘ Spada')
                    : tr('→ Steady', '→ Stabilne');
              const isDay = current.isDay !== false;
              const minsLeft = current.daylightMinutesLeft;
              const daylightCountdown =
                typeof minsLeft === 'number'
                  ? (() => {
                      const safeMin = Math.max(0, Math.round(minsLeft));
                      const h = Math.floor(safeMin / 60);
                      const m = safeMin % 60;
                      const dur = h > 0 && m > 0 ? `${h}h ${m}m` : h > 0 ? `${h}h` : `${m}m`;
                      return isDay
                        ? tr(`Sunset in ${dur}`, `Zachód za ${dur}`)
                        : tr(`Sunrise in ${dur}`, `Świt za ${dur}`);
                    })()
                  : '';
              const daylightProgress =
                typeof current.daylightProgress === 'number'
                  ? Math.max(0, Math.min(1, current.daylightProgress))
                  : null;
              const coldDuskWarn =
                isDay && typeof minsLeft === 'number' && minsLeft <= 60 && current.tempC <= 4;

              return (
                <>
                  <div className="grid grid-cols-2 sm:grid-cols-4 gap-4">
                    <div className="flex flex-col gap-1">
                      <div className="flex items-center gap-1.5 text-xs font-medium text-slate-500 dark:text-slate-400">
                        <Eye className={`w-3.5 h-3.5 ${current.visibilityKm < 2 ? 'text-amber-500' : 'text-blue-600 dark:text-sky-400'}`} />
                        <span>{tr('Visibility', 'Widoczność')}</span>
                      </div>
                      <div className={`font-display text-2xl font-semibold tabular-nums ${current.visibilityKm < 2 ? 'text-amber-600 dark:text-amber-400' : 'text-slate-900 dark:text-white'}`}>
                        {formatDistance(current.visibilityKm, units)}
                      </div>
                      <div className="text-xs text-slate-500 dark:text-slate-400">
                        {translateVisibilityStatus(current.visibilityKm)}
                      </div>
                    </div>

                    <div className="flex flex-col gap-1">
                      <div className="flex items-center gap-1.5 text-xs font-medium text-slate-500 dark:text-slate-400">
                        <Wind className={`w-3.5 h-3.5 ${crosswind ? 'text-amber-500' : 'text-blue-600 dark:text-sky-400'}`} />
                        <span>{tr('Wind', 'Wiatr')}</span>
                      </div>
                      <div className={`font-display text-2xl font-semibold tabular-nums ${crosswind ? 'text-amber-600 dark:text-amber-400' : 'text-slate-900 dark:text-white'}`}>
                        {formatSpeed(current.windKmh, units)}
                      </div>
                      <div className={`text-xs tabular-nums ${crosswind ? 'text-amber-600 dark:text-amber-400 font-medium' : 'text-slate-500 dark:text-slate-400'}`}>
                        {crosswind
                          ? `${crosswind.label} · ${formatSpeed(current.windGustKmh, units)}`
                          : `${translateWindDir(current.windDirection)} · ${tr('Gusts', 'Porywy')} ${formatSpeed(current.windGustKmh, units)}`}
                      </div>
                    </div>

                    <div className="flex flex-col gap-1">
                      <div className="flex items-center gap-1.5 text-xs font-medium text-slate-500 dark:text-slate-400">
                        <Droplets className={`w-3.5 h-3.5 ${windshield?.high ? 'text-amber-500' : 'text-blue-600 dark:text-sky-400'}`} />
                        <span>{tr('Humidity', 'Wilgotność')}</span>
                      </div>
                      <div className={`font-display text-2xl font-semibold tabular-nums ${windshield?.high ? 'text-amber-600 dark:text-amber-400' : 'text-slate-900 dark:text-white'}`}>
                        {current.humidity}%
                      </div>
                      <div className={`text-xs tabular-nums ${windshield?.high ? 'text-amber-600 dark:text-amber-400 font-medium' : 'text-slate-500 dark:text-slate-400'}`}>
                        {windshield
                          ? `${windshield.label} · ${tr('dew', 'rosa')} ${formatTemp(current.dewPointC, units)}`
                          : `${tr('Dew pt', 'Punkt rosy')} ${formatTemp(current.dewPointC, units)}`}
                      </div>
                    </div>

                    <div className="flex flex-col gap-1">
                      <div className="flex items-center gap-1.5 text-xs font-medium text-slate-500 dark:text-slate-400">
                        <Gauge className="w-3.5 h-3.5 text-blue-600 dark:text-sky-400" />
                        <span>{tr('Pressure', 'Ciśnienie')}</span>
                      </div>
                      <div className="font-display text-2xl font-semibold text-slate-900 dark:text-white tabular-nums">
                        {current.pressureHpa}
                      </div>
                      <div className="text-xs text-slate-500 dark:text-slate-400">
                        hPa · {pressureTrendText}
                      </div>
                    </div>
                  </div>

                  {current.sunriseTime && current.sunsetTime && (
                    <div className="mt-4 pt-3.5 border-t border-slate-200/70 dark:border-white/[0.06] flex flex-col gap-2">
                      <div className="flex items-center justify-between text-xs">
                        <span className="font-medium text-slate-500 dark:text-slate-400">
                          {isDay
                            ? tr('Daylight', 'Światło dzienne')
                            : tr('Night until dawn', 'Noc do świtu')}
                        </span>
                        {daylightCountdown && (
                          <span className={`font-semibold tabular-nums ${isDay ? 'text-amber-600 dark:text-amber-400' : 'text-blue-600 dark:text-sky-400'}`}>
                            {daylightCountdown}
                          </span>
                        )}
                      </div>

                      <div className="relative h-1.5 w-full rounded-full bg-slate-200/80 dark:bg-white/10">
                        {daylightProgress !== null && (
                          <>
                            <div
                              className={`h-full rounded-full bg-gradient-to-r ${
                                isDay
                                  ? 'from-amber-500 via-amber-400 to-orange-500'
                                  : 'from-indigo-500 via-sky-400 to-amber-300'
                              }`}
                              style={{ width: `${Math.max(4, Math.round(daylightProgress * 100))}%` }}
                            />
                            <span
                              className={`absolute top-1/2 -translate-y-1/2 -translate-x-1/2 w-3 h-3 rounded-full ring-2 ${
                                isDay
                                  ? 'bg-amber-300 ring-amber-500/40'
                                  : 'bg-sky-200 ring-sky-400/45'
                              }`}
                              style={{ left: `${Math.max(2, Math.min(98, Math.round(daylightProgress * 100)))}%` }}
                            />
                          </>
                        )}
                      </div>

                      <div className="flex items-center justify-between text-xs font-medium text-slate-700 dark:text-slate-200 tabular-nums">
                        {isDay ? (
                          <>
                            <span className="inline-flex items-center gap-1">
                              <Sunrise className="w-3.5 h-3.5 text-amber-500" />
                              {tr('Sunrise', 'Wschód')} {current.sunriseTime}
                            </span>
                            <span className="inline-flex items-center gap-1">
                              {tr('Sunset', 'Zachód')} {current.sunsetTime}
                              <Sunset className="w-3.5 h-3.5 text-orange-500" />
                            </span>
                          </>
                        ) : (
                          <>
                            <span className="inline-flex items-center gap-1">
                              <Sunset className="w-3.5 h-3.5 text-indigo-400" />
                              {tr('Sunset', 'Zachód')} {current.sunsetTime}
                            </span>
                            <span className="inline-flex items-center gap-1">
                              {tr('Sunrise', 'Wschód')} {current.sunriseTime}
                              <Sunrise className="w-3.5 h-3.5 text-amber-500" />
                            </span>
                          </>
                        )}
                      </div>

                      {coldDuskWarn && (
                        <div className="text-xs font-medium text-amber-600 dark:text-amber-400">
                          {tr(
                            'Fast road cooling expected after sunset — watch for slick spots.',
                            'Po zachodzie możliwy szybki spadek temp. nawierzchni — uwaga na śliskość.',
                          )}
                        </div>
                      )}
                    </div>
                  )}

                  {(() => {
                    const biomet = computeDriverBiometAdvice(city, units);
                    const badgeClass =
                      biomet.level >= 2
                        ? 'text-rose-600 dark:text-rose-400'
                        : biomet.level === 1
                        ? 'text-amber-600 dark:text-amber-400'
                        : 'text-emerald-600 dark:text-emerald-400';
                    const barClass =
                      biomet.level >= 2
                        ? 'bg-rose-500'
                        : biomet.level === 1
                        ? 'bg-amber-500'
                        : 'bg-emerald-500';
                    return (
                      <div className="mt-4 pt-3.5 border-t border-slate-200/70 dark:border-white/[0.06] flex flex-col gap-2">
                        <div className="flex items-center justify-between text-xs gap-2">
                          <span className="font-medium text-slate-500 dark:text-slate-400">
                            {tr('Biomet & Driver Focus', 'Biomet i zmęczenie kierowcy')}
                          </span>
                          <span className={`font-semibold tabular-nums ${badgeClass}`}>
                            {biomet.statusLabel} · {biomet.score}/100
                          </span>
                        </div>
                        <div className="h-1.5 w-full rounded-full bg-slate-200/80 dark:bg-white/10 overflow-hidden">
                          <div
                            className={`h-full rounded-full transition-all duration-300 ${barClass}`}
                            style={{ width: `${Math.max(8, biomet.score)}%` }}
                          />
                        </div>
                        <div className="text-xs font-semibold text-slate-800 dark:text-slate-100">
                          {biomet.factorsText}
                        </div>
                        <div className="text-xs text-slate-500 dark:text-slate-400 leading-snug">
                          {biomet.advice}
                        </div>
                      </div>
                    );
                  })()}
                </>
              );
            })()}
          </section>

          {/* Compact Next 6 Hours Rain Glance Card */}
          <section
            aria-label={tr('Upcoming Hourly Rain', 'Opady w kolejnych godzinach')}
            className="bg-white dark:bg-[#151A23] rounded-[28px] p-5 sm:p-6 border border-slate-200/80 dark:border-white/[0.06] flex-1 flex flex-col justify-between"
          >
            <div className="flex items-center justify-between gap-2 mb-4">
              <h3 className="font-display text-lg font-semibold text-slate-900 dark:text-white">
                {tr('Next 6 Hours', 'Kolejne 6 godzin')}
              </h3>
              <button
                type="button"
                onClick={() => onNavigate('forecast')}
                className="min-h-[40px] px-3 py-1.5 rounded-[12px] text-sm font-medium text-blue-600 dark:text-sky-400 hover:bg-blue-50 dark:hover:bg-blue-500/15 inline-flex items-center gap-1 transition-colors whitespace-nowrap shrink-0 cursor-pointer"
              >
                <span>{tr('7-Day Forecast', 'Prognoza 7-dniowa')}</span>
                <ChevronRight className="w-4 h-4" />
              </button>
            </div>

            <div className="grid grid-cols-3 sm:grid-cols-6 gap-2">
              {nextRainHours.map((slot) => (
                <div
                  key={slot.time}
                  className="py-3 px-2 rounded-[18px] bg-slate-50 dark:bg-white/[0.03] flex flex-col items-center justify-between gap-2 text-center"
                >
                  <span className="text-xs font-medium text-slate-500 dark:text-slate-400 tabular-nums">
                    {translateHourLabel(slot.time)}
                  </span>
                  <WeatherIcon condition={slot.condition} size={34} />
                  <span className="font-display text-lg font-semibold text-slate-900 dark:text-white tabular-nums">
                    {formatTemp(slot.tempC, units)}
                  </span>
                  <div className="text-xs font-medium text-blue-600 dark:text-sky-400 tabular-nums">
                    {slot.rainChance}%
                  </div>
                  <div className="text-[11px] font-mono text-slate-400 dark:text-slate-500 tabular-nums">
                    {slot.rainMm > 0 ? formatRainAmount(slot.rainMm, units) : '0.0'}
                  </div>
                </div>
              ))}
            </div>
          </section>
        </div>
      </div>
    </div>
  );
}
