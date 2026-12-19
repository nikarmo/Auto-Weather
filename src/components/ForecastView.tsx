import { useState } from 'react';
import { CloudRain, Wind, ChevronDown, Sparkles, Snowflake, Thermometer } from 'lucide-react';
import type { DailyForecastItem, UnitSystem, WeatherCityData } from '../types/weather';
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
import { computeSeasonalTireAdvice } from '../utils/driverInsights';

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

  // Car wash dry window scanner (best consecutive dry days)
  const carWash = (() => {
    const isDry = (d: DailyForecastItem) => {
      const wet =
        d.condition === 'rain' ||
        d.condition === 'heavy-rain' ||
        d.condition === 'thunderstorm' ||
        d.condition === 'snow' ||
        d.condition === 'sleet';
      return !wet && d.rainTotalMm < 0.4 && d.rainChance < 30;
    };
    let bestStart = -1;
    let bestLen = 0;
    let curStart = -1;
    let curLen = 0;
    city.daily.forEach((day, idx) => {
      if (isDry(day)) {
        if (curStart === -1) curStart = idx;
        curLen++;
        if (curLen > bestLen) {
          bestLen = curLen;
          bestStart = curStart;
        }
      } else {
        curStart = -1;
        curLen = 0;
      }
    });
    if (bestLen === 0 || bestStart < 0) {
      return {
        headline: tr('Better to wait', 'Lepiej poczekać z myjnią'),
        detail: tr('Rain expected across the next days', 'Opady w najbliższych dniach'),
        quality: 0,
      };
    }
    const startDay = translateDayName(city.daily[bestStart].day);
    const endDay = translateDayName(city.daily[bestStart + bestLen - 1].day);
    const range = bestLen === 1 ? startDay : `${startDay} – ${endDay}`;
    if (bestLen >= 3) {
      return {
        headline: tr('Great wash window', 'Świetne okno na myjnię'),
        detail: tr(`${range} (${bestLen} dry days)`, `${range} (${bestLen} suche dni)`),
        quality: 2,
      };
    }
    if (bestLen === 2) {
      return {
        headline: tr('Good wash window', 'Dobre okno na myjnię'),
        detail: tr(`${range} (2 dry days)`, `${range} (2 suche dni)`),
        quality: 2,
      };
    }
    return {
      headline: tr('Short dry window', 'Krótkie suche okno'),
      detail: tr(`${range} (1 dry day)`, `${range} (1 suchy dzień)`),
      quality: 1,
    };
  })();

  // Morning windshield frost / scraping risk
  const morningFrost = (() => {
    const tomorrow = city.daily[1] ?? city.daily[0];
    const lowCheck = Math.min(tomorrow?.lowC ?? city.current.lowC, city.current.lowC);
    const tempStr = formatTemp(lowCheck, units);
    const highHumidity = city.current.humidity >= 80 || city.current.tempC - city.current.dewPointC <= 2;
    if (lowCheck <= 0) {
      return {
        headline: tr('Windshield scraping likely', 'Możliwe skrobanie szyb rano'),
        detail: tr(`Morning low near ${tempStr} — plan +5 min`, `Rano ok. ${tempStr} — zaplanuj +5 min`),
        highRisk: true,
      };
    }
    if (lowCheck <= 2 && highHumidity) {
      return {
        headline: tr('Light frost possible', 'Możliwy lekki szron'),
        detail: tr(`Low near ${tempStr} · damp air (${city.current.humidity}%)`, `Min. ok. ${tempStr} · wilgotno (${city.current.humidity}%)`),
        highRisk: true,
      };
    }
    if (lowCheck <= 5 && highHumidity) {
      return {
        headline: tr('Dew & fogging risk', 'Rosa i parowanie szyb'),
        detail: tr(`No frost (${tempStr}), clear glass before driving`, `Bez mrozu (${tempStr}), przewietrz szyby`),
        highRisk: false,
      };
    }
    return {
      headline: tr('No morning frost', 'Brak porannego szronu'),
      detail: tr(`Morning low near ${tempStr} — clear start`, `Rano ok. ${tempStr} — bez skrobania`),
      highRisk: false,
    };
  })();

  const tireAdvice = computeSeasonalTireAdvice(city, units);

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

      {/* Section 1b: Driver Care Insights (Car Wash, Morning Frost, Seasonal Tires & Washer Fluid) */}
      <section
        aria-label={tr('Driver Care Insights', 'Wskazówki dla kierowcy')}
        className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4"
      >
        <div className="bg-white dark:bg-[#151A23] rounded-[24px] p-5 border border-slate-200/80 dark:border-white/[0.06] flex items-start gap-4">
          <div
            className={`w-11 h-11 rounded-2xl flex items-center justify-center shrink-0 ${
              carWash.quality === 2
                ? 'bg-emerald-500/12 text-emerald-600 dark:text-emerald-400'
                : carWash.quality === 1
                ? 'bg-sky-500/12 text-sky-600 dark:text-sky-400'
                : 'bg-amber-500/12 text-amber-600 dark:text-amber-400'
            }`}
          >
            <Sparkles className="w-5 h-5" />
          </div>
          <div className="min-w-0">
            <div className="text-xs font-medium text-slate-500 dark:text-slate-400">
              {tr('Car Wash Window', 'Okno na myjnię')}
            </div>
            <div className="font-display text-base font-semibold text-slate-900 dark:text-white mt-0.5">
              {carWash.headline}
            </div>
            <div className="text-xs text-slate-600 dark:text-slate-300 mt-1">
              {carWash.detail}
            </div>
          </div>
        </div>

        <div className="bg-white dark:bg-[#151A23] rounded-[24px] p-5 border border-slate-200/80 dark:border-white/[0.06] flex items-start gap-4">
          <div
            className={`w-11 h-11 rounded-2xl flex items-center justify-center shrink-0 ${
              morningFrost.highRisk
                ? 'bg-amber-500/12 text-amber-600 dark:text-amber-400'
                : 'bg-sky-500/12 text-sky-600 dark:text-sky-400'
            }`}
          >
            <Snowflake className="w-5 h-5" />
          </div>
          <div className="min-w-0">
            <div className="text-xs font-medium text-slate-500 dark:text-slate-400">
              {tr('Morning Frost & Windshield', 'Poranny szron szyb')}
            </div>
            <div className="font-display text-base font-semibold text-slate-900 dark:text-white mt-0.5">
              {morningFrost.headline}
            </div>
            <div className="text-xs text-slate-600 dark:text-slate-300 mt-1">
              {morningFrost.detail}
            </div>
          </div>
        </div>

        <div className="bg-white dark:bg-[#151A23] rounded-[24px] p-5 border border-slate-200/80 dark:border-white/[0.06] flex items-start gap-4 sm:col-span-2 lg:col-span-1">
          <div
            className={`w-11 h-11 rounded-2xl flex items-center justify-center shrink-0 ${
              tireAdvice.mode === 2
                ? 'bg-sky-500/12 text-sky-600 dark:text-sky-400'
                : tireAdvice.mode === 1
                ? 'bg-amber-500/12 text-amber-600 dark:text-amber-400'
                : 'bg-emerald-500/12 text-emerald-600 dark:text-emerald-400'
            }`}
          >
            <Thermometer className="w-5 h-5" />
          </div>
          <div className="min-w-0">
            <div className="text-xs font-medium text-slate-500 dark:text-slate-400">
              {tr('Tires & Washer Fluid', 'Opony i płyn do spryskiwaczy')}
            </div>
            <div className="font-display text-base font-semibold text-slate-900 dark:text-white mt-0.5">
              {tireAdvice.headline}
            </div>
            <div className="text-xs text-slate-600 dark:text-slate-300 mt-1">
              {tireAdvice.detail} · {tireAdvice.washerFluidNote}
            </div>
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
