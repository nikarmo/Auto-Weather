import { useState, useEffect } from 'react';
import { CloudRain, ArrowUpRight } from 'lucide-react';
import type { RainIntensity, UnitSystem, WeatherCityData } from '../types/weather';
import { formatRainRate, getWiperForRain } from '../data/weatherData';
import {
  tr,
  translateHourLabel,
  translateIntensity,
  translateRainHeadline,
  translateWiper,
} from '../i18n/translations';

interface RainNowcastCardProps {
  city: WeatherCityData;
  units: UnitSystem;
  onOpenRadar?: () => void;
}

function getBarColorClass(intensity: RainIntensity, isSelected: boolean): string {
  if (intensity === 'heavy') {
    return isSelected
      ? 'bg-amber-400 dark:bg-amber-400'
      : 'bg-amber-500/85 dark:bg-amber-400/80 hover:bg-amber-400';
  }
  if (intensity === 'moderate') {
    return isSelected
      ? 'bg-blue-500 dark:bg-blue-400'
      : 'bg-blue-500/80 dark:bg-blue-500/85 hover:bg-blue-400';
  }
  if (intensity === 'light') {
    return isSelected
      ? 'bg-sky-400 dark:bg-sky-300'
      : 'bg-sky-400/75 dark:bg-sky-400/70 hover:bg-sky-300';
  }
  return isSelected
    ? 'bg-slate-400 dark:bg-slate-500'
    : 'bg-slate-200 dark:bg-slate-700/70 hover:bg-slate-300 dark:hover:bg-slate-600';
}

export function RainNowcastCard({ city, units, onOpenRadar }: RainNowcastCardProps) {
  const [selectedIndex, setSelectedIndex] = useState<number>(0);

  // When switching cities, highlight the peak rain slot (or Now if dry)
  useEffect(() => {
    let peakIdx = 0;
    let peakVal = -1;
    city.nowcast60m.forEach((pt, i) => {
      if (pt.mmPerHour > peakVal) {
        peakVal = pt.mmPerHour;
        peakIdx = i;
      }
    });
    setSelectedIndex(peakVal > 0.2 ? peakIdx : 0);
  }, [city.id, city.nowcast60m]);

  const selectedPoint = city.nowcast60m[selectedIndex] ?? city.nowcast60m[0];
  const maxRate = Math.max(8, ...city.nowcast60m.map((p) => p.mmPerHour));
  const peakRate = Math.max(...city.nowcast60m.map((p) => p.mmPerHour));
  const wiperAtPoint = getWiperForRain(selectedPoint.mmPerHour);

  return (
    <section
      aria-label={tr('60-Minute Rain Forecast', '60-minutowa prognoza opadów')}
      className="flex-1 bg-white dark:bg-[#151A23] rounded-[28px] p-6 border border-slate-200/80 dark:border-white/[0.06] flex flex-col justify-between gap-5"
    >
      {/* Top Header */}
      <div>
        <div className="flex items-start justify-between gap-3">
          <div className="min-w-0">
            <div className="flex items-center gap-2 text-xs font-medium text-slate-500 dark:text-slate-400">
              <CloudRain className="w-4 h-4 text-blue-600 dark:text-sky-400 shrink-0" />
              <span className="sm:hidden truncate">{tr('Next 60 minutes', 'Opady w 60 min')}</span>
              <span className="hidden sm:inline">{tr('60-Minute Rain Forecast', '60-minutowa prognoza opadów')}</span>
              <span className="hidden sm:inline whitespace-nowrap">· {tr('5-min intervals', 'co 5 min')}</span>
            </div>
            <h2 className="mt-1.5 font-display text-2xl sm:text-[26px] font-semibold tracking-tight text-slate-900 dark:text-white leading-tight [text-wrap:balance]">
              {translateRainHeadline(city.current.rainSummaryHeadline)}
            </h2>
          </div>

          {onOpenRadar && (
            <button
              type="button"
              onClick={onOpenRadar}
              aria-label={tr('Open Radar', 'Otwórz radar')}
              className="min-h-[44px] px-4 py-2 rounded-[16px] bg-slate-100 dark:bg-white/[0.07] hover:bg-blue-50 dark:hover:bg-blue-500/20 text-slate-800 dark:text-slate-100 text-sm font-medium inline-flex items-center gap-1.5 transition-colors duration-150 whitespace-nowrap shrink-0 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-500 cursor-pointer"
            >
              <span className="sm:hidden">Radar</span>
              <span className="hidden sm:inline">{tr('Open Radar', 'Otwórz radar')}</span>
              <ArrowUpRight className="w-4 h-4" />
            </button>
          )}
        </div>
        <p className="mt-1 text-sm text-slate-600 dark:text-slate-300 leading-relaxed">
          {city.current.rainSummarySubtext}
        </p>
      </div>

      {/* Interactive Selected Minute Readout */}
      <div className="flex flex-wrap items-baseline justify-between gap-x-6 gap-y-2 py-3 border-y border-slate-100 dark:border-white/[0.06]">
        <div className="flex items-baseline gap-3">
          <span className="font-mono text-sm font-medium text-blue-600 dark:text-sky-400 tabular-nums">
            {translateHourLabel(selectedPoint.label)}
          </span>
          <span className="font-display text-2xl font-semibold text-slate-900 dark:text-white tabular-nums">
            {formatRainRate(selectedPoint.mmPerHour, units)}
          </span>
          <span className="text-sm font-medium text-slate-600 dark:text-slate-300">
            {translateIntensity(selectedPoint.intensity)}
          </span>
        </div>

        <div className="flex items-center gap-2.5 text-sm text-slate-500 dark:text-slate-400 tabular-nums">
          <span>{tr('Chance', 'Szansa')} {selectedPoint.probability}%</span>
          <span aria-hidden="true">·</span>
          <span>{tr('Peak', 'Maks.')} {formatRainRate(peakRate, units)}</span>
        </div>
      </div>

      {/* Interactive 60-Min Precipitation Bar Chart */}
      <div>
        <div className="relative h-36 flex items-end gap-1 sm:gap-2 pt-4">
          {/* Reference intensity hairlines */}
          <div className="pointer-events-none absolute inset-x-0 top-4 border-t border-dashed border-slate-200 dark:border-white/[0.07] flex justify-end">
            <span className="text-[11px] font-medium text-slate-400 dark:text-slate-500 -mt-4 bg-white dark:bg-[#151A23] pl-1.5">
              {tr('Heavy', 'Silny')}
            </span>
          </div>
          <div className="pointer-events-none absolute inset-x-0 top-1/2 border-t border-dashed border-slate-200 dark:border-white/[0.07] flex justify-end">
            <span className="text-[11px] font-medium text-slate-400 dark:text-slate-500 -mt-4 bg-white dark:bg-[#151A23] pl-1.5">
              {tr('Moderate', 'Umiark.')}
            </span>
          </div>

          {city.nowcast60m.map((point, idx) => {
            const isSelected = idx === selectedIndex;
            const heightPct =
              point.mmPerHour <= 0.05
                ? 8
                : Math.max(16, Math.min(100, (point.mmPerHour / maxRate) * 100));

            return (
              <button
                key={point.minuteOffset}
                type="button"
                onClick={() => setSelectedIndex(idx)}
                aria-label={`${translateHourLabel(point.label)}: ${formatRainRate(point.mmPerHour, units)}, ${translateIntensity(point.intensity)}`}
                aria-pressed={isSelected}
                className="group relative flex-1 h-full flex flex-col justify-end items-center min-w-0 focus-visible:outline-2 focus-visible:outline-blue-500 rounded-xl cursor-pointer"
              >
                <div
                  style={{ height: `${heightPct}%` }}
                  className={`w-full rounded-t-[7px] sm:rounded-t-[10px] rounded-b-[4px] transition-all duration-150 ${getBarColorClass(
                    point.intensity,
                    isSelected
                  )} ${
                    isSelected
                      ? 'ring-2 ring-offset-2 ring-blue-500 dark:ring-sky-400 dark:ring-offset-[#151A23]'
                      : ''
                  }`}
                />
              </button>
            );
          })}
        </div>

        {/* Time axis: one cell per bar, so every label sits under its own bar */}
        <div
          aria-hidden="true"
          className="mt-2.5 flex gap-1 sm:gap-2 text-[11px] sm:text-xs font-mono text-slate-500 dark:text-slate-400 tabular-nums"
        >
          {city.nowcast60m.map((point) => (
            <span key={point.minuteOffset} className="flex-1 min-w-0 flex justify-center whitespace-nowrap">
              {point.minuteOffset === 0
                ? tr('Now', 'Teraz')
                : point.minuteOffset % 15 === 0
                  ? `+${point.minuteOffset}m`
                  : ''}
            </span>
          ))}
        </div>
      </div>

      {/* Legend Line (Unboxed, Zero-Pill) */}
      <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-slate-500 dark:text-slate-400">
        <div className="flex items-center gap-4">
          <span className="inline-flex items-center gap-1.5">
            <span className="w-2.5 h-2.5 rounded-sm bg-sky-400" aria-hidden="true" />
            {tr('Light', 'Lekki')}
          </span>
          <span className="inline-flex items-center gap-1.5">
            <span className="w-2.5 h-2.5 rounded-sm bg-blue-500" aria-hidden="true" />
            {tr('Moderate', 'Umiarkowany')}
          </span>
          <span className="inline-flex items-center gap-1.5">
            <span className="w-2.5 h-2.5 rounded-sm bg-amber-400" aria-hidden="true" />
            {tr('Heavy', 'Silny')}
          </span>
        </div>
        <span>{tr('Tap any bar to inspect rainfall rate', 'Dotknij słupek, aby sprawdzić natężenie opadów')}</span>
      </div>
    </section>
  );
}
