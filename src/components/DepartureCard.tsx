import { useEffect, useMemo, useState } from 'react';
import { CloudFog, Clock, Droplet, Snowflake, TriangleAlert, Wind, Zap } from 'lucide-react';
import type { UnitSystem, WeatherCityData } from '../types/weather';
import { formatTemp } from '../data/weatherData';
import { tr } from '../i18n/translations';
import { planDeparture, type HazardKind } from '../utils/departure';

const ICONS: Record<HazardKind, typeof Wind> = {
  storm: Zap,
  ice: TriangleAlert,
  snow: Snowflake,
  rain: Droplet,
  fog: CloudFog,
  wind: Wind,
};

// Height as well as color shows the rating, so it does not depend on color vision
const BARS = ['h-4', 'h-[30px]', 'h-[46px]'];
const COLORS = ['bg-green-600 dark:bg-green-500', 'bg-amber-600 dark:bg-amber-500', 'bg-red-600 dark:bg-red-500'];
const levelName = (level: number) =>
  [tr('Good conditions', 'Dobre warunki'), tr('Take care', 'Uważaj'), tr('Better to wait', 'Lepiej poczekaj')][level];

/** When to leave: the coming hours rated for driving. Mirrors DepartureCard.kt in the Android app. */
export function DepartureCard({ city, units }: { city: WeatherCityData; units: UnitSystem }) {
  const plan = useMemo(() => planDeparture(city, units), [city, units]);
  const [selected, setSelected] = useState(0);
  useEffect(() => setSelected(0), [city.id, city.hourly]);
  if (!plan) return null;

  const { hours } = plan;
  const index = Math.min(selected, hours.length - 1);
  const active = hours[index];
  const nameOf = (i: number) => (i === 0 ? tr('Now', 'Teraz') : hours[i].time);
  const warning = city.imgwWarnings?.[0];

  return (
    <section
      aria-label={tr('Best time to leave', 'Kiedy najlepiej wyjechać')}
      className="bg-white dark:bg-[#151A23] rounded-[28px] p-6 border border-slate-200/80 dark:border-white/[0.06]"
    >
      <div className="flex items-center gap-2 text-xs font-medium text-slate-500 dark:text-slate-400">
        <Clock className="w-4 h-4 text-blue-600 dark:text-sky-400 shrink-0" />
        <span>
          {tr('Best time to leave', 'Kiedy najlepiej wyjechać?')} · {hours.length} {tr('hours', 'godz.')}
        </span>
      </div>
      <h2 className="mt-1.5 font-display text-2xl font-semibold tracking-tight text-slate-900 dark:text-white leading-tight [text-wrap:balance]">
        {plan.headline}
      </h2>
      <p className="mt-1.5 text-sm text-slate-600 dark:text-slate-300">{plan.reason}</p>
      {warning && (
        <p className="mt-1 text-sm font-medium text-amber-700 dark:text-amber-300">
          {tr('Check the IMGW warning', 'Sprawdź ostrzeżenie IMGW')}: {warning.event}
        </p>
      )}

      <div
        role="group"
        aria-label={tr('Conditions hour by hour', 'Warunki godzina po godzinie')}
        className="mt-4 -mx-1 flex"
      >
        {hours.map((h, i) => {
          const Icon = h.icon && ICONS[h.icon];
          return (
            <button
              key={h.time}
              type="button"
              onClick={() => setSelected(i)}
              aria-pressed={i === index}
              aria-label={`${nameOf(i)}: ${levelName(h.level)}${h.reasons.length ? `, ${h.reasons.join(', ')}` : ''}`}
              className={`flex-1 min-w-0 pt-1.5 pb-1 rounded-[10px] flex flex-col items-center cursor-pointer focus-visible:outline-2 focus-visible:outline-blue-500 ${
                i === index ? 'bg-slate-900/[0.07] dark:bg-white/[0.09]' : ''
              }`}
            >
              <span className="h-[18px] text-slate-600 dark:text-slate-300">
                {Icon && <Icon className="w-[17px] h-[17px]" />}
              </span>
              <span className="mt-1 h-[46px] w-full px-0.5 flex items-end">
                <span className={`w-full rounded-[6px] ${BARS[h.level]} ${COLORS[h.level]}`} />
              </span>
              <span className="mt-1.5 h-4 text-[11px] leading-4 text-slate-500 dark:text-slate-400 whitespace-nowrap tabular-nums">
                {i % 3 === 0 ? nameOf(i) : ''}
              </span>
            </button>
          );
        })}
      </div>

      <div aria-live="polite" className="mt-3 pt-3.5 border-t border-slate-200 dark:border-white/10 flex gap-3 min-h-[64px]">
        <span className={`mt-1.5 w-2.5 h-2.5 rounded-full shrink-0 ${COLORS[active.level]}`} aria-hidden="true" />
        <div className="min-w-0">
          <div className="text-sm font-semibold text-slate-900 dark:text-white">
            {nameOf(index)} · {levelName(active.level)}
          </div>
          <div className="mt-0.5 text-[13px] text-slate-600 dark:text-slate-300 first-letter:uppercase">
            {active.reasons.join(', ') || tr('no problems expected', 'bez utrudnień')} · {formatTemp(active.tempC, units)}
          </div>
        </div>
      </div>
      <div className="mt-3 flex flex-wrap gap-x-4 gap-y-1.5 text-xs text-slate-500 dark:text-slate-400">
        {[0, 1, 2].map((level) => (
          <span key={level} className="inline-flex items-center gap-1.5">
            <span className={`w-2.5 h-2.5 rounded-[3px] ${COLORS[level]}`} />
            {levelName(level)}
          </span>
        ))}
      </div>
    </section>
  );
}
