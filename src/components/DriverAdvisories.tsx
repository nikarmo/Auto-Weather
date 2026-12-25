import type { ReactNode } from 'react';
import { AlertTriangle, Brain, CloudLightning, Droplets, Sun, Wind } from 'lucide-react';
import type { UnitSystem, WeatherCityData } from '../types/weather';
import { tr, translateRoadCondition } from '../i18n/translations';
import {
  computeDriverBiometAdvice,
  computeStormHailAdvice,
  computeSunGlareAdvice,
} from '../utils/driverInsights';

interface AdvisoryRowProps {
  icon: ReactNode;
  title: string;
  detail: string;
}

function AdvisoryRow({ icon, title, detail }: AdvisoryRowProps) {
  return (
    <li className="flex items-start gap-3 py-2.5 first:pt-0 last:pb-0">
      <span className="shrink-0 mt-0.5" aria-hidden="true">
        {icon}
      </span>
      <div className="min-w-0">
        <div className="text-sm font-semibold text-white leading-snug">{title}</div>
        {detail && <div className="mt-0.5 text-xs text-sky-50/85 leading-snug">{detail}</div>}
      </div>
    </li>
  );
}

/** What the driver should do about cabin air and the windshield, or null when nothing. */
function cabinAdvice(city: WeatherCityData): { title: string; detail: string; airIssue: boolean } | null {
  const { current, airQuality: aq } = city;
  const smog = aq != null && (aq.level >= 3 || (aq.pm25 ?? 0) >= 35 || (aq.pm10 ?? 0) >= 55);
  const pollen = !smog && aq != null && (aq.pollenLevel ?? 0) >= 3;
  const spread = current.tempC - current.dewPointC;
  const fogging =
    spread <= 2 ||
    (current.tempC <= 1 && current.humidity >= 85) ||
    (current.humidity >= 88 && current.tempC <= 14);
  if (!smog && !pollen && !fogging) return null;

  const pollenName = aq?.dominantPollenPl ? tr(aq.dominantPollenEn || 'pollen', aq.dominantPollenPl) : '';
  const airTitle = smog
    ? tr('Smog', 'Smog')
    : pollenName
      ? tr(`High pollen: ${pollenName}`, `Wysokie pylenie: ${pollenName}`)
      : tr('High pollen', 'Wysokie pylenie');

  if ((smog || pollen) && fogging) {
    return {
      title: `${airTitle} · ${tr('windows fogging', 'parowanie szyb')}`,
      detail: tr('Recirculation with A/C on the windshield', 'Obieg zamknięty z A/C na szybę'),
      airIssue: true,
    };
  }
  if (smog || pollen) {
    return {
      title: airTitle,
      detail: smog
        ? tr('Switch the cabin to recirculation', 'Włącz obieg zamknięty w kabinie')
        : tr('Use recirculation and the cabin filter', 'Włącz obieg zamknięty i filtr kabinowy'),
      airIssue: true,
    };
  }
  return {
    title:
      current.tempC <= 1
        ? tr('Windshield frost and fogging', 'Szron i parowanie szyb')
        : tr('Windows fogging', 'Parowanie szyb'),
    detail: tr('Vent on the windshield with A/C', 'Nawiew na szybę z A/C'),
    airIssue: false,
  };
}

/** One panel with every driving hint, ordered like the advisory block on the Android Auto dashboard. */
export function DriverAdvisories({ city, units }: { city: WeatherCityData; units: UnitSystem }) {
  const { current } = city;
  const warnings = city.imgwWarnings || [];
  const imgw = warnings[0];
  const storm = computeStormHailAdvice(city);
  const glare = computeSunGlareAdvice(city, null);
  const cabin = cabinAdvice(city);
  const biomet = computeDriverBiometAdvice(city, units);
  const imgwColor =
    imgw?.level === 3 ? 'text-red-300' : imgw?.level === 2 ? 'text-orange-300' : 'text-amber-300';

  return (
    <ul
      aria-label={tr('Driver advisories', 'Wskazówki dla kierowcy')}
      className="relative z-10 rounded-[18px] bg-slate-950/25 px-4 py-3.5 divide-y divide-white/10"
    >
      {imgw && (
        <AdvisoryRow
          icon={<AlertTriangle className={`w-4 h-4 ${imgwColor}`} />}
          title={`IMGW ${imgw.level}° · ${imgw.event}${warnings.length > 1 ? ` (+${warnings.length - 1})` : ''}`}
          detail={[imgw.validToShort && `${tr('Until', 'Do')} ${imgw.validToShort}`, imgw.description]
            .filter(Boolean)
            .join(' · ')}
        />
      )}
      {city.imgwWarningsUnavailable && (
        <AdvisoryRow
          icon={<AlertTriangle className="w-4 h-4 text-slate-300" />}
          title={tr('IMGW warnings not checked', 'Nie sprawdzono ostrzeżeń IMGW')}
          detail={tr('IMGW is not responding. See meteo.imgw.pl', 'IMGW nie odpowiada. Zajrzyj na meteo.imgw.pl')}
        />
      )}
      {storm && (
        <AdvisoryRow
          icon={<CloudLightning className={`w-4 h-4 ${storm.level >= 2 ? 'text-red-300' : 'text-amber-300'}`} />}
          title={storm.headline}
          detail={storm.detail}
        />
      )}
      <AdvisoryRow
        icon={<AlertTriangle className="w-4 h-4 text-amber-300" />}
        title={`${tr('Road', 'Droga')}: ${translateRoadCondition(current.roadCondition)}`}
        detail={current.drivingAdvisory}
      />
      {glare && (
        <AdvisoryRow
          icon={<Sun className={`w-4 h-4 ${glare.isActiveGlare ? 'text-orange-300' : 'text-amber-300'}`} />}
          title={tr('Low sun', 'Niskie słońce')}
          detail={glare.detail}
        />
      )}
      {cabin && (
        <AdvisoryRow
          icon={
            cabin.airIssue ? (
              <Wind className="w-4 h-4 text-orange-300" />
            ) : (
              <Droplets className="w-4 h-4 text-sky-300" />
            )
          }
          title={cabin.title}
          detail={cabin.detail}
        />
      )}
      {biomet.level >= 2 && (
        <AdvisoryRow
          icon={<Brain className="w-4 h-4 text-rose-300" />}
          title={`Biomet: ${biomet.statusLabel}`}
          detail={biomet.factorsText}
        />
      )}
    </ul>
  );
}
