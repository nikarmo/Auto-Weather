import { RefreshCw } from 'lucide-react';
import type { UnitSystem, WeatherCityData } from '../types/weather';
import { formatTempValue } from '../data/weatherData';
import { WeatherIcon } from './WeatherIcon';
import {
  tr,
  translateCondition,
  translateDayName,
  translateHourLabel,
  translateRainHeadline,
  translateRoadCondition,
} from '../i18n/translations';

interface WidgetProps {
  city: WeatherCityData;
  units: UnitSystem;
  isDark: boolean;
  opacityPercent?: number;
  onRefresh?: () => void;
}

function getWidgetBgOpacityClass(opacityPercent = 100): string {
  if (opacityPercent <= 30) return 'opacity-25';
  if (opacityPercent <= 50) return 'opacity-45';
  if (opacityPercent <= 70) return 'opacity-65';
  if (opacityPercent <= 90) return 'opacity-85';
  return 'opacity-100';
}

function formatSnapshotClock(lastUpdatedIso?: string): string {
  const date = lastUpdatedIso ? new Date(lastUpdatedIso) : new Date();
  if (Number.isNaN(date.getTime())) {
    return new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', hour12: false });
  }
  return date.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', hour12: false });
}

function getTopImgwWarning(city: WeatherCityData) {
  return (city.imgwWarnings ?? []).reduce(
    (best, w) => (!best || w.level > best.level ? w : best),
    null as NonNullable<WeatherCityData['imgwWarnings']>[number] | null
  );
}

function ImgwBadge({ city }: { city: WeatherCityData }) {
  const topImgw = getTopImgwWarning(city);
  if (!topImgw) return null;
  const bg =
    topImgw.level >= 3
      ? 'bg-red-600 text-white'
      : topImgw.level === 2
      ? 'bg-orange-600 text-white'
      : 'bg-amber-500 text-slate-950';
  return (
    <span className={`px-1.5 py-0.5 rounded-[7px] text-[9.5px] font-bold leading-none shrink-0 ${bg}`}>
      IMGW {topImgw.level}°
    </span>
  );
}

function parseClockMinutes(raw: string): number | null {
  const parts = raw.trim().split(':');
  if (parts.length < 2) return null;
  const h = Number(parts[0]);
  const m = Number(parts[1].slice(0, 2));
  if (!Number.isFinite(h) || !Number.isFinite(m) || h < 0 || h > 23 || m < 0 || m > 59) {
    return null;
  }
  return h * 60 + m;
}

function isHourlySlotDay(slotTime: string, index: number, city: WeatherCityData): boolean {
  const cityIsDay = city.current.isDay ?? true;
  if (index === 0 || slotTime.toLowerCase() === 'now' || slotTime.toLowerCase() === 'teraz') {
    return cityIsDay;
  }
  const slotMin = parseClockMinutes(slotTime);
  if (slotMin === null) return cityIsDay;
  const sunriseMin = parseClockMinutes(city.current.sunriseTime ?? '');
  const sunsetMin = parseClockMinutes(city.current.sunsetTime ?? '');
  if (sunriseMin !== null && sunsetMin !== null && sunsetMin > sunriseMin) {
    return slotMin >= sunriseMin && slotMin < sunsetMin;
  }
  return slotMin >= 6 * 60 && slotMin < 20 * 60;
}

function resolveStatusLine(city: WeatherCityData, isDark: boolean): { text: string; colorClass: string } {
  const topImgw = getTopImgwWarning(city);
  const road = city.current.roadCondition;
  const hasRain =
    city.current.rainRateMmH >= 0.2 || city.nowcast60m.some((pt) => pt.mmPerHour >= 0.3);

  const text = topImgw
    ? `IMGW ${topImgw.level}° · ${topImgw.event}`
    : hasRain
    ? translateRainHeadline(city.current.rainSummaryHeadline)
    : `${tr('Road', 'Droga')}: ${translateRoadCondition(road)} · ${city.current.pressureHpa ?? 1013}${
        city.current.pressureTrend === 'Rising'
          ? '↗'
          : city.current.pressureTrend === 'Falling'
          ? '↘'
          : '→'
      }`;

  let colorClass = isDark ? 'text-amber-200' : 'text-amber-700';
  if (topImgw && topImgw.level >= 3) {
    colorClass = isDark ? 'text-red-400' : 'text-red-600';
  } else if (topImgw) {
    colorClass = isDark ? 'text-amber-300' : 'text-amber-600';
  } else if (road === 'Icy' || road === 'Snowy') {
    colorClass = isDark ? 'text-blue-300' : 'text-blue-700';
  } else if (road === 'Standing Water' || road === 'Wet') {
    colorClass = isDark ? 'text-sky-400' : 'text-sky-600';
  }

  return { text, colorClass };
}

export function CieloSquareTileWidget({
  city,
  units,
  isDark,
  opacityPercent = 100,
  onRefresh,
  compact = false,
}: WidgetProps & { compact?: boolean }) {
  const status = resolveStatusLine(city, isDark);
  const condShort = translateCondition(city.current.condition, city.current.conditionLabel);
  const hi = formatTempValue(city.current.highC, units);
  const lo = formatTempValue(city.current.lowC, units);
  const bgOpacity = getWidgetBgOpacityClass(opacityPercent);

  return (
    <div
      className={`relative overflow-hidden rounded-[24px] select-none transition-colors ${
        compact ? 'p-3' : 'p-3.5'
      } ${isDark ? 'text-white' : 'text-slate-900 shadow-sm'}`}
    >
      <div
        aria-hidden="true"
        className={`pointer-events-none absolute inset-0 rounded-[24px] border transition-opacity ${bgOpacity} ${
          isDark
            ? 'bg-gradient-to-br from-[#172030] to-[#0D131E] border-white/15'
            : 'bg-gradient-to-br from-white to-[#EEF4FC] border-slate-900/10'
        }`}
      />
      <div className="relative z-10 flex flex-col justify-between h-full">
        <div className="flex items-center justify-between gap-1.5">
          <div className="flex items-center gap-1.5 min-w-0">
            <span className="text-[13px] font-bold truncate">
              {city.isCurrentLocation ? 'GPS · ' : ''}
              {city.name}
            </span>
            <ImgwBadge city={city} />
          </div>
          <button
            type="button"
            onClick={onRefresh}
            aria-label={tr('Refresh widget', 'Odśwież widżet')}
            className={`w-6 h-6 rounded-full flex items-center justify-center shrink-0 cursor-pointer transition-colors ${
              isDark
                ? 'bg-white/12 hover:bg-white/20 text-slate-200'
                : 'bg-slate-900/8 hover:bg-slate-900/15 text-slate-700'
            }`}
          >
            <RefreshCw className="w-3 h-3" />
          </button>
        </div>

        <div className="flex items-center gap-2.5 my-2">
          <WeatherIcon
            condition={city.current.condition}
            isDay={city.current.isDay ?? true}
            size={compact ? 36 : 42}
          />
          <span className={`font-display font-bold leading-none tabular-nums ${compact ? 'text-[30px]' : 'text-[34px]'}`}>
            {formatTempValue(city.current.tempC, units)}°
          </span>
        </div>

        <div>
          <div
            className={`text-[11px] truncate ${
              isDark ? 'text-slate-300' : 'text-slate-600'
            }`}
          >
            {condShort} · {hi}°/{lo}°
          </div>
          <div
            className={`mt-1.5 px-2.5 py-1 rounded-[12px] text-[10.5px] font-bold truncate ${
              isDark ? 'bg-white/8' : 'bg-slate-900/6'
            } ${status.colorClass}`}
          >
            {status.text}
          </div>
        </div>
      </div>
    </div>
  );
}

export function CieloForecastWidget({
  city,
  units,
  isDark,
  opacityPercent = 100,
  onRefresh,
}: WidgetProps) {
  const status = resolveStatusLine(city, isDark);
  const condLabel = translateCondition(city.current.condition, city.current.conditionLabel);
  const hi = formatTempValue(city.current.highC, units);
  const lo = formatTempValue(city.current.lowC, units);
  const hourly = city.hourly.slice(0, 5);
  const daily = city.daily.slice(0, 5);
  const clock = formatSnapshotClock(city.lastUpdatedIso);
  const bgOpacity = getWidgetBgOpacityClass(opacityPercent);

  return (
    <div
      className={`relative overflow-hidden rounded-[24px] p-3.5 select-none transition-colors ${
        isDark ? 'text-white' : 'text-slate-900 shadow-sm'
      }`}
    >
      <div
        aria-hidden="true"
        className={`pointer-events-none absolute inset-0 rounded-[24px] border transition-opacity ${bgOpacity} ${
          isDark
            ? 'bg-gradient-to-br from-[#172030] to-[#0D131E] border-white/15'
            : 'bg-gradient-to-br from-white to-[#EEF4FC] border-slate-900/10'
        }`}
      />
      <div className="relative z-10 flex flex-col gap-2.5">
        {/* Header */}
        <div className="flex items-center justify-between gap-2">
          <div className="min-w-0 flex-1">
            <div className="flex items-center gap-1.5">
              <span className="text-[14px] font-bold truncate">
                {city.isCurrentLocation ? 'GPS · ' : ''}
                {city.name}
              </span>
              <ImgwBadge city={city} />
              <span className={`text-[10px] font-mono ${isDark ? 'text-slate-400' : 'text-slate-500'}`}>
                {clock}
              </span>
            </div>
            <div className={`text-[11px] truncate ${isDark ? 'text-slate-300' : 'text-slate-600'}`}>
              {condLabel} · {hi}°/{lo}°
            </div>
            <div className={`text-[10.5px] font-bold truncate ${status.colorClass}`}>{status.text}</div>
          </div>

          <div className="flex items-center gap-2 shrink-0">
            <WeatherIcon
              condition={city.current.condition}
              isDay={city.current.isDay ?? true}
              size={34}
            />
            <span className="font-display text-[28px] font-bold leading-none tabular-nums">
              {formatTempValue(city.current.tempC, units)}°
            </span>
            <button
              type="button"
              onClick={onRefresh}
              aria-label={tr('Refresh forecast widget', 'Odśwież widżet prognozy')}
              className={`w-6 h-6 rounded-full flex items-center justify-center cursor-pointer transition-colors ${
                isDark
                  ? 'bg-white/12 hover:bg-white/20 text-slate-200'
                  : 'bg-slate-900/8 hover:bg-slate-900/15 text-slate-700'
              }`}
            >
              <RefreshCw className="w-3 h-3" />
            </button>
          </div>
        </div>

        {/* 5-Hour Strip */}
        <div
          className={`grid grid-cols-5 gap-1 rounded-[14px] px-1.5 py-2 ${
            isDark ? 'bg-white/8' : 'bg-slate-900/5'
          }`}
        >
          {hourly.map((slot, idx) => (
            <div key={`${slot.time}-${idx}`} className="flex flex-col items-center gap-0.5 min-w-0">
              <span
                className={`text-[10px] truncate ${
                  idx === 0
                    ? isDark
                      ? 'text-white font-semibold'
                      : 'text-slate-900 font-semibold'
                    : isDark
                    ? 'text-slate-300'
                    : 'text-slate-600'
                }`}
              >
                {translateHourLabel(slot.time)}
              </span>
              <WeatherIcon
                condition={slot.condition}
                isDay={isHourlySlotDay(slot.time, idx, city)}
                size={22}
              />
              <span
                className={`text-[9.5px] font-bold h-3 leading-3 ${
                  slot.rainChance >= 15
                    ? isDark
                      ? 'text-sky-400'
                      : 'text-sky-600'
                    : 'text-transparent'
                }`}
              >
                {slot.rainChance >= 15 ? `${slot.rainChance}%` : '0%'}
              </span>
              <span className="text-[12px] font-bold tabular-nums">
                {formatTempValue(slot.tempC, units)}°
              </span>
            </div>
          ))}
        </div>

        {/* 5-Day Outlook */}
        <div className={`border-t pt-2 flex flex-col gap-1.5 ${isDark ? 'border-white/10' : 'border-slate-900/10'}`}>
          {daily.map((day, idx) => (
            <div key={`${day.day}-${idx}`} className="flex items-center gap-2 text-[11.5px]">
              <span className="w-10 font-bold shrink-0">{translateDayName(day.day)}</span>
              <WeatherIcon condition={day.condition} isDay size={19} className="shrink-0" />
              <span className={`flex-1 truncate text-[11px] ${isDark ? 'text-slate-300' : 'text-slate-600'}`}>
                {translateCondition(day.condition, day.conditionLabel)}
              </span>
              <span
                className={`w-8 text-right text-[10.5px] font-bold tabular-nums shrink-0 ${
                  isDark ? 'text-sky-400' : 'text-sky-600'
                }`}
              >
                {day.rainChance >= 15 ? `${day.rainChance}%` : ''}
              </span>
              <span className={`w-7 text-right tabular-nums shrink-0 ${isDark ? 'text-slate-400' : 'text-slate-500'}`}>
                {formatTempValue(day.lowC, units)}°
              </span>
              <span className="w-7 text-right font-bold tabular-nums shrink-0">
                {formatTempValue(day.highC, units)}°
              </span>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}

export function CieloCompactStripWidget({
  city,
  units,
  isDark,
  opacityPercent = 100,
  onRefresh,
}: WidgetProps) {
  const status = resolveStatusLine(city, isDark);
  const condShort = translateCondition(city.current.condition, city.current.conditionLabel);
  const bgOpacity = getWidgetBgOpacityClass(opacityPercent);

  return (
    <div
      className={`relative overflow-hidden rounded-[22px] px-3.5 py-2.5 select-none transition-colors ${
        isDark ? 'text-white' : 'text-slate-900 shadow-sm'
      }`}
    >
      <div
        aria-hidden="true"
        className={`pointer-events-none absolute inset-0 rounded-[22px] border transition-opacity ${bgOpacity} ${
          isDark
            ? 'bg-gradient-to-br from-[#172030] to-[#0D131E] border-white/15'
            : 'bg-gradient-to-br from-white to-[#EEF4FC] border-slate-900/10'
        }`}
      />
      <div className="relative z-10 flex items-center gap-2.5">
        <WeatherIcon condition={city.current.condition} isDay={city.current.isDay ?? true} size={32} />
        <span className="font-display text-[26px] font-bold leading-none tabular-nums">
          {formatTempValue(city.current.tempC, units)}°
        </span>
        <div className="min-w-0 flex-1">
          <div className="flex items-center gap-1.5 min-w-0">
            <span className="text-[12.5px] font-bold truncate">
              {city.isCurrentLocation ? 'GPS · ' : ''}
              {city.name} · {condShort}
            </span>
            <ImgwBadge city={city} />
          </div>
          <div className={`text-[10.5px] font-bold truncate ${status.colorClass}`}>{status.text}</div>
        </div>
        <button
          type="button"
          onClick={onRefresh}
          aria-label={tr('Refresh compact widget', 'Odśwież kompaktowy widżet')}
          className={`w-7 h-7 rounded-full flex items-center justify-center shrink-0 cursor-pointer transition-colors ${
            isDark
              ? 'bg-white/12 hover:bg-white/20 text-slate-200'
              : 'bg-slate-900/8 hover:bg-slate-900/15 text-slate-700'
          }`}
        >
          <RefreshCw className="w-3.5 h-3.5" />
        </button>
      </div>
    </div>
  );
}
