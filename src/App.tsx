import { useEffect, useMemo, useState } from 'react';
import { Volume2, VolumeX, Sun, Moon, MapPin } from 'lucide-react';
import type { AutoView, UnitSystem, WeatherCityData } from './types/weather';
import { INITIAL_CITIES, formatRainRate, formatTemp } from './data/weatherData';
import { AutoRail } from './components/AutoRail';
import { DashboardView } from './components/DashboardView';
import { RainRadarCanvas } from './components/RainRadarCanvas';
import { ForecastView } from './components/ForecastView';
import { LocationsView } from './components/LocationsView';
import { AndroidAutoPreviewView } from './components/AndroidAutoPreviewView';
import { PWAInstallButton } from './components/PWAInstallButton';
import { OfflineIndicator } from './components/OfflineIndicator';

const STORAGE_KEYS = {
  CITIES: 'oneui_auto_weather_cities_v1',
  SELECTED: 'oneui_auto_weather_selected_v1',
  THEME: 'oneui_auto_weather_theme_v1',
  UNITS: 'oneui_auto_weather_units_v1',
};

function loadInitialCities(): WeatherCityData[] {
  try {
    const raw = localStorage.getItem(STORAGE_KEYS.CITIES);
    if (!raw) return INITIAL_CITIES;
    const parsed = JSON.parse(raw) as WeatherCityData[];
    return Array.isArray(parsed) && parsed.length > 0 ? parsed : INITIAL_CITIES;
  } catch {
    return INITIAL_CITIES;
  }
}

export default function App() {
  const [cities, setCities] = useState<WeatherCityData[]>(loadInitialCities);
  const [selectedCityId, setSelectedCityId] = useState<string>(() => {
    try {
      return localStorage.getItem(STORAGE_KEYS.SELECTED) || INITIAL_CITIES[0].id;
    } catch {
      return INITIAL_CITIES[0].id;
    }
  });
  const [activeView, setActiveView] = useState<AutoView>('dashboard');
  const [isDark, setIsDark] = useState<boolean>(() => {
    try {
      const saved = localStorage.getItem(STORAGE_KEYS.THEME);
      return saved ? saved === 'dark' : true;
    } catch {
      return true;
    }
  });
  const [units, setUnits] = useState<UnitSystem>(() => {
    try {
      const saved = localStorage.getItem(STORAGE_KEYS.UNITS);
      return saved === 'imperial' ? 'imperial' : 'metric';
    } catch {
      return 'metric';
    }
  });
  const [isSpeaking, setIsSpeaking] = useState<boolean>(false);
  const [voiceBannerText, setVoiceBannerText] = useState<string | null>(null);

  const activeCity = useMemo(
    () => cities.find((c) => c.id === selectedCityId) ?? cities[0],
    [cities, selectedCityId]
  );

  // Sync Tailwind v4 .dark class on <html> and browser theme-color meta tag
  useEffect(() => {
    document.documentElement.classList.toggle('dark', isDark);
    const metaTheme = document.querySelector('meta[name="theme-color"]');
    if (metaTheme) {
      metaTheme.setAttribute('content', isDark ? '#090C11' : '#F1F4F9');
    }
    try {
      localStorage.setItem(STORAGE_KEYS.THEME, isDark ? 'dark' : 'light');
    } catch {
      // ignore storage errors
    }
  }, [isDark]);

  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEYS.CITIES, JSON.stringify(cities));
    } catch {
      // ignore storage errors
    }
  }, [cities]);

  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEYS.SELECTED, selectedCityId);
    } catch {
      // ignore storage errors
    }
  }, [selectedCityId]);

  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEYS.UNITS, units);
    } catch {
      // ignore storage errors
    }
  }, [units]);

  // Cancel speech synthesis cleanly on unmount
  useEffect(() => {
    return () => {
      if (typeof window !== 'undefined' && 'speechSynthesis' in window) {
        window.speechSynthesis.cancel();
      }
    };
  }, []);

  const stopVoice = () => {
    if (typeof window !== 'undefined' && 'speechSynthesis' in window) {
      window.speechSynthesis.cancel();
    }
    setIsSpeaking(false);
    setVoiceBannerText(null);
  };

  const handleToggleVoice = () => {
    if (isSpeaking) {
      stopVoice();
      return;
    }

    const summary = `${activeCity.name} weather. ${formatTemp(
      activeCity.current.tempC,
      units
    )} and ${activeCity.current.conditionLabel}. ${activeCity.current.rainSummaryHeadline}. ${
      activeCity.current.rainSummarySubtext
    } Road surface is ${activeCity.current.roadCondition}.`;

    setVoiceBannerText(summary);
    setIsSpeaking(true);

    if (typeof window !== 'undefined' && 'speechSynthesis' in window) {
      window.speechSynthesis.cancel();
      const utterance = new SpeechSynthesisUtterance(summary);
      utterance.rate = 1.0;
      utterance.onend = () => {
        setIsSpeaking(false);
        setVoiceBannerText(null);
      };
      utterance.onerror = () => {
        setIsSpeaking(false);
      };
      window.speechSynthesis.speak(utterance);
    }
  };

  const handleSelectCity = (cityId: string) => {
    stopVoice();
    setSelectedCityId(cityId);
    if (activeView === 'locations') {
      setActiveView('dashboard');
    }
  };

  const handleAddCity = (newCity: WeatherCityData) => {
    setCities((prev) => [newCity, ...prev]);
    setSelectedCityId(newCity.id);
    setActiveView('dashboard');
  };

  const handleRemoveCity = (cityId: string) => {
    setCities((prev) => {
      const next = prev.filter((c) => c.id !== cityId);
      if (next.length === 0) return prev;
      if (selectedCityId === cityId) {
        setSelectedCityId(next[0].id);
      }
      return next;
    });
  };

  const viewTitle =
    activeView === 'dashboard'
      ? 'Weather'
      : activeView === 'radar'
      ? 'Rain Radar'
      : activeView === 'forecast'
      ? 'Hourly & 7-Day'
      : activeView === 'aa-preview'
      ? 'Android Auto Preview'
      : 'Routes & Cities';

  return (
    <div className="min-h-screen lg:h-screen w-full flex flex-col lg:flex-row bg-[#F1F4F9] dark:bg-[#090C11] text-slate-900 dark:text-[#F4F7FB] overflow-x-hidden lg:overflow-hidden">
      {/* Left Vertical Android Auto Driver Rail (Desktop) & Bottom Dock (Mobile) */}
      <AutoRail
        activeView={activeView}
        onSelectView={setActiveView}
        isDark={isDark}
        onToggleTheme={() => setIsDark((d) => !d)}
        units={units}
        onToggleUnits={() => setUnits((u) => (u === 'metric' ? 'imperial' : 'metric'))}
        isSpeaking={isSpeaking}
        onToggleVoice={handleToggleVoice}
      />

      {/* Main One UI Infotainment Canvas */}
      <div className="flex-1 flex flex-col min-w-0 lg:h-full">
        {/* Clean One UI Header Strip */}
        <header className="shrink-0 h-16 px-5 sm:px-7 border-b border-slate-200/80 dark:border-white/[0.06] bg-[#F1F4F9]/90 dark:bg-[#090C11]/90 backdrop-blur-md flex items-center justify-between gap-4">
          {/* Zone 1: Single-line App Title */}
          <div className="flex items-center gap-3 min-w-0">
            <span className="font-display text-lg sm:text-xl font-semibold tracking-tight text-slate-900 dark:text-white whitespace-nowrap shrink-0">
              One UI Weather
            </span>
            <span className="text-slate-300 dark:text-slate-700" aria-hidden="true">
              /
            </span>
            <span className="text-sm font-medium text-slate-500 dark:text-slate-400 truncate">
              {viewTitle}
            </span>
          </div>

          {/* Zone 2: Quick City Switcher Strip (Desktop) */}
          <div className="hidden md:flex items-center gap-1 p-1 rounded-[16px] bg-white dark:bg-[#151A23] border border-slate-200/80 dark:border-white/[0.06]">
            {cities.slice(0, 4).map((c) => {
              const active = c.id === activeCity.id;
              return (
                <button
                  key={c.id}
                  type="button"
                  onClick={() => handleSelectCity(c.id)}
                  className={`min-h-[38px] px-3.5 py-1.5 rounded-[12px] text-xs font-semibold transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                    active
                      ? 'bg-blue-600 text-white'
                      : 'text-slate-600 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white'
                  }`}
                >
                  {c.name} {formatTemp(c.current.tempC, units)}
                </button>
              );
            })}
          </div>

          {/* Zone 3: Quick Action (Mobile theme/voice/unit controls or Active City status on desktop) */}
          <div className="flex items-center gap-2 shrink-0">
            <button
              type="button"
              onClick={() => setActiveView('locations')}
              className="hidden sm:inline-flex lg:hidden min-h-[40px] px-3 rounded-[12px] bg-white dark:bg-[#151A23] text-xs font-semibold text-slate-700 dark:text-slate-200 items-center gap-1.5 whitespace-nowrap shrink-0 cursor-pointer"
            >
              <MapPin className="w-3.5 h-3.5 text-blue-600 dark:text-sky-400" />
              <span>{activeCity.name}</span>
            </button>

            <button
              type="button"
              onClick={handleToggleVoice}
              aria-label={isSpeaking ? 'Stop voice briefing' : 'Speak rain forecast'}
              className={`lg:hidden min-h-[40px] min-w-[40px] rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${
                isSpeaking
                  ? 'bg-amber-500 text-white'
                  : 'bg-white dark:bg-[#151A23] text-slate-700 dark:text-slate-200 border border-slate-200/80 dark:border-white/[0.06]'
              }`}
            >
              {isSpeaking ? <VolumeX className="w-4 h-4" /> : <Volume2 className="w-4 h-4" />}
            </button>

            <button
              type="button"
              onClick={() => setUnits((u) => (u === 'metric' ? 'imperial' : 'metric'))}
              className="lg:hidden min-h-[40px] min-w-[40px] rounded-[12px] bg-white dark:bg-[#151A23] border border-slate-200/80 dark:border-white/[0.06] text-xs font-display font-semibold text-slate-800 dark:text-slate-100 flex items-center justify-center cursor-pointer"
            >
              {units === 'metric' ? '°C' : '°F'}
            </button>

            <button
              type="button"
              onClick={() => setIsDark((d) => !d)}
              aria-label="Toggle Day and Night mode"
              className="lg:hidden min-h-[40px] min-w-[40px] rounded-[12px] bg-white dark:bg-[#151A23] border border-slate-200/80 dark:border-white/[0.06] text-slate-700 dark:text-slate-200 flex items-center justify-center cursor-pointer"
            >
              {isDark ? <Sun className="w-4 h-4" /> : <Moon className="w-4 h-4" />}
            </button>

            <div className="hidden xl:flex items-center gap-2 text-xs text-slate-500 dark:text-slate-400 tabular-nums whitespace-nowrap shrink-0 mr-1">
              <span>{activeCity.current.conditionLabel}</span>
              <span aria-hidden="true">·</span>
              <span className="font-mono text-blue-600 dark:text-sky-400">
                {formatRainRate(activeCity.current.rainRateMmH, units)}
              </span>
            </div>

            <PWAInstallButton />
          </div>
        </header>

        {/* Active Voice Briefing Banner (Non-blocking, dismissible) */}
        {voiceBannerText && (
          <div className="shrink-0 mx-5 sm:mx-7 mt-4 px-5 py-3.5 rounded-[20px] bg-blue-600 text-white flex items-center justify-between gap-4">
            <div className="flex items-center gap-3 min-w-0">
              <Volume2 className="w-5 h-5 shrink-0 text-sky-200" />
              <p className="text-sm font-medium truncate">{voiceBannerText}</p>
            </div>
            <button
              type="button"
              onClick={stopVoice}
              className="min-h-[40px] px-3.5 py-1.5 rounded-[12px] bg-white/18 hover:bg-white/28 text-xs font-semibold whitespace-nowrap shrink-0 transition-colors cursor-pointer"
            >
              Stop
            </button>
          </div>
        )}

        {/* Main Scrollable Infotainment Viewport */}
        <main className="flex-1 auto-scroll overflow-y-auto px-5 sm:px-7 py-5 pb-24 lg:pb-6">
          <div className="max-w-[1440px] mx-auto h-full">
            {activeView === 'dashboard' && (
              <DashboardView
                city={activeCity}
                units={units}
                isDark={isDark}
                onNavigate={setActiveView}
              />
            )}

            {activeView === 'radar' && (
              <div className="h-full min-h-[580px] flex flex-col">
                <RainRadarCanvas
                  city={activeCity}
                  units={units}
                  isDark={isDark}
                />
              </div>
            )}

            {activeView === 'forecast' && (
              <ForecastView city={activeCity} units={units} />
            )}

            {activeView === 'locations' && (
              <LocationsView
                cities={cities}
                selectedCityId={activeCity.id}
                units={units}
                onSelectCity={handleSelectCity}
                onAddCity={handleAddCity}
                onRemoveCity={handleRemoveCity}
              />
            )}

            {activeView === 'aa-preview' && (
              <AndroidAutoPreviewView
                cities={cities}
                activeCity={activeCity}
                units={units}
                isDark={isDark}
                onSelectCity={handleSelectCity}
                onToggleUnits={() => setUnits((u) => (u === 'metric' ? 'imperial' : 'metric'))}
                onToggleTheme={() => setIsDark((d) => !d)}
              />
            )}
          </div>
        </main>
      </div>

      <OfflineIndicator />
    </div>
  );
}
