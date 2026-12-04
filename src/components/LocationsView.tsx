import { useState } from 'react';
import { Plus, Trash2, Check, MapPin, Search, Loader2 } from 'lucide-react';
import type { UnitSystem, WeatherCityData, WeatherProvider } from '../types/weather';
import {
  QUICK_ADD_PRESETS,
  createCustomCityData,
  formatRainRate,
  formatTemp,
} from '../data/weatherData';
import { geocodeCity } from '../services/weatherApi';
import { WeatherIcon } from './WeatherIcon';

interface LocationsViewProps {
  cities: WeatherCityData[];
  selectedCityId: string;
  units: UnitSystem;
  provider: WeatherProvider;
  onSelectCity: (cityId: string) => void;
  onAddCity: (city: WeatherCityData) => void;
  onRemoveCity: (cityId: string) => void;
}

export function LocationsView({
  cities,
  selectedCityId,
  units,
  provider,
  onSelectCity,
  onAddCity,
  onRemoveCity,
}: LocationsViewProps) {
  const [query, setQuery] = useState('');
  const [isSearching, setIsSearching] = useState(false);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = query.trim();
    if (!trimmed || isSearching) return;

    const existing = cities.find((c) => c.name.toLowerCase() === trimmed.toLowerCase());
    if (existing) {
      onSelectCity(existing.id);
      setQuery('');
      return;
    }

    setIsSearching(true);
    try {
      const geo = await geocodeCity(trimmed, provider);
      const newCity = geo
        ? createCustomCityData(geo.name, geo.region, geo.country, { lat: geo.lat, lng: geo.lng })
        : createCustomCityData(trimmed);
      onAddCity(newCity);
      setQuery('');
    } finally {
      setIsSearching(false);
    }
  };

  const handleQuickPreset = (preset: {
    name: string;
    region: string;
    country: string;
    lat: number;
    lng: number;
  }) => {
    const existing = cities.find((c) => c.name.toLowerCase() === preset.name.toLowerCase());
    if (existing) {
      onSelectCity(existing.id);
      return;
    }
    const newCity = createCustomCityData(preset.name, preset.region, preset.country, {
      lat: preset.lat,
      lng: preset.lng,
    });
    onAddCity(newCity);
  };

  return (
    <div className="flex flex-col gap-5">
      {/* Top Search & Quick Route Add Card */}
      <section
        aria-label="Add Driving Location"
        className="bg-white dark:bg-[#151A23] rounded-[28px] p-6 border border-slate-200/80 dark:border-white/[0.06]"
      >
        <div className="flex flex-col md:flex-row md:items-center justify-between gap-4">
          <div>
            <h2 className="font-display text-2xl font-semibold text-slate-900 dark:text-white">
              Saved Routes &amp; Cities
            </h2>
            <p className="mt-0.5 text-sm text-slate-500 dark:text-slate-400">
              Switch cities to preview different live rain radar &amp; nowcast scenarios
            </p>
          </div>

          <form onSubmit={handleSubmit} className="flex items-center gap-2.5 w-full md:w-auto">
            <div className="relative flex-1 md:w-72">
              <Search className="w-4 h-4 text-slate-400 absolute left-4 top-1/2 -translate-y-1/2 pointer-events-none" />
              <input
                type="text"
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Add city (e.g. Portland, Zurich)"
                aria-label="Add a city"
                className="w-full min-h-[48px] pl-11 pr-4 rounded-[18px] bg-slate-100 dark:bg-white/[0.06] text-sm text-slate-900 dark:text-white placeholder:text-slate-400 dark:placeholder:text-slate-500 focus:outline-none focus:ring-2 focus:ring-blue-500"
              />
            </div>
            <button
              type="submit"
              disabled={!query.trim() || isSearching}
              className="min-h-[48px] px-5 py-2.5 rounded-[18px] bg-blue-600 hover:bg-blue-500 disabled:opacity-45 text-white text-sm font-semibold inline-flex items-center gap-1.5 transition-colors whitespace-nowrap shrink-0 cursor-pointer disabled:cursor-not-allowed"
            >
              {isSearching ? <Loader2 className="w-4 h-4 animate-spin" /> : <Plus className="w-4 h-4" />}
              <span>{isSearching ? 'Finding' : 'Add'}</span>
            </button>
          </form>
        </div>

        {/* One-Tap Preset Cities (Interactive Filter/Add Buttons) */}
        <div className="mt-4 pt-4 border-t border-slate-100 dark:border-white/[0.06] flex flex-wrap items-center gap-2">
          <span className="text-xs font-medium text-slate-500 dark:text-slate-400 mr-1">
            Quick add:
          </span>
          {QUICK_ADD_PRESETS.map((preset) => {
            const alreadyAdded = cities.some(
              (c) => c.name.toLowerCase() === preset.name.toLowerCase()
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

      {/* Oversized One UI Location Cards Grid */}
      <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-4">
        {cities.map((city) => {
          const isSelected = city.id === selectedCityId;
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
                  className="flex-1 text-left focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-400 rounded-xl cursor-pointer"
                >
                  <div className="flex items-center gap-1.5">
                    <MapPin
                      className={`w-4 h-4 shrink-0 ${
                        isSelected ? 'text-sky-200' : 'text-blue-600 dark:text-sky-400'
                      }`}
                    />
                    <h3 className="font-display text-xl font-semibold truncate">{city.name}</h3>
                  </div>
                  <p
                    className={`mt-0.5 text-xs truncate ${
                      isSelected ? 'text-blue-100' : 'text-slate-500 dark:text-slate-400'
                    }`}
                  >
                    {city.region} · {city.routeCorridor}
                  </p>
                </button>

                <div className="flex items-center gap-2 shrink-0">
                  <WeatherIcon condition={city.current.condition} size={42} />
                  <span className="font-display text-3xl font-semibold tabular-nums">
                    {formatTemp(city.current.tempC, units)}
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
                  {city.current.rainSummaryHeadline}
                </div>
                <div
                  className={`mt-1 flex flex-wrap items-center gap-2 text-xs tabular-nums ${
                    isSelected ? 'text-blue-100' : 'text-slate-500 dark:text-slate-400'
                  }`}
                >
                  <span>{formatRainRate(city.current.rainRateMmH, units)}</span>
                  <span aria-hidden="true">·</span>
                  <span>Road {city.current.roadCondition}</span>
                  <span aria-hidden="true">·</span>
                  <span>
                    H {formatTemp(city.current.highC, units)} / L {formatTemp(city.current.lowC, units)}
                  </span>
                </div>
              </button>

              <div
                className={`pt-3 border-t flex items-center justify-between gap-2 ${
                  isSelected ? 'border-white/15' : 'border-slate-100 dark:border-white/[0.06]'
                }`}
              >
                <button
                  type="button"
                  onClick={() => onSelectCity(city.id)}
                  className={`min-h-[40px] px-3.5 py-1.5 rounded-[12px] text-xs font-semibold transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                    isSelected
                      ? 'bg-white/18 text-white'
                      : 'bg-slate-100 dark:bg-white/[0.07] text-slate-800 dark:text-slate-100 hover:bg-blue-50 dark:hover:bg-blue-500/20'
                  }`}
                >
                  {isSelected ? 'Active Route' : 'Select Route'}
                </button>

                {cities.length > 1 && (
                  <button
                    type="button"
                    onClick={() => onRemoveCity(city.id)}
                    aria-label={`Remove ${city.name}`}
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
          );
        })}
      </div>
    </div>
  );
}
