import { useState } from 'react';
import {
  Plus,
  Trash2,
  Check,
  MapPin,
  Search,
  Loader2,
  LocateFixed,
  ArrowUpToLine,
  Car,
  Snowflake,
  SlidersHorizontal,
} from 'lucide-react';
import type { UnitSystem, WeatherCityData, WeatherProvider } from '../types/weather';
import {
  QUICK_ADD_PRESETS,
  createCustomCityData,
  formatRainRate,
  formatTemp,
} from '../data/weatherData';
import { searchPlaces, type GeocodedPlace } from '../services/weatherApi';
import { hasLiveData } from '../utils/liveData';
import { WeatherIcon } from './WeatherIcon';
import {
  tr,
  translatePlaceType,
  translateRainHeadline,
  translateRoadCondition,
} from '../i18n/translations';

interface LocationsViewProps {
  cities: WeatherCityData[];
  selectedCityId: string;
  units: UnitSystem;
  provider: WeatherProvider;
  isLocating: boolean;
  forceGpsOnStart: boolean;
  gpsRefreshIntervalMin: number;
  widgetOpacityPercent: number;
  morningFrostEnabled: boolean;
  morningFrostHour: number;
  onSelectCity: (cityId: string) => void;
  onAddCity: (city: WeatherCityData, options?: { selectImmediately?: boolean }) => void;
  onRemoveCity: (cityId: string) => void;
  onPinCityToTop: (cityId: string) => void;
  onUseCurrentLocation: () => void;
  onToggleForceGpsOnStart: (enabled: boolean) => void;
  onSelectGpsIntervalMin: (minutes: number) => void;
  onSelectWidgetOpacity: (percent: number) => void;
  onToggleMorningFrost: (enabled: boolean) => void;
  onSelectMorningFrostHour: (hour: number) => void;
}

const GPS_INTERVAL_OPTIONS = [0, 5, 10, 15, 30] as const;
const WIDGET_OPACITY_OPTIONS = [100, 85, 65, 45, 25] as const;
const FROST_HOUR_OPTIONS = [5, 6, 7, 8] as const;

export function LocationsView({
  cities,
  selectedCityId,
  units,
  provider,
  isLocating,
  forceGpsOnStart,
  gpsRefreshIntervalMin,
  widgetOpacityPercent,
  morningFrostEnabled,
  morningFrostHour,
  onSelectCity,
  onAddCity,
  onRemoveCity,
  onPinCityToTop,
  onUseCurrentLocation,
  onToggleForceGpsOnStart,
  onSelectGpsIntervalMin,
  onSelectWidgetOpacity,
  onToggleMorningFrost,
  onSelectMorningFrostHour,
}: LocationsViewProps) {
  const [query, setQuery] = useState('');
  const [isSearching, setIsSearching] = useState(false);
  const [searchResults, setSearchResults] = useState<GeocodedPlace[]>([]);
  const [searchMessage, setSearchMessage] = useState<string | null>(null);

  const currentGpsCity = cities.find((c) => c.isCurrentLocation);

  const isPlaceAlreadySaved = (place: GeocodedPlace) =>
    cities.some(
      (c) =>
        !c.isCurrentLocation &&
        c.name.toLowerCase() === place.name.toLowerCase() &&
        Math.abs(c.coordinates.lat - place.lat) < 0.08 &&
        Math.abs(c.coordinates.lng - place.lng) < 0.08
    );

  const handleSearch = async (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = query.trim();
    if (trimmed.length < 2 || isSearching) return;

    setIsSearching(true);
    setSearchMessage(null);
    try {
      const results = await searchPlaces(trimmed, provider);
      setSearchResults(results);
      if (results.length === 0) {
        setSearchMessage(
          tr(
            `No cities or places found for "${trimmed}". Try a nearby town or landmark.`,
            `Nie znaleziono miast ani miejsc dla „${trimmed}”. Spróbuj pobliskiej miejscowości.`
          )
        );
      }
    } finally {
      setIsSearching(false);
    }
  };

  const handleSavePlace = (place: GeocodedPlace, selectImmediately: boolean) => {
    const newCity = createCustomCityData(
      place.name,
      place.region || place.country || tr('Saved Place', 'Zapisane miejsce'),
      place.country || '',
      { lat: place.lat, lng: place.lng }
    );
    onAddCity(newCity, { selectImmediately });
    if (selectImmediately) {
      setSearchResults([]);
      setQuery('');
    }
  };

  const handleQuickPreset = (preset: {
    name: string;
    region: string;
    country: string;
    lat: number;
    lng: number;
  }) => {
    const existing = cities.find(
      (c) => !c.isCurrentLocation && c.name.toLowerCase() === preset.name.toLowerCase()
    );
    if (existing) {
      onSelectCity(existing.id);
      return;
    }
    const newCity = createCustomCityData(preset.name, preset.region, preset.country, {
      lat: preset.lat,
      lng: preset.lng,
    });
    onAddCity(newCity, { selectImmediately: false });
  };

  return (
    <div className="flex flex-col gap-5">
      {/* Current Location (GPS) Card */}
      <section
        aria-label={tr('Current GPS Location', 'Bieżąca lokalizacja GPS')}
        className="bg-gradient-to-r from-[#1A3B66] to-[#122644] text-white rounded-[28px] p-5 sm:p-6 border border-sky-400/20 flex flex-col sm:flex-row sm:items-center justify-between gap-4"
      >
        <div className="flex flex-col gap-4 w-full">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
            <div className="flex items-start gap-3.5 min-w-0">
              <div className="w-11 h-11 rounded-[16px] bg-white/14 flex items-center justify-center shrink-0 mt-0.5">
                <LocateFixed className={`w-5 h-5 text-sky-200 ${isLocating ? 'animate-pulse' : ''}`} />
              </div>
              <div className="min-w-0">
                <h2 className="font-display text-lg sm:text-xl font-semibold">
                  {currentGpsCity
                    ? `${tr('Current Location', 'Bieżąca lokalizacja')} · ${currentGpsCity.name}`
                    : tr('Check Current Location (GPS)', 'Sprawdź bieżącą lokalizację (GPS)')}
                </h2>
                <p className="text-xs sm:text-sm text-blue-100/85 mt-0.5">
                  {currentGpsCity
                    ? hasLiveData(currentGpsCity)
                      ? `${currentGpsCity.region} · ${formatTemp(currentGpsCity.current.tempC, units)} · ${translateRainHeadline(currentGpsCity.current.rainSummaryHeadline)}`
                      : currentGpsCity.region
                    : tr(
                        'Detect your live GPS position and pin it at the top of Android Auto.',
                        'Wykryj swoją pozycję GPS i przypnij ją na górze listy Android Auto.'
                      )}
                </p>
              </div>
            </div>

            <div className="flex items-center gap-2 shrink-0">
              {currentGpsCity && selectedCityId !== currentGpsCity.id && (
                <button
                  type="button"
                  onClick={() => onSelectCity(currentGpsCity.id)}
                  className="min-h-[44px] px-4 rounded-[16px] bg-white/15 hover:bg-white/25 text-white text-xs sm:text-sm font-semibold transition-colors whitespace-nowrap cursor-pointer"
                >
                  {tr('Open', 'Otwórz')}
                </button>
              )}
              <button
                type="button"
                onClick={onUseCurrentLocation}
                disabled={isLocating}
                className="min-h-[44px] px-4 sm:px-5 rounded-[16px] bg-white text-[#102542] hover:bg-sky-50 disabled:opacity-60 text-xs sm:text-sm font-semibold inline-flex items-center gap-2 transition-colors whitespace-nowrap cursor-pointer disabled:cursor-not-allowed"
              >
                {isLocating ? (
                  <Loader2 className="w-4 h-4 animate-spin" />
                ) : (
                  <LocateFixed className="w-4 h-4" />
                )}
                <span>
                  {isLocating
                    ? tr('Locating…', 'Lokalizowanie…')
                    : currentGpsCity
                    ? tr('Refresh GPS', 'Odśwież GPS')
                    : tr('Use Current Location', 'Użyj lokalizacji')}
                </span>
              </button>
            </div>
          </div>

          {/* GPS Startup & Periodic Auto-Refresh Settings */}
          <div className="pt-3.5 border-t border-white/15 flex flex-col lg:flex-row lg:items-center justify-between gap-3">
            <button
              type="button"
              role="switch"
              aria-checked={forceGpsOnStart}
              onClick={() => onToggleForceGpsOnStart(!forceGpsOnStart)}
              className="flex items-center gap-3 text-left cursor-pointer group"
            >
              <span
                className={`w-10 h-6 rounded-full p-0.5 transition-colors flex items-center shrink-0 ${
                  forceGpsOnStart ? 'bg-sky-400 justify-end' : 'bg-white/20 justify-start'
                }`}
              >
                <span className="w-5 h-5 rounded-full bg-white shadow-sm block" />
              </span>
              <span className="text-xs sm:text-sm font-medium text-blue-50 group-hover:text-white">
                {tr('Force GPS refresh on app start', 'Wymuś odświeżenie GPS przy starcie')}
              </span>
            </button>

            <div className="flex flex-wrap items-center gap-2">
              <span className="text-xs font-medium text-blue-100/80 whitespace-nowrap">
                {tr('Auto-refresh:', 'Auto-odświeżanie:')}
              </span>
              <div className="flex items-center gap-1 p-1 rounded-[14px] bg-white/10">
                {GPS_INTERVAL_OPTIONS.map((minutes) => {
                  const selected = minutes === gpsRefreshIntervalMin;
                  const label = minutes === 0 ? tr('Off', 'Wył.') : `${minutes}m`;
                  return (
                    <button
                      key={minutes}
                      type="button"
                      onClick={() => onSelectGpsIntervalMin(minutes)}
                      className={`min-h-[32px] px-2.5 rounded-[10px] text-xs font-semibold transition-colors whitespace-nowrap cursor-pointer ${
                        selected
                          ? 'bg-white text-[#102542]'
                          : 'text-blue-100 hover:bg-white/10 hover:text-white'
                      }`}
                    >
                      {label}
                    </button>
                  );
                })}
              </div>
            </div>
          </div>
        </div>
      </section>

      {/* Morning Frost Alert & Home Widget Opacity Controls */}
      <section
        aria-label={tr('Commute Alerts & Home Widgets', 'Alerty dojazdowe i widżety')}
        className="grid grid-cols-1 lg:grid-cols-2 gap-4"
      >
        {/* Morning Frost & Black-Ice Commute Alert */}
        <div className="bg-white dark:bg-[#151A23] rounded-[26px] p-5 border border-slate-200/80 dark:border-white/[0.06] flex flex-col justify-between gap-3.5">
          <div className="flex items-start justify-between gap-3">
            <div className="flex items-start gap-3 min-w-0">
              <div className="w-10 h-10 rounded-[14px] bg-sky-500/12 text-sky-600 dark:text-sky-400 flex items-center justify-center shrink-0">
                <Snowflake className="w-5 h-5" />
              </div>
              <div className="min-w-0">
                <h3 className="font-display text-base font-semibold text-slate-900 dark:text-white">
                  {tr('Morning Frost & Black-Ice Alert', 'Poranny alert szronu i gołoledzi')}
                </h3>
                <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5">
                  {tr(
                    'Daily commute check for freezing temperatures (≤ 1°C), windshield frost, or icy roads.',
                    'Codzienne sprawdzenie ryzyka szronu szyb, mrozu (≤ 1°C) lub śliskich dróg przed wyjazdem.'
                  )}
                </p>
              </div>
            </div>
            <button
              type="button"
              role="switch"
              aria-checked={morningFrostEnabled}
              onClick={() => onToggleMorningFrost(!morningFrostEnabled)}
              className={`w-11 h-6 rounded-full p-0.5 transition-colors flex items-center shrink-0 cursor-pointer ${
                morningFrostEnabled
                  ? 'bg-blue-600 justify-end'
                  : 'bg-slate-200 dark:bg-white/15 justify-start'
              }`}
            >
              <span className="w-5 h-5 rounded-full bg-white shadow-sm block" />
            </button>
          </div>

          <div className="flex flex-wrap items-center justify-between gap-2 pt-2 border-t border-slate-100 dark:border-white/[0.06]">
            <span className="text-xs font-medium text-slate-500 dark:text-slate-400">
              {tr('Check hour:', 'Godzina sprawdzania:')}
            </span>
            <div className="flex items-center gap-1 p-1 rounded-[12px] bg-slate-100 dark:bg-white/[0.06]">
              {FROST_HOUR_OPTIONS.map((hour) => {
                const selected = hour === morningFrostHour;
                return (
                  <button
                    key={hour}
                    type="button"
                    disabled={!morningFrostEnabled}
                    onClick={() => onSelectMorningFrostHour(hour)}
                    className={`min-h-[32px] px-2.5 rounded-[9px] text-xs font-mono font-semibold transition-colors cursor-pointer disabled:opacity-45 ${
                      selected
                        ? 'bg-blue-600 text-white'
                        : 'text-slate-600 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white'
                    }`}
                  >
                    {`0${hour}:00`}
                  </button>
                );
              })}
            </div>
          </div>
        </div>

        {/* Home Widget Background Opacity */}
        <div className="bg-white dark:bg-[#151A23] rounded-[26px] p-5 border border-slate-200/80 dark:border-white/[0.06] flex flex-col justify-between gap-3.5">
          <div className="flex items-start gap-3">
            <div className="w-10 h-10 rounded-[14px] bg-blue-500/12 text-blue-600 dark:text-sky-400 flex items-center justify-center shrink-0">
              <SlidersHorizontal className="w-5 h-5" />
            </div>
            <div className="min-w-0">
              <h3 className="font-display text-base font-semibold text-slate-900 dark:text-white">
                {tr('Home Widget Opacity', 'Przezroczystość widżetów')}
              </h3>
              <p className="text-xs text-slate-500 dark:text-slate-400 mt-0.5">
                {tr(
                  'Adjust One UI & Cielo widget backdrop transparency while keeping text, icons, and IMGW badges crisp.',
                  'Dostosuj przezroczystość tła widżetów One UI i Cielo bez przyciemniania tekstu i ostrzeżeń IMGW.'
                )}
              </p>
            </div>
          </div>

          <div className="flex flex-wrap items-center justify-between gap-2 pt-2 border-t border-slate-100 dark:border-white/[0.06]">
            <span className="text-xs font-medium text-slate-500 dark:text-slate-400">
              {tr('Backdrop:', 'Tło widżetu:')}
            </span>
            <div className="flex items-center gap-1 p-1 rounded-[12px] bg-slate-100 dark:bg-white/[0.06]">
              {WIDGET_OPACITY_OPTIONS.map((pct) => {
                const selected = pct === widgetOpacityPercent;
                return (
                  <button
                    key={pct}
                    type="button"
                    onClick={() => onSelectWidgetOpacity(pct)}
                    className={`min-h-[32px] px-2.5 rounded-[9px] text-xs font-mono font-semibold transition-colors cursor-pointer ${
                      selected
                        ? 'bg-blue-600 text-white'
                        : 'text-slate-600 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white'
                    }`}
                  >
                    {pct}%
                  </button>
                );
              })}
            </div>
          </div>
        </div>
      </section>

      {/* Search & Save Cities or Places Card */}
      <section
        aria-label={tr('Search and Save Cities or Places', 'Wyszukaj i zapisz miasta lub miejsca')}
        className="bg-white dark:bg-[#151A23] rounded-[28px] p-6 border border-slate-200/80 dark:border-white/[0.06]"
      >
        <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-4">
          <div>
            <h2 className="font-display text-2xl font-semibold text-slate-900 dark:text-white">
              {tr('Saved Cities & Places', 'Zapisane miasta i miejsca')}
            </h2>
            <p className="mt-0.5 text-sm text-slate-500 dark:text-slate-400">
              {tr(
                'Search any city, town, airport, or landmark and save it for quick selection in Android Auto',
                'Wyszukaj miasto, lotnisko lub miejsce i zapisz je do szybkiego wyboru w Android Auto'
              )}
            </p>
          </div>

          <form onSubmit={handleSearch} className="flex items-center gap-2.5 w-full lg:w-auto">
            <div className="relative flex-1 lg:w-80">
              <Search className="w-4 h-4 text-slate-400 absolute left-4 top-1/2 -translate-y-1/2 pointer-events-none" />
              <input
                type="text"
                value={query}
                onChange={(e) => {
                  setQuery(e.target.value);
                  if (!e.target.value.trim()) {
                    setSearchResults([]);
                    setSearchMessage(null);
                  }
                }}
                placeholder={tr(
                  'Search city or place (e.g. Krakow, Lake Tahoe)',
                  'Szukaj miasta lub miejsca (np. Kraków, Zakopane)'
                )}
                aria-label={tr('Search for a city or place', 'Wyszukaj miasto lub miejsce')}
                className="w-full min-h-[48px] pl-11 pr-4 rounded-[18px] bg-slate-100 dark:bg-white/[0.06] text-sm text-slate-900 dark:text-white placeholder:text-slate-400 dark:placeholder:text-slate-500 focus:outline-none focus:ring-2 focus:ring-blue-500"
              />
            </div>
            <button
              type="submit"
              disabled={query.trim().length < 2 || isSearching}
              className="min-h-[48px] px-5 py-2.5 rounded-[18px] bg-blue-600 hover:bg-blue-500 disabled:opacity-45 text-white text-sm font-semibold inline-flex items-center gap-1.5 transition-colors whitespace-nowrap shrink-0 cursor-pointer disabled:cursor-not-allowed"
            >
              {isSearching ? <Loader2 className="w-4 h-4 animate-spin" /> : <Search className="w-4 h-4" />}
              <span>{isSearching ? tr('Searching', 'Szukam') : tr('Search', 'Szukaj')}</span>
            </button>
          </form>
        </div>

        {/* Multi-Result Place Picker */}
        {searchResults.length > 0 && (
          <div className="mt-4 pt-4 border-t border-slate-100 dark:border-white/[0.06] flex flex-col gap-2">
            <div className="flex items-center justify-between">
              <span className="text-xs font-semibold uppercase tracking-wide text-slate-500 dark:text-slate-400">
                {tr('Matching Cities & Places', 'Znalezione miejsca')} ({searchResults.length})
              </span>
              <button
                type="button"
                onClick={() => {
                  setSearchResults([]);
                  setSearchMessage(null);
                }}
                className="text-xs font-medium text-slate-400 hover:text-slate-700 dark:hover:text-slate-200 cursor-pointer"
              >
                {tr('Clear results', 'Wyczyść')}
              </button>
            </div>
            <div className="grid grid-cols-1 md:grid-cols-2 gap-2.5">
              {searchResults.map((place, idx) => {
                const alreadySaved = isPlaceAlreadySaved(place);
                return (
                  <div
                    key={`${place.name}-${place.lat.toFixed(3)}-${place.lng.toFixed(3)}-${idx}`}
                    className="rounded-[18px] px-4 py-3 bg-slate-50 dark:bg-white/[0.04] border border-slate-200/70 dark:border-white/[0.06] flex items-center justify-between gap-3"
                  >
                    <div className="min-w-0">
                      <div className="flex items-center gap-2">
                        <MapPin className="w-3.5 h-3.5 text-blue-600 dark:text-sky-400 shrink-0" />
                        <span className="text-sm font-semibold text-slate-900 dark:text-white truncate">
                          {place.name}
                        </span>
                        {place.placeType && (
                          <span className="text-[11px] font-medium text-slate-500 dark:text-slate-400 shrink-0">
                            · {translatePlaceType(place.placeType)}
                          </span>
                        )}
                      </div>
                      <div className="text-xs text-slate-500 dark:text-slate-400 truncate mt-0.5 tabular-nums">
                        {[place.region, place.country].filter(Boolean).join(', ') || tr('Coordinates', 'Współrzędne')} ·{' '}
                        {place.lat.toFixed(2)}°, {place.lng.toFixed(2)}°
                      </div>
                    </div>

                    <div className="flex items-center gap-1.5 shrink-0">
                      {alreadySaved ? (
                        <span className="min-h-[36px] px-3 rounded-[12px] bg-blue-50 dark:bg-blue-500/15 text-blue-700 dark:text-sky-300 text-xs font-semibold inline-flex items-center gap-1">
                          <Check className="w-3.5 h-3.5" />
                          {tr('Saved', 'Zapisano')}
                        </span>
                      ) : (
                        <>
                          <button
                            type="button"
                            onClick={() => handleSavePlace(place, false)}
                            className="min-h-[36px] px-3 rounded-[12px] bg-slate-200/80 dark:bg-white/[0.09] hover:bg-slate-300 dark:hover:bg-white/[0.15] text-slate-800 dark:text-white text-xs font-semibold inline-flex items-center gap-1 transition-colors whitespace-nowrap cursor-pointer"
                          >
                            <Plus className="w-3.5 h-3.5" />
                            {tr('Save', 'Zapisz')}
                          </button>
                          <button
                            type="button"
                            onClick={() => handleSavePlace(place, true)}
                            className="min-h-[36px] px-3 rounded-[12px] bg-blue-600 hover:bg-blue-500 text-white text-xs font-semibold transition-colors whitespace-nowrap cursor-pointer"
                          >
                            {tr('Save & View', 'Zapisz i pokaż')}
                          </button>
                        </>
                      )}
                    </div>
                  </div>
                );
              })}
            </div>
          </div>
        )}

        {searchMessage && (
          <p className="mt-3 text-xs text-amber-600 dark:text-amber-400">{searchMessage}</p>
        )}

        {/* One-Tap Preset Cities */}
        <div className="mt-4 pt-4 border-t border-slate-100 dark:border-white/[0.06] flex flex-wrap items-center gap-2">
          <span className="text-xs font-medium text-slate-500 dark:text-slate-400 mr-1">
            {tr('Quick save:', 'Szybki zapis:')}
          </span>
          {QUICK_ADD_PRESETS.map((preset) => {
            const alreadyAdded = cities.some(
              (c) => !c.isCurrentLocation && c.name.toLowerCase() === preset.name.toLowerCase()
            );
            return (
              <button
                key={preset.name}
                type="button"
                onClick={() => handleQuickPreset(preset)}
                className={`min-h-[40px] px-3.5 py-1.5 rounded-[14px] text-xs font-medium inline-flex items-center gap-1.5 transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                  alreadyAdded
                    ? 'bg-blue-50 dark:bg-blue-500/15 text-blue-700 dark:text-sky-300'
                    : 'bg-slate-100 dark:bg-white/[0.06] text-slate-700 dark:text-slate-200 hover:bg-slate-200 dark:hover:bg-white/[0.11]'
                }`}
              >
                {alreadyAdded ? <Check className="w-3.5 h-3.5" /> : <Plus className="w-3.5 h-3.5" />}
                <span>{preset.name}</span>
              </button>
            );
          })}
        </div>
      </section>

      {/* Oversized One UI Saved Location Cards Grid */}
      <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-4">
        {cities.map((city, idx) => {
          const isSelected = city.id === selectedCityId;
          const isInAndroidAuto = idx < 6;
          const isLive = hasLiveData(city);
          return (
            <div
              key={city.id}
              className={`rounded-[26px] p-5 border transition-all duration-150 flex flex-col justify-between gap-4 ${
                isSelected
                  ? 'bg-blue-600 text-white border-blue-500 shadow-sm'
                  : 'bg-white dark:bg-[#151A23] text-slate-900 dark:text-white border-slate-200/80 dark:border-white/[0.06] hover:border-blue-400/60 dark:hover:border-sky-400/40'
              }`}
            >
              <div className="flex items-start justify-between gap-3">
                <button
                  type="button"
                  onClick={() => onSelectCity(city.id)}
                  className="flex-1 min-w-0 text-left focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-400 rounded-xl cursor-pointer"
                >
                  <div className="flex items-center gap-1.5">
                    {city.isCurrentLocation ? (
                      <LocateFixed
                        className={`w-4 h-4 shrink-0 ${
                          isSelected ? 'text-sky-200' : 'text-blue-600 dark:text-sky-400'
                        }`}
                      />
                    ) : (
                      <MapPin
                        className={`w-4 h-4 shrink-0 ${
                          isSelected ? 'text-sky-200' : 'text-blue-600 dark:text-sky-400'
                        }`}
                      />
                    )}
                    <h3 className="font-display text-xl font-semibold truncate">{city.name}</h3>
                  </div>
                  <p
                    className={`mt-0.5 text-xs truncate ${
                      isSelected ? 'text-blue-100' : 'text-slate-500 dark:text-slate-400'
                    }`}
                  >
                    {city.isCurrentLocation ? `${tr('Current GPS Location', 'Bieżąca lokalizacja GPS')} · ` : ''}
                    {city.region} · {city.routeCorridor}
                  </p>
                </button>

                <div className="flex items-center gap-2 shrink-0">
                  {isLive && <WeatherIcon condition={city.current.condition} size={42} />}
                  <span className="font-display text-3xl font-semibold tabular-nums">
                    {isLive ? formatTemp(city.current.tempC, units) : '—'}
                  </span>
                </div>
              </div>

              <button
                type="button"
                onClick={() => onSelectCity(city.id)}
                className="text-left focus-visible:outline-2 focus-visible:outline-blue-400 rounded-xl cursor-pointer"
              >
                <div
                  className={`text-sm font-semibold ${
                    isSelected ? 'text-white' : 'text-slate-800 dark:text-slate-100'
                  }`}
                >
                  {isLive
                    ? translateRainHeadline(city.current.rainSummaryHeadline)
                    : tr('Forecast loads when you open this place', 'Prognoza wczyta się po otwarciu miejsca')}
                </div>
                {isLive && (
                  <div
                    className={`mt-1 flex flex-wrap items-center gap-2 text-xs tabular-nums ${
                      isSelected ? 'text-blue-100' : 'text-slate-500 dark:text-slate-400'
                    }`}
                  >
                    <span>{formatRainRate(city.current.rainRateMmH, units)}</span>
                    <span aria-hidden="true">·</span>
                    <span>{tr('Road', 'Droga')} {translateRoadCondition(city.current.roadCondition)}</span>
                    <span aria-hidden="true">·</span>
                    <span>
                      {tr('H', 'Maks.')} {formatTemp(city.current.highC, units)} / {tr('L', 'Min.')} {formatTemp(city.current.lowC, units)}
                    </span>
                  </div>
                )}
              </button>

              <div
                className={`pt-3 border-t flex items-center justify-between gap-2 ${
                  isSelected ? 'border-white/15' : 'border-slate-100 dark:border-white/[0.06]'
                }`}
              >
                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    onClick={() => onSelectCity(city.id)}
                    className={`min-h-[40px] px-3.5 py-1.5 rounded-[12px] text-xs font-semibold transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                      isSelected
                        ? 'bg-white/18 text-white'
                        : 'bg-slate-100 dark:bg-white/[0.07] text-slate-800 dark:text-slate-100 hover:bg-blue-50 dark:hover:bg-blue-500/20'
                    }`}
                  >
                    {isSelected ? tr('Active', 'Aktywne') : tr('Select', 'Wybierz')}
                  </button>

                  {isInAndroidAuto && (
                    <span
                      className={`inline-flex items-center gap-1 text-[11px] font-medium ${
                        isSelected ? 'text-sky-100' : 'text-slate-500 dark:text-slate-400'
                      }`}
                      title={tr("Appears in Android Auto's car list", 'Widoczne na liście w Android Auto')}
                    >
                      <Car className="w-3.5 h-3.5" />
                      AA #{idx + 1}
                    </span>
                  )}
                </div>

                <div className="flex items-center gap-1">
                  {!city.isCurrentLocation && idx > (currentGpsCity ? 1 : 0) && (
                    <button
                      type="button"
                      onClick={() => onPinCityToTop(city.id)}
                      aria-label={tr(`Move ${city.name} to top for Android Auto`, `Przenieś ${city.name} na górę w Android Auto`)}
                      title={tr('Pin near top for Android Auto', 'Przypnij na górę listy Android Auto')}
                      className={`min-h-[40px] min-w-[40px] rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${
                        isSelected
                          ? 'text-blue-100 hover:bg-white/15 hover:text-white'
                          : 'text-slate-400 hover:bg-blue-50 dark:hover:bg-blue-500/15 hover:text-blue-600 dark:hover:text-sky-400'
                      }`}
                    >
                      <ArrowUpToLine className="w-4 h-4" />
                    </button>
                  )}

                  {cities.length > 1 && (
                    <button
                      type="button"
                      onClick={() => onRemoveCity(city.id)}
                      aria-label={tr(`Remove ${city.name}`, `Usuń ${city.name}`)}
                      className={`min-h-[40px] min-w-[40px] rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${
                        isSelected
                          ? 'text-blue-100 hover:bg-white/15 hover:text-white'
                          : 'text-slate-400 hover:bg-red-50 dark:hover:bg-red-500/15 hover:text-red-500'
                      }`}
                    >
                      <Trash2 className="w-4 h-4" />
                    </button>
                  )}
                </div>
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
}
