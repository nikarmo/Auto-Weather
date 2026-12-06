import { useEffect, useState } from 'react';
import {
  Cloud,
  CloudDrizzle,
  CloudFog,
  CloudHail,
  CloudLightning,
  CloudRain,
  CloudSnow,
  CloudSun,
  Radar,
  CalendarClock,
  MapPin,
  Volume2,
  VolumeX,
  Loader2,
  Sun,
  Moon,
  CarFront,
} from 'lucide-react';
import type { AutoView, UnitSystem, WeatherCondition } from '../types/weather';
import { tr } from '../i18n/translations';

interface AutoRailProps {
  activeView: AutoView;
  activeCondition: WeatherCondition;
  onSelectView: (view: AutoView) => void;
  isDark: boolean;
  onToggleTheme: () => void;
  units: UnitSystem;
  onToggleUnits: () => void;
  isSpeaking: boolean;
  isGeneratingVoice?: boolean;
  onToggleVoice: () => void;
}

function getConditionNavIcon(condition: WeatherCondition) {
  switch (condition) {
    case 'clear':
      return Sun;
    case 'partly-cloudy':
      return CloudSun;
    case 'cloudy':
      return Cloud;
    case 'drizzle':
      return CloudDrizzle;
    case 'thunderstorm':
      return CloudLightning;
    case 'snow':
      return CloudSnow;
    case 'sleet':
      return CloudHail;
    case 'fog':
      return CloudFog;
    case 'rain':
    case 'heavy-rain':
    default:
      return CloudRain;
  }
}

const NAV_ITEMS: Array<{
  id: AutoView;
  en: string;
  pl: string;
  icon: typeof CloudRain;
}> = [
  { id: 'dashboard', en: 'Now', pl: 'Teraz', icon: CloudRain },
  { id: 'radar', en: 'Radar', pl: 'Radar', icon: Radar },
  { id: 'forecast', en: 'Forecast', pl: 'Prognoza', icon: CalendarClock },
  { id: 'locations', en: 'Places', pl: 'Miejsca', icon: MapPin },
  { id: 'aa-preview', en: 'AA Car', pl: 'Auto AA', icon: CarFront },
];

export function AutoRail({
  activeView,
  activeCondition,
  onSelectView,
  isDark,
  onToggleTheme,
  units,
  onToggleUnits,
  isSpeaking,
  isGeneratingVoice = false,
  onToggleVoice,
}: AutoRailProps) {
  const [clock, setClock] = useState<string>(() =>
    new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', hour12: false })
  );

  useEffect(() => {
    const interval = setInterval(() => {
      setClock(
        new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit', hour12: false })
      );
    }, 15000);
    return () => clearInterval(interval);
  }, []);

  const NowWeatherIcon = getConditionNavIcon(activeCondition);

  return (
    <>
      {/* Desktop / Automotive Widescreen Left Driver Rail */}
      <aside
        aria-label="Android Auto Navigation Rail"
        className="hidden lg:flex flex-col items-center justify-between w-[92px] shrink-0 py-5 px-2.5 bg-white dark:bg-[#0E1219] border-r border-slate-200/80 dark:border-white/[0.06] select-none"
      >
        {/* Top Time Display (Android Auto Status) */}
        <div className="flex flex-col items-center gap-1">
          <time className="font-display text-xl font-semibold tracking-tight text-slate-900 dark:text-white tabular-nums">
            {clock}
          </time>
          <span className="text-[11px] font-medium text-slate-500 dark:text-slate-400">
            Auto
          </span>
        </div>

        {/* Center Primary View Switcher (Oversized One UI Squircles) */}
        <nav className="flex flex-col items-center gap-3 w-full">
          {NAV_ITEMS.map((item) => {
            const Icon = item.id === 'dashboard' ? NowWeatherIcon : item.icon;
            const active = activeView === item.id;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => onSelectView(item.id)}
                aria-current={active ? 'page' : undefined}
                className={`w-full min-h-[60px] py-2 px-1 rounded-[20px] flex flex-col items-center justify-center gap-1 transition-all duration-150 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-500 cursor-pointer ${
                  active
                    ? 'bg-blue-600 text-white shadow-sm'
                    : 'text-slate-600 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-white/[0.07] hover:text-slate-900 dark:hover:text-white'
                }`}
              >
                <Icon className="w-5 h-5 shrink-0" />
                <span className="text-[11px] font-semibold tracking-tight whitespace-nowrap">
                  {tr(item.en, item.pl)}
                </span>
              </button>
            );
          })}
        </nav>

        {/* Bottom Driver Quick Controls */}
        <div className="flex flex-col items-center gap-2.5 w-full">
          <button
            type="button"
            onClick={onToggleVoice}
            aria-label={
              isSpeaking || isGeneratingVoice
                ? tr('Stop Gemini voice briefing', 'Zatrzymaj komunikat Gemini')
                : tr('Speak forecast & rain with Gemini', 'Przeczytaj prognozę opadów z Gemini')
            }
            title={
              isSpeaking || isGeneratingVoice
                ? tr('Stop Gemini Voice Briefing', 'Zatrzymaj komunikat Gemini')
                : tr('Gemini Voice Rain Briefing', 'Komunikat głosowy Gemini')
            }
            className={`w-12 h-12 rounded-[18px] flex items-center justify-center transition-colors focus-visible:outline-2 focus-visible:outline-blue-500 cursor-pointer ${
              isSpeaking || isGeneratingVoice
                ? 'bg-amber-500 text-white'
                : 'bg-slate-100 dark:bg-white/[0.07] text-slate-700 dark:text-slate-200 hover:bg-slate-200 dark:hover:bg-white/[0.12]'
            }`}
          >
            {isGeneratingVoice ? (
              <Loader2 className="w-5 h-5 animate-spin" />
            ) : isSpeaking ? (
              <VolumeX className="w-5 h-5" />
            ) : (
              <Volume2 className="w-5 h-5" />
            )}
          </button>

          <button
            type="button"
            onClick={onToggleUnits}
            aria-label={tr(
              `Switch to ${units === 'metric' ? 'imperial' : 'metric'} units`,
              `Przełącz jednostki na ${units === 'metric' ? 'imperialne' : 'metryczne'}`
            )}
            title={tr('Switch Temperature & Rain Units', 'Zmień jednostki temperatury i opadów')}
            className="w-12 h-12 rounded-[18px] bg-slate-100 dark:bg-white/[0.07] hover:bg-slate-200 dark:hover:bg-white/[0.12] text-slate-800 dark:text-slate-100 font-display text-sm font-semibold flex items-center justify-center transition-colors focus-visible:outline-2 focus-visible:outline-blue-500 cursor-pointer"
          >
            {units === 'metric' ? '°C' : '°F'}
          </button>

          <button
            type="button"
            onClick={onToggleTheme}
            aria-label={
              isDark
                ? tr('Switch to Day Drive theme', 'Przełącz na tryb dzienny')
                : tr('Switch to Night Drive theme', 'Przełącz na tryb nocny')
            }
            title={isDark ? tr('Day Drive Mode', 'Tryb dzienny') : tr('Night Drive Mode', 'Tryb nocny')}
            className="w-12 h-12 rounded-[18px] bg-slate-100 dark:bg-white/[0.07] hover:bg-slate-200 dark:hover:bg-white/[0.12] text-slate-700 dark:text-slate-200 flex items-center justify-center transition-colors focus-visible:outline-2 focus-visible:outline-blue-500 cursor-pointer"
          >
            {isDark ? <Sun className="w-5 h-5" /> : <Moon className="w-5 h-5" />}
          </button>
        </div>
      </aside>

      {/* Mobile / Narrow Tablet Bottom Thumb Dock (compact <= 68px height) */}
      <nav
        aria-label={tr('Mobile Navigation', 'Nawigacja mobilna')}
        className="lg:hidden fixed bottom-0 inset-x-0 z-40 h-16 px-2 bg-white/95 dark:bg-[#0E1219]/95 backdrop-blur-md border-t border-slate-200/80 dark:border-white/[0.08] grid grid-cols-5 items-center gap-1"
      >
        {NAV_ITEMS.map((item) => {
          const Icon = item.id === 'dashboard' ? NowWeatherIcon : item.icon;
          const active = activeView === item.id;
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => onSelectView(item.id)}
              aria-current={active ? 'page' : undefined}
              className={`min-h-[48px] rounded-[16px] flex flex-col items-center justify-center gap-0.5 transition-colors cursor-pointer ${
                active
                  ? 'text-blue-600 dark:text-sky-400 bg-blue-50 dark:bg-blue-500/15'
                  : 'text-slate-500 dark:text-slate-400'
              }`}
            >
              <Icon className="w-5 h-5" />
              <span className="text-[11px] font-semibold leading-none whitespace-nowrap">
                {tr(item.en, item.pl)}
              </span>
            </button>
          );
        })}
      </nav>
    </>
  );
}
