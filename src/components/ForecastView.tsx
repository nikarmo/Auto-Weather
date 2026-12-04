import { useState } from 'react';
import { CloudRain, Wind, ChevronDown } from 'lucide-react';
import type { UnitSystem, WeatherCityData } from '../types/weather';
import {
  formatRainAmount,
  formatSpeed,
  formatTemp,
  formatTempValue,
} from '../data/weatherData';
import { WeatherIcon } from './WeatherIcon';
import {
  tr,
  translateCondition,
  translateDayName,
  translateHourLabel,
  translateRainWindow,
} from '../i18n/translations';

interface ForecastViewProps {
  city: WeatherCityData;
  units: UnitSystem;
}

export function ForecastView({ city, units }: ForecastViewProps) {
  const [expandedDay, setExpandedDay] = useState<string>(city.daily[0]?.day ?? 'Today');
  const [selectedHourIdx, setSelectedHourIdx] = useState<number>(0);

  const weekLow = Math.min(...city.daily.map((d) => d.lowC));
  const weekHigh = Math.max(...city.daily.map((d) => d.highC));
  const weekSpan = Math.max(1, weekHigh - weekLow);
  const maxHourlyRain = Math.max(4, ...city.hourly.map((h) => h.rainMm));

  const activeHour = city.hourly[selectedHourIdx] ?? city.hourly[0];

  return (
    <div className="flex flex-col gap-5">
      {/* Section 1: Hourly Rain & Temperature Timeline */}
      <section
        aria-label={tr('Hourly Rain Forecast', 'Godzinowa prognoza opadów')}
        className="bg-white dark:bg-[#151A23] rounded-[28px] p-6 border border-slate-200/80 dark:border-white/[0.06]"
      >
        <div className="flex flex-wrap items-baseline justify-between gap-4 mb-5">
          <div>
            <h2 className="font-display text-2xl font-semibold text-slate-900 dark:text-white">
              {tr('Hourly Rain & Temperature', 'Opady i temperatura godzinowo')}
            </h2>
            <p className="mt-0.5 text-sm text-slate-500 dark:text-slate-400">
              {city.name} · {tr('Tap any hour for wind and rainfall totals', 'Dotknij godzinę, aby sprawdzić wiatr i sumę opadów')}
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-3 text-sm text-slate-700 dark:text-slate-200 tabular-nums">
            <span className="font-mono font-semibold text-blue-600 dark:text-sky-400">
              {translateHourLabel(activeHour.time)}
            </span>
            <span aria-hidden="true">·</span>
            <span>{formatTemp(activeHour.tempC, units)}</span>
            <span aria-hidden="true">·</span>
            <span>{tr('Rain', 'Deszcz')} {activeHour.rainChance}% ({formatRainAmount(activeHour.rainMm, units)})</span>
            <span aria-hidden="true">·</span>
            <span>{tr('Wind', 'Wiatr')} {formatSpeed(activeHour.windKmh, units)}</span>
          </div>
        </div>

        <div className="auto-scroll overflow-x-auto pb-2">
          <div className="grid grid-flow-col auto-cols-[minmax(92px,1fr)] gap-2.5 min-w-[780px]">
            {city.hourly.map((hour, idx) => {
              const isSelected = idx === selectedHourIdx;
              const barPct =
                hour.rainMm <= 0
                  ? 6
                  : Math.max(16, Math.min(100, (hour.rainMm / maxHourlyRain) * 100));

              return (
                <button
                  key={hour.time}
                  type="button"
                  onClick={() => setSelectedHourIdx(idx)}
                  aria-pressed={isSelected}
                  className={`p-3.5 rounded-[20px] flex flex-col items-center gap-2.5 transition-all duration-150 focus-visible:outline-2 focus-visible:outline-blue-500 cursor-pointer ${
                    isSelected
                      ? 'bg-blue-600/12 dark:bg-blue-500/20 ring-1 ring-blue-500/60'
                      : 'bg-slate-50 dark:bg-white/[0.03] hover:bg-slate-100 dark:hover:bg-white/[0.06]'
                  }`}
                >
                  <span className="text-xs font-medium text-slate-500 dark:text-slate-400 tabular-nums">
                    {translateHourLabel(hour.time)}
                  </span>
                  <WeatherIcon condition={hour.condition} size={36} />
                  <span className="font-display text-xl font-semibold text-slate-900 dark:text-white tabular-nums">
                    {formatTemp(hour.tempC, units)}
                  </span>

                  {/* Mini Rain Volume Column */}
                  <div className="w-full h-12 flex items-end justify-center pt-1">
                    <div
                      style={{ height: `${barPct}%` }}
                      className={`w-4 rounded-t-md rounded-b-sm transition-all ${
                        hour.rainMm >= 5
                          ? 'bg-amber-400'
                          : hour.rainMm >= 1.5
                          ? 'bg-blue-500'
                          : hour.rainMm > 0
                          ? 'bg-sky-400'
                          : 'bg-slate-200 dark:bg-slate-700/70'
                      }`}
                    />
                  </div>

                  <div className="text-xs font-semibold text-blue-600 dark:text-sky-400 tabular-nums">
                    {hour.rainChance}%
                  </div>
                  <div className="text-[11px] font-mono text-slate-500 dark:text-slate-400 tabular-nums">
                    {formatRainAmount(hour.rainMm, units)}
                  </div>
                </button>
              );
            })}
          </div>
        </div>
      </section>

      {/* Section 2: 7-Day Forecast List */}
      <section
        aria-label={tr('7-Day Forecast', 'Prognoza 7-dniowa')}
        className="bg-white dark:bg-[#151A23] rounded-[28px] p-6 border border-slate-200/80 dark:border-white/[0.06]"
      >
        <div className="flex items-baseline justify-between gap-4 mb-4">
          <h2 className="font-display text-2xl font-semibold text-slate-900 dark:text-white">
            {tr('7-Day Rain Outlook', 'Prognoza opadów na 7 dni')}
          </h2>
          <span className="text-xs text-slate-500 dark:text-slate-400 tabular-nums">
            {tr('Week range', 'Zakres tygodnia')} {formatTemp(weekLow, units)} – {formatTemp(weekHigh, units)}
          </span>
        </div>

        <div className="divide-y divide-slate-100 dark:divide-white/[0.06]">
          {city.daily.map((day) => {
            const isExpanded = expandedDay === day.day;
            const leftPct = ((day.lowC - weekLow) / weekSpan) * 100;
            const widthPct = Math.max(10, ((day.highC - day.lowC) / weekSpan) * 100);

            return (
              <div key={day.day} className="py-1">
                <button
                  type="button"
                  onClick={() => setExpandedDay(isExpanded ? '' : day.day)}
                  aria-expanded={isExpanded}
                  className="w-full min-h-[64px] px-3 py-3 rounded-[18px] hover:bg-slate-50 dark:hover:bg-white/[0.04] transition-colors grid grid-cols-12 items-center gap-3 text-left focus-visible:outline-2 focus-visible:outline-blue-500 cursor-pointer"
                >
                  {/* Day & Date */}
                  <div className="col-span-4 sm:col-span-3 min-w-0">
                    <div className="font-display text-base font-semibold text-slate-900 dark:text-white">
                      {translateDayName(day.day)}
                    </div>
                    <div className="text-xs text-slate-500 dark:text-slate-400">
                      {day.date} · {translateCondition(day.condition, day.conditionLabel)}
                    </div>
                  </div>

                  {/* Rain Probability & Icon */}
                  <div className="col-span-3 sm:col-span-3 flex items-center gap-3">
                    <WeatherIcon condition={day.condition} size={34} className="shrink-0" />
                    <div className="flex flex-col">
                      <span className="text-sm font-semibold text-blue-600 dark:text-sky-400 tabular-nums">
                        {day.rainChance}%
                      </span>
                      <span className="text-[11px] font-mono text-slate-500 dark:text-slate-400 tabular-nums">
                        {formatRainAmount(day.rainTotalMm, units)}
                      </span>
                    </div>
                  </div>

                  {/* Classic One UI Temperature Range Bar */}
                  <div className="col-span-4 sm:col-span-5 flex items-center gap-3">
                    <span className="w-8 text-right text-sm font-medium text-slate-500 dark:text-slate-400 tabular-nums">
                      {formatTempValue(day.lowC, units)}°
                    </span>
                    <div className="flex-1 h-2 rounded-full bg-slate-100 dark:bg-white/[0.08] relative overflow-hidden">
                      <div
                        style={{
                          left: `${leftPct}%`,
                          width: `${widthPct}%`,
                        }}
                        className="absolute top-0 bottom-0 rounded-full bg-gradient-to-r from-sky-400 via-blue-500 to-amber-400"
                      />
                    </div>
                    <span className="w-8 text-sm font-semibold text-slate-900 dark:text-white tabular-nums">
                      {formatTempValue(day.highC, units)}°
                    </span>
                  </div>

                  {/* Disclosure Chevron */}
                  <div className="col-span-1 flex justify-end">
                    <ChevronDown
                      className={`w-4 h-4 text-slate-400 transition-transform duration-150 ${
                        isExpanded ? 'rotate-180 text-blue-500' : ''
                      }`}
                    />
                  </div>
                </button>

                {/* Expandable Driving & Rain Window Details */}
                {isExpanded && (
                  <div className="px-4 pb-4 pt-1 flex flex-wrap items-center gap-x-6 gap-y-2 text-sm text-slate-600 dark:text-slate-300">
                    <span className="inline-flex items-center gap-2">
                      <CloudRain className="w-4 h-4 text-blue-600 dark:text-sky-400" />
                      <span>
                        {tr('Rain window:', 'Okno opadów:')}{' '}
                        <strong className="font-semibold text-slate-900 dark:text-white">
                          {translateRainWindow(day.rainWindow)}
                        </strong>
                      </span>
                    </span>
                    <span className="inline-flex items-center gap-2 tabular-nums">
                      <Wind className="w-4 h-4 text-blue-600 dark:text-sky-400" />
                      <span>{tr('Peak wind', 'Maks. wiatr')} {formatSpeed(day.windKmh, units)}</span>
                    </span>
                    <span className="tabular-nums">
                      {tr('Expected rainfall', 'Prognozowane opady')} {formatRainAmount(day.rainTotalMm, units)}
                    </span>
                  </div>
                )}
              </div>
            );
          })}
        </div>
      </section>
    </div>
  );
}
