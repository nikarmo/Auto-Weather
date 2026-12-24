import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  Volume2,
  VolumeX,
  Loader2,
  Sun,
  Moon,
  MapPin,
  LocateFixed,
  RefreshCw,
  AlertCircle,
  X,
} from 'lucide-react';
import type {
  AutoView,
  ImgwRadarManifest,
  ProviderAvailability,
  RainViewerManifest,
  UnitSystem,
  WeatherCityData,
  WeatherProvider,
} from './types/weather';
import {
  INITIAL_CITIES,
  createCustomCityData,
  formatRainRate,
  formatTemp,
} from './data/weatherData';
import {
  WeatherProviderError,
  fetchImgwRadarManifest,
  fetchLiveWeatherForCity,
  fetchProviderAvailability,
  fetchRainViewerManifest,
  reverseGeocodeCoords,
} from './services/weatherApi';
import { AutoRail } from './components/AutoRail';
import { DashboardView } from './components/DashboardView';
import { RainRadarCanvas } from './components/RainRadarCanvas';
import { ForecastView } from './components/ForecastView';
import { LocationsView } from './components/LocationsView';
import { AndroidAutoPreviewView } from './components/AndroidAutoPreviewView';
import { PWAInstallButton } from './components/PWAInstallButton';
import { OfflineIndicator } from './components/OfflineIndicator';
import {
  cleanRegionName,
  getApiLang,
  getLocaleTag,
  tr,
  translateCondition,
  translateRainHeadline,
  translateRoadCondition,
} from './i18n/translations';
import { updateDynamicWeatherFavicon } from './utils/dynamicFavicon';
import { hasLiveData } from './utils/liveData';
import { mergeGpsCity, resolveGpsIntervalMin } from './utils/gpsRefresh';
import { NoLiveDataPanel } from './components/NoLiveDataPanel';

const STORAGE_KEYS = {
  CITIES: 'oneui_auto_weather_cities_v2',
  SELECTED: 'oneui_auto_weather_selected_v1',
  THEME: 'oneui_auto_weather_theme_v1',
  UNITS: 'oneui_auto_weather_units_v1',
  PROVIDER: 'oneui_auto_weather_provider_v1',
  FORCE_GPS_ON_START: 'oneui_auto_weather_gps_on_start_v1',
  GPS_REFRESH_INTERVAL: 'oneui_auto_weather_gps_interval_min_v2',
  GPS_REFRESH_INTERVAL_V1: 'oneui_auto_weather_gps_interval_min_v1',
  WIDGET_OPACITY: 'oneui_auto_weather_widget_opacity_v1',
  MORNING_FROST_ENABLED: 'oneui_auto_weather_morning_frost_enabled_v1',
  MORNING_FROST_HOUR: 'oneui_auto_weather_morning_frost_hour_v1',
};

const WIDGET_OPACITY_OPTIONS = [100, 85, 65, 45, 25] as const;
const FROST_HOUR_OPTIONS = [5, 6, 7, 8] as const;

function loadInitialCities(): WeatherCityData[] {
  try {
    const raw = localStorage.getItem(STORAGE_KEYS.CITIES);
    if (!raw) return INITIAL_CITIES;
    const parsed = JSON.parse(raw) as WeatherCityData[];
    if (!Array.isArray(parsed) || parsed.length === 0) return INITIAL_CITIES;
    const valid = parsed
      .filter((c) => c && typeof c.id === 'string' && c.current && typeof c.current.tempC === 'number')
      .map((c) => ({
        ...c,
        current: {
          ...c.current,
          pressureHpa: typeof c.current.pressureHpa === 'number' ? c.current.pressureHpa : 1013,
          pressureTrend: c.current.pressureTrend ?? 'Steady',
          sunriseTime: c.current.sunriseTime ?? '',
          sunsetTime: c.current.sunsetTime ?? '',
          isDay: c.current.isDay ?? true,
        },
      }));
    return valid.length > 0 ? valid : INITIAL_CITIES;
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
  const [provider, setProvider] = useState<WeatherProvider>(() => {
    try {
      const saved = localStorage.getItem(STORAGE_KEYS.PROVIDER);
      if (saved === 'openweathermap' || saved === 'google-weather') return saved;
      return 'open-meteo';
    } catch {
      return 'open-meteo';
    }
  });
  const [availability, setAvailability] = useState<ProviderAvailability>({
    openMeteoConfigured: true,
    rainViewerConfigured: true,
    openWeatherConfigured: false,
    googleWeatherConfigured: false,
    hasBackendProxy: false,
  });
  const [rainViewerManifest, setRainViewerManifest] = useState<RainViewerManifest | null>(null);
  const [imgwManifest, setImgwManifest] = useState<ImgwRadarManifest | null>(null);
  const [isRefreshing, setIsRefreshing] = useState<boolean>(false);
  const [isLocating, setIsLocating] = useState<boolean>(false);
  const [forceGpsOnStart, setForceGpsOnStart] = useState<boolean>(() => {
    try {
      const saved = localStorage.getItem(STORAGE_KEYS.FORCE_GPS_ON_START);
      return saved === null ? true : saved === 'true';
    } catch {
      return true;
    }
  });
  const [gpsRefreshIntervalMin, setGpsRefreshIntervalMin] = useState<number>(() => {
    try {
      return resolveGpsIntervalMin(
        localStorage.getItem(STORAGE_KEYS.GPS_REFRESH_INTERVAL),
        localStorage.getItem(STORAGE_KEYS.GPS_REFRESH_INTERVAL_V1)
      );
    } catch {
      return 10;
    }
  });
  const [widgetOpacityPercent, setWidgetOpacityPercent] = useState<number>(() => {
    try {
      const raw = Number(localStorage.getItem(STORAGE_KEYS.WIDGET_OPACITY));
      return (WIDGET_OPACITY_OPTIONS as readonly number[]).includes(raw) ? raw : 100;
    } catch {
      return 100;
    }
  });
  const [morningFrostEnabled, setMorningFrostEnabled] = useState<boolean>(() => {
    try {
      return localStorage.getItem(STORAGE_KEYS.MORNING_FROST_ENABLED) === 'true';
    } catch {
      return false;
    }
  });
  const [morningFrostHour, setMorningFrostHour] = useState<number>(() => {
    try {
      const raw = Number(localStorage.getItem(STORAGE_KEYS.MORNING_FROST_HOUR));
      return (FROST_HOUR_OPTIONS as readonly number[]).includes(raw) ? raw : 6;
    } catch {
      return 6;
    }
  });
  const [providerNotice, setProviderNotice] = useState<string | null>(null);
  const [isGeneratingVoice, setIsGeneratingVoice] = useState<boolean>(false);
  const [isSpeaking, setIsSpeaking] = useState<boolean>(false);
  const [voiceBannerText, setVoiceBannerText] = useState<string | null>(null);
  const voiceAudioRef = useRef<HTMLAudioElement | null>(null);
  const voiceAbortRef = useRef<AbortController | null>(null);

  const activeCity = useMemo(
    () => cities.find((c) => c.id === selectedCityId) ?? cities[0],
    [cities, selectedCityId]
  );

  const activeCityIsLive = hasLiveData(activeCity);

  // Track the latest city snapshot for async refresh without stale closures
  const citiesRef = useRef<WeatherCityData[]>(cities);
  citiesRef.current = cities;

  // Check backend provider capabilities + fetch live RainViewer radar manifest on mount
  useEffect(() => {
    let active = true;
    fetchProviderAvailability().then((status) => {
      if (active) setAvailability(status);
    });
    fetchRainViewerManifest().then((manifest) => {
      if (active && manifest) setRainViewerManifest(manifest);
    });
    fetchImgwRadarManifest().then((manifest) => {
      if (active && manifest) setImgwManifest(manifest);
    });
    return () => {
      active = false;
    };
  }, []);

  const refreshCityWeather = useCallback(
    async (cityId: string, targetProvider: WeatherProvider): Promise<WeatherCityData | null> => {
      const target = citiesRef.current.find((c) => c.id === cityId);
      if (!target) return null;

      setIsRefreshing(true);
      setProviderNotice(null);
      try {
        const result = await fetchLiveWeatherForCity(target, targetProvider);
        setCities((prev) => {
          const next = prev.map((c) => (c.id === cityId ? result.city : c));
          citiesRef.current = next;
          return next;
        });
        if (targetProvider === 'open-meteo' || targetProvider === 'google-weather') {
          fetchRainViewerManifest().then((manifest) => {
            if (manifest) setRainViewerManifest(manifest);
          });
        } else if (targetProvider === 'imgw') {
          fetchImgwRadarManifest().then((manifest) => {
            if (manifest) setImgwManifest(manifest);
          });
        }
        return result.city;
      } catch (err) {
        if (err instanceof WeatherProviderError && err.code === 'OPENWEATHER_API_KEY_MISSING') {
          setProviderNotice(
            tr(
              'OpenWeatherMap requires OPENWEATHER_API_KEY in Settings → Secrets. Switch to Open-Meteo + RainViewer for instant key-free live weather.',
              'OpenWeatherMap wymaga klucza OPENWEATHER_API_KEY w ustawieniach. Przełącz na Open-Meteo + RainViewer, aby korzystać bez klucza.'
            )
          );
        } else if (err instanceof WeatherProviderError && err.code === 'GOOGLE_WEATHER_API_KEY_MISSING') {
          setProviderNotice(
            tr(
              'Google Maps Weather requires GOOGLE_MAPS_API_KEY in Settings → Secrets. Switch to Open-Meteo for instant key-free live weather.',
              'Google Maps Weather wymaga klucza GOOGLE_MAPS_API_KEY w ustawieniach. Przełącz na Open-Meteo, aby korzystać bez klucza.'
            )
          );
        } else if (err instanceof WeatherProviderError) {
          setProviderNotice(err.message);
        } else {
          setProviderNotice(
            hasLiveData(target)
              ? tr(
                  'Unable to reach live weather provider. Showing cached forecast.',
                  'Brak połączenia z dostawcą pogody. Wyświetlanie zapisanej prognozy.'
                )
              : tr(
                  'Unable to reach live weather provider.',
                  'Brak połączenia z dostawcą pogody.'
                )
          );
        }
        return null;
      } finally {
        setIsRefreshing(false);
      }
    },
    []
  );

  // Auto-refresh live weather whenever active city or chosen API provider changes
  useEffect(() => {
    void refreshCityWeather(selectedCityId, provider);
  }, [selectedCityId, provider, refreshCityWeather]);

  // Sync Tailwind v4 .dark class, document language/title, and browser theme-color meta tag
  useEffect(() => {
    document.documentElement.lang = getApiLang();
    document.title = tr(
      'Auto Weather — Rain Forecast & Radar',
      'Auto Weather — Prognoza opadów i radar'
    );
  }, []);

  // Update browser tab icon to reflect the active city's live weather condition & day/night
  useEffect(() => {
    if (!activeCityIsLive) return;
    updateDynamicWeatherFavicon(activeCity.current.condition, activeCity.current.isDay ?? true);
  }, [activeCityIsLive, activeCity.current.condition, activeCity.current.isDay]);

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

  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEYS.PROVIDER, provider);
    } catch {
      // ignore storage errors
    }
  }, [provider]);

  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEYS.FORCE_GPS_ON_START, String(forceGpsOnStart));
    } catch {
      // ignore storage errors
    }
  }, [forceGpsOnStart]);

  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEYS.GPS_REFRESH_INTERVAL, String(gpsRefreshIntervalMin));
    } catch {
      // ignore storage errors
    }
  }, [gpsRefreshIntervalMin]);

  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEYS.WIDGET_OPACITY, String(widgetOpacityPercent));
    } catch {
      // ignore storage errors
    }
  }, [widgetOpacityPercent]);

  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEYS.MORNING_FROST_ENABLED, String(morningFrostEnabled));
    } catch {
      // ignore storage errors
    }
  }, [morningFrostEnabled]);

  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEYS.MORNING_FROST_HOUR, String(morningFrostHour));
    } catch {
      // ignore storage errors
    }
  }, [morningFrostHour]);

  const stopVoice = useCallback(() => {
    if (voiceAbortRef.current) {
      voiceAbortRef.current.abort();
      voiceAbortRef.current = null;
    }
    if (voiceAudioRef.current) {
      voiceAudioRef.current.pause();
      voiceAudioRef.current.src = '';
      voiceAudioRef.current = null;
    }
    if (typeof window !== 'undefined' && 'speechSynthesis' in window) {
      window.speechSynthesis.cancel();
    }
    setIsGeneratingVoice(false);
    setIsSpeaking(false);
    setVoiceBannerText(null);
  }, []);

  // Cancel active Gemini briefing or speech synthesis cleanly on unmount
  useEffect(() => {
    return () => {
      stopVoice();
    };
  }, [stopVoice]);

  const refreshLocationForVoiceRef = useRef<() => Promise<WeatherCityData | null>>(
    async () => activeCity
  );

  const handleToggleVoice = useCallback(async () => {
    if (isSpeaking || isGeneratingVoice) {
      stopVoice();
      return;
    }

    const controller = new AbortController();
    voiceAbortRef.current = controller;
    setIsGeneratingVoice(true);
    setProviderNotice(null);
    setVoiceBannerText(
      tr(
        'Updating location & forecast…',
        'Aktualizowanie lokalizacji i prognozy…'
      )
    );

    try {
      const freshCity = (await refreshLocationForVoiceRef.current()) ?? activeCity;
      if (controller.signal.aborted) return;

      if (!hasLiveData(freshCity)) {
        setIsGeneratingVoice(false);
        setVoiceBannerText(null);
        setProviderNotice(
          tr(
            'No live forecast to read out yet. Check your connection and try again.',
            'Brak aktualnej prognozy do odczytania. Sprawdź połączenie i spróbuj ponownie.'
          )
        );
        return;
      }

      setVoiceBannerText(
        tr(
          `Preparing Gemini forecast briefing for ${freshCity.name}…`,
          `Przygotowywanie komunikatu Gemini dla: ${freshCity.name}…`
        )
      );

      const response = await fetch('/api/gemini/briefing', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        signal: controller.signal,
        body: JSON.stringify({
          cityName: freshCity.name,
          tempC: freshCity.current.tempC,
          feelsLikeC: freshCity.current.feelsLikeC,
          highC: freshCity.current.highC,
          lowC: freshCity.current.lowC,
          condition: freshCity.current.condition,
          conditionLabel: translateCondition(
            freshCity.current.condition,
            freshCity.current.conditionLabel
          ),
          rainRateMmH: freshCity.current.rainRateMmH,
          rainSummaryHeadline: translateRainHeadline(freshCity.current.rainSummaryHeadline),
          rainSummarySubtext: freshCity.current.rainSummarySubtext,
          roadCondition: translateRoadCondition(freshCity.current.roadCondition),
          wiperRecommendation: freshCity.current.wiperRecommendation,
          drivingAdvisory: freshCity.current.drivingAdvisory,
          visibilityKm: freshCity.current.visibilityKm,
          windKmh: freshCity.current.windKmh,
          windGustKmh: freshCity.current.windGustKmh,
          nowcast60m: freshCity.nowcast60m,
          nextHours: freshCity.hourly.slice(0, 6),
          imgwWarnings: freshCity.imgwWarnings || [],
          units,
          lang: getApiLang(),
        }),
      });

      const data = (await response.json().catch(() => null)) as
        | {
            script?: string;
            audioBase64?: string | null;
            mimeType?: string | null;
            error?: string;
            message?: string;
            retryAfterSec?: number;
          }
        | null;

      if (controller.signal.aborted) return;

      if (!response.ok || !data?.script) {
        const waitMin = Math.max(1, Math.ceil((data?.retryAfterSec ?? 60) / 60));
        const errorMessage =
          data?.error === 'BRIEFING_RATE_LIMIT'
            ? tr(
                `Too many voice briefings. Try again in ${waitMin} min.`,
                `Zbyt wiele komunikatów głosowych. Spróbuj ponownie za ${waitMin} min.`
              )
            : data?.error === 'BRIEFING_DAILY_LIMIT'
            ? tr(
                'The daily limit of voice briefings has been reached. Try again tomorrow.',
                'Wykorzystano dzienny limit komunikatów głosowych. Spróbuj ponownie jutro.'
              )
            : data?.error === 'GEMINI_API_KEY_MISSING'
            ? tr(
                'Gemini voice briefing requires GEMINI_API_KEY in Settings → Secrets.',
                'Komunikat głosowy Gemini wymaga klucza GEMINI_API_KEY w ustawieniach (Settings → Secrets).'
              )
            : data?.message ||
              tr(
                'Unable to generate Gemini voice briefing right now.',
                'Nie udało się wygenerować komunikatu głosowego Gemini.'
              );
        setIsGeneratingVoice(false);
        setVoiceBannerText(null);
        setProviderNotice(errorMessage);
        return;
      }

      setIsGeneratingVoice(false);
      setVoiceBannerText(data.script);
      setIsSpeaking(true);

      if (data.audioBase64) {
        const audio = new Audio(
          `data:${data.mimeType || 'audio/wav'};base64,${data.audioBase64}`
        );
        voiceAudioRef.current = audio;
        audio.onended = () => {
          voiceAudioRef.current = null;
          setIsSpeaking(false);
          setVoiceBannerText(null);
        };
        audio.onerror = () => {
          voiceAudioRef.current = null;
          setIsSpeaking(false);
        };
        try {
          await audio.play();
          return;
        } catch {
          voiceAudioRef.current = null;
          // Fall through to browser speechSynthesis with the Gemini-authored script
        }
      }

      if (typeof window !== 'undefined' && 'speechSynthesis' in window) {
        window.speechSynthesis.cancel();
        const utterance = new SpeechSynthesisUtterance(data.script);
        utterance.lang = getLocaleTag();
        utterance.rate = 1.0;
        utterance.onend = () => {
          setIsSpeaking(false);
          setVoiceBannerText(null);
        };
        utterance.onerror = () => {
          setIsSpeaking(false);
        };
        window.speechSynthesis.speak(utterance);
      } else {
        setIsSpeaking(false);
      }
    } catch (err) {
      if ((err as { name?: string })?.name === 'AbortError') return;
      setIsGeneratingVoice(false);
      setIsSpeaking(false);
      setVoiceBannerText(null);
      setProviderNotice(
        tr(
          'Could not reach the Gemini briefing service. Please try again.',
          'Brak połączenia z usługą komunikatów Gemini. Spróbuj ponownie.'
        )
      );
    } finally {
      if (voiceAbortRef.current === controller) {
        voiceAbortRef.current = null;
      }
    }
  }, [activeCity, isGeneratingVoice, isSpeaking, stopVoice, units]);

  const handleSelectCity = (cityId: string) => {
    stopVoice();
    setSelectedCityId(cityId);
    if (activeView === 'locations') {
      setActiveView('dashboard');
    }
  };

  const handleAddCity = (
    newCity: WeatherCityData,
    options?: { selectImmediately?: boolean }
  ) => {
    const selectNow = options?.selectImmediately ?? true;
    const existing = citiesRef.current.find(
      (c) =>
        !c.isCurrentLocation &&
        c.name.toLowerCase() === newCity.name.toLowerCase() &&
        Math.abs(c.coordinates.lat - newCity.coordinates.lat) < 0.08 &&
        Math.abs(c.coordinates.lng - newCity.coordinates.lng) < 0.08
    );

    if (existing) {
      if (selectNow) {
        setSelectedCityId(existing.id);
        setActiveView('dashboard');
      }
      return;
    }

    setCities((prev) => {
      const currentLoc = prev.find((c) => c.isCurrentLocation);
      const rest = prev.filter((c) => !c.isCurrentLocation);
      const next = currentLoc ? [currentLoc, newCity, ...rest] : [newCity, ...rest];
      citiesRef.current = next;
      return next;
    });

    if (selectNow) {
      setSelectedCityId(newCity.id);
      setActiveView('dashboard');
    } else {
      void refreshCityWeather(newCity.id, provider);
    }
  };

  const handlePinCityToTop = (cityId: string) => {
    setCities((prev) => {
      const target = prev.find((c) => c.id === cityId);
      if (!target || target.isCurrentLocation) return prev;
      const currentLoc = prev.find((c) => c.isCurrentLocation);
      const others = prev.filter((c) => c.id !== cityId && !c.isCurrentLocation);
      const next = currentLoc ? [currentLoc, target, ...others] : [target, ...others];
      citiesRef.current = next;
      return next;
    });
  };

  const isLocatingRef = useRef<boolean>(false);
  isLocatingRef.current = isLocating;

  const handleUseCurrentLocation = useCallback(
    async (options?: {
      stayInView?: boolean;
      silent?: boolean;
      forceFresh?: boolean;
      /** Background refresh: update the GPS place without leaving the city being viewed. */
      keepSelection?: boolean;
    }): Promise<WeatherCityData | null> => {
      if (isLocatingRef.current) return null;
      const silent = options?.silent ?? false;
      const forceFresh = options?.forceFresh ?? false;

      if (typeof navigator === 'undefined' || !('geolocation' in navigator)) {
        if (!silent) {
          setProviderNotice(
            tr(
              'Location services are not supported in this browser.',
              'Usługi lokalizacji nie są obsługiwane w tej przeglądarce.'
            )
          );
        }
        return null;
      }

      isLocatingRef.current = true;
      setIsLocating(true);
      if (!silent) {
        setProviderNotice(null);
      }

      try {
        const position = await new Promise<GeolocationPosition>((resolve, reject) => {
          navigator.geolocation.getCurrentPosition(resolve, reject, {
            enableHighAccuracy: false,
            timeout: 12000,
            maximumAge: forceFresh ? 0 : 300000,
          });
        });

        const lat = position.coords.latitude;
        const lng = position.coords.longitude;
        const resolved = await reverseGeocodeCoords(lat, lng, provider).catch(() => ({
          name: tr('Current Location', 'Bieżąca lokalizacja'),
          region: `${lat.toFixed(2)}°, ${lng.toFixed(2)}°`,
          country: '',
        }));

        const baseCity = createCustomCityData(
          resolved.name,
          cleanRegionName(resolved.region || tr('GPS Location', 'Lokalizacja GPS')),
          resolved.country || '',
          { lat, lng }
        );
        const gpsCity = mergeGpsCity(
          citiesRef.current.find((c) => c.isCurrentLocation),
          {
            ...baseCity,
            id: 'current-location',
            isCurrentLocation: true,
            routeCorridor: `GPS · ${lat.toFixed(2)}°, ${lng.toFixed(2)}°`,
          }
        );

        // Update the ref synchronously: refreshCityWeather below looks the place up through it.
        citiesRef.current = [
          gpsCity,
          ...citiesRef.current.filter((c) => c.id !== 'current-location' && !c.isCurrentLocation),
        ];
        setCities(citiesRef.current);

        if (!options?.keepSelection) {
          setSelectedCityId('current-location');
        }
        if (!options?.stayInView && activeView === 'locations') {
          setActiveView('dashboard');
        }
        const refreshed = await refreshCityWeather('current-location', provider);
        return refreshed ?? gpsCity;
      } catch (err) {
        if (!silent) {
          const geoErr = err as GeolocationPositionError | undefined;
          if (geoErr && geoErr.code === 1) {
            setProviderNotice(
              tr(
                'Location permission was blocked. Allow location access in your browser or search and save a city instead.',
                'Dostęp do lokalizacji został zablokowany. Zezwól na lokalizację w przeglądarce lub wyszukaj miasto.'
              )
            );
          } else if (geoErr && geoErr.code === 3) {
            setProviderNotice(
              tr(
                'GPS lookup timed out. Try again or pick a saved place.',
                'Przekroczono czas oczekiwania na GPS. Spróbuj ponownie lub wybierz zapisane miejsce.'
              )
            );
          } else {
            setProviderNotice(
              tr(
                'Unable to determine your current location right now.',
                'Nie można teraz ustalić Twojej bieżącej lokalizacji.'
              )
            );
          }
        }
        return null;
      } finally {
        isLocatingRef.current = false;
        setIsLocating(false);
      }
    },
    [activeView, provider, refreshCityWeather]
  );

  const refreshLocationForVoice = useCallback(async (): Promise<WeatherCityData | null> => {
    const gpsCity = await Promise.race<WeatherCityData | null>([
      handleUseCurrentLocation({ stayInView: true, silent: true, forceFresh: true }),
      new Promise<null>((resolve) => window.setTimeout(() => resolve(null), 4500)),
    ]);
    if (gpsCity) return gpsCity;

    const refreshedActive = await Promise.race<WeatherCityData | null>([
      refreshCityWeather(activeCity.id, provider),
      new Promise<null>((resolve) => window.setTimeout(() => resolve(null), 3500)),
    ]);
    return refreshedActive ?? activeCity;
  }, [activeCity, handleUseCurrentLocation, provider, refreshCityWeather]);

  refreshLocationForVoiceRef.current = refreshLocationForVoice;

  // Force GPS refresh once on app start when enabled in Settings
  const startupGpsRanRef = useRef<boolean>(false);
  useEffect(() => {
    if (startupGpsRanRef.current || !forceGpsOnStart) return;
    startupGpsRanRef.current = true;
    void handleUseCurrentLocation({ stayInView: true, silent: true, forceFresh: true });
  }, [forceGpsOnStart, handleUseCurrentLocation]);

  // Periodic GPS auto-refresh according to configured interval (default every 10 min)
  useEffect(() => {
    if (gpsRefreshIntervalMin <= 0) return;
    const timerId = window.setInterval(() => {
      void handleUseCurrentLocation({
        stayInView: true,
        silent: true,
        forceFresh: true,
        keepSelection: true,
      });
    }, gpsRefreshIntervalMin * 60_000);
    return () => window.clearInterval(timerId);
  }, [gpsRefreshIntervalMin, handleUseCurrentLocation]);

  const handleRemoveCity = (cityId: string) => {
    setCities((prev) => {
      const next = prev.filter((c) => c.id !== cityId);
      if (next.length === 0) return prev;
      citiesRef.current = next;
      if (selectedCityId === cityId) {
        setSelectedCityId(next[0].id);
      }
      return next;
    });
  };

  const viewTitle =
    activeView === 'dashboard'
      ? tr('Forecast', 'Prognoza')
      : activeView === 'radar'
      ? tr('Rain Radar', 'Radar opadów')
      : activeView === 'forecast'
      ? tr('Hourly & 7-Day', 'Godzinowa i 7 dni')
      : activeView === 'aa-preview'
      ? tr('Android Auto Preview', 'Podgląd Android Auto')
      : tr('Saved Places', 'Zapisane miejsca');

  return (
    <div className="min-h-screen lg:h-screen w-full flex flex-col lg:flex-row bg-[#F1F4F9] dark:bg-[#090C11] text-slate-900 dark:text-[#F4F7FB] overflow-x-hidden lg:overflow-hidden">
      {/* Left Vertical Android Auto Driver Rail (Desktop) & Bottom Dock (Mobile) */}
      <AutoRail
        activeView={activeView}
        activeCondition={activeCity.current.condition}
        onSelectView={setActiveView}
        isDark={isDark}
        onToggleTheme={() => setIsDark((d) => !d)}
        units={units}
        onToggleUnits={() => setUnits((u) => (u === 'metric' ? 'imperial' : 'metric'))}
        isSpeaking={isSpeaking}
        isGeneratingVoice={isGeneratingVoice}
        onToggleVoice={() => void handleToggleVoice()}
      />

      {/* Main Automotive Infotainment Canvas */}
      <div className="flex-1 flex flex-col min-w-0 lg:h-full">
        {/* Clean Header Strip */}
        <header className="shrink-0 min-h-16 py-2 px-5 sm:px-7 border-b border-slate-200/80 dark:border-white/[0.06] bg-[#F1F4F9]/90 dark:bg-[#090C11]/90 backdrop-blur-md flex flex-wrap lg:flex-nowrap items-center justify-between gap-x-3 gap-y-2">
          {/* Zone 1: Single-line App Title */}
          <div className="flex flex-1 lg:flex-none items-center gap-3 min-w-0">
            <span className="font-display text-base min-[400px]:text-lg sm:text-xl font-semibold tracking-tight text-slate-900 dark:text-white truncate sm:shrink-0">
              Auto Weather
            </span>
            <span className="hidden sm:inline xl:hidden 2xl:inline text-slate-300 dark:text-slate-700" aria-hidden="true">
              /
            </span>
            <span className="hidden sm:inline xl:hidden 2xl:inline text-sm font-medium text-slate-500 dark:text-slate-400 truncate">
              {viewTitle}
            </span>
          </div>

          {/* Zone 2: Quick City Switcher Strip (Desktop). Long city names shorten so the buttons stay visible */}
          <div className="hidden xl:flex xl:ml-auto min-w-0 items-center gap-1 p-1 rounded-[16px] bg-white dark:bg-[#151A23] border border-slate-200/80 dark:border-white/[0.06]">
            {cities.slice(0, 4).map((c) => {
              const active = c.id === activeCity.id;
              return (
                <button
                  key={c.id}
                  type="button"
                  onClick={() => handleSelectCity(c.id)}
                  title={c.name}
                  className={`min-h-[38px] min-w-0 px-3.5 py-1.5 rounded-[12px] text-xs font-semibold transition-colors whitespace-nowrap inline-flex items-center gap-1 cursor-pointer ${
                    active
                      ? 'bg-blue-600 text-white'
                      : 'text-slate-600 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white'
                  }`}
                >
                  <span className="truncate">{c.name}</span>
                  <span className="shrink-0">{hasLiveData(c) ? formatTemp(c.current.tempC, units) : '—'}</span>
                </button>
              );
            })}
          </div>

          {/* Zone 3: provider switch (its own row on phones and tablets) + quick actions */}
          {/* Switchable Weather API Toggle: Open-Meteo + RainViewer vs OpenWeatherMap */}
          <div
            role="group"
            aria-label="Weather Data Provider"
            className="order-1 grow basis-[calc(100%-52px)] sm:basis-[calc(100%-130px)] lg:order-none lg:grow-0 lg:basis-auto lg:ml-auto shrink-0 flex items-center gap-0.5 p-1 rounded-[14px] bg-white dark:bg-[#151A23] border border-slate-200/80 dark:border-white/[0.06]"
          >
            <button
              type="button"
              onClick={() => setProvider('open-meteo')}
              className={`grow lg:grow-0 min-h-[34px] px-1 min-[360px]:px-1.5 min-[400px]:px-2.5 sm:px-3 rounded-[10px] text-xs font-semibold transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                provider === 'open-meteo'
                  ? 'bg-blue-600 text-white'
                  : 'text-slate-600 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white'
              }`}
            >
              Open-Meteo
            </button>
            <button
              type="button"
              onClick={() => setProvider('openweathermap')}
              className={`grow lg:grow-0 min-h-[34px] px-1 min-[360px]:px-1.5 min-[400px]:px-2.5 sm:px-3 rounded-[10px] text-xs font-semibold transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                provider === 'openweathermap'
                  ? 'bg-blue-600 text-white'
                  : 'text-slate-600 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white'
              }`}
            >
              OpenWeather
            </button>
            <button
              type="button"
              onClick={() => setProvider('google-weather')}
              className={`grow lg:grow-0 min-h-[34px] px-1 min-[360px]:px-1.5 min-[400px]:px-2.5 sm:px-3 rounded-[10px] text-xs font-semibold transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                provider === 'google-weather'
                  ? 'bg-blue-600 text-white'
                  : 'text-slate-600 dark:text-slate-300 hover:text-slate-900 dark:hover:text-white'
              }`}
            >
              Google
            </button>
          </div>

          <div className="flex items-center gap-1.5 sm:gap-2 shrink-0">
            <button
              type="button"
              onClick={() => void handleUseCurrentLocation({ forceFresh: true })}
              disabled={isLocating}
              aria-label={tr('Check current GPS location', 'Sprawdź bieżącą lokalizację GPS')}
              title={tr('Use current GPS location', 'Użyj bieżącej lokalizacji GPS')}
              className={`min-h-[40px] min-w-[40px] rounded-[12px] border flex items-center justify-center transition-colors cursor-pointer disabled:opacity-50 ${
                activeCity.isCurrentLocation
                  ? 'bg-blue-600 border-blue-500 text-white'
                  : 'bg-white dark:bg-[#151A23] border-slate-200/80 dark:border-white/[0.06] text-slate-700 dark:text-slate-200 hover:text-blue-600 dark:hover:text-sky-400'
              }`}
            >
              <LocateFixed className={`w-4 h-4 ${isLocating ? 'animate-pulse' : ''}`} />
            </button>

            <button
              type="button"
              onClick={() => void refreshCityWeather(activeCity.id, provider)}
              disabled={isRefreshing}
              aria-label={tr('Refresh live weather', 'Odśwież pogodę')}
              title={tr('Refresh live weather', 'Odśwież pogodę')}
              className="min-h-[40px] min-w-[40px] rounded-[12px] bg-white dark:bg-[#151A23] border border-slate-200/80 dark:border-white/[0.06] text-slate-700 dark:text-slate-200 hover:text-blue-600 dark:hover:text-sky-400 flex items-center justify-center transition-colors cursor-pointer disabled:opacity-50"
            >
              <RefreshCw className={`w-4 h-4 ${isRefreshing ? 'animate-spin' : ''}`} />
            </button>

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
              onClick={() => void handleToggleVoice()}
              aria-label={
                isSpeaking || isGeneratingVoice
                  ? tr('Stop Gemini voice briefing', 'Zatrzymaj komunikat Gemini')
                  : tr('Speak forecast & rain with Gemini', 'Przeczytaj prognozę opadów z Gemini')
              }
              title={
                isSpeaking || isGeneratingVoice
                  ? tr('Stop Gemini Briefing', 'Zatrzymaj komunikat Gemini')
                  : tr('Gemini Voice Forecast & Rain', 'Komunikat głosowy Gemini')
              }
              className={`lg:hidden min-h-[40px] min-w-[40px] rounded-[12px] flex items-center justify-center transition-colors cursor-pointer ${
                isSpeaking || isGeneratingVoice
                  ? 'bg-amber-500 text-white'
                  : 'bg-white dark:bg-[#151A23] text-slate-700 dark:text-slate-200 border border-slate-200/80 dark:border-white/[0.06]'
              }`}
            >
              {isGeneratingVoice ? (
                <Loader2 className="w-4 h-4 animate-spin" />
              ) : isSpeaking ? (
                <VolumeX className="w-4 h-4" />
              ) : (
                <Volume2 className="w-4 h-4" />
              )}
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
              aria-label={tr('Toggle Day and Night mode', 'Przełącz tryb Dzień / Noc')}
              className="lg:hidden min-h-[40px] min-w-[40px] rounded-[12px] bg-white dark:bg-[#151A23] border border-slate-200/80 dark:border-white/[0.06] text-slate-700 dark:text-slate-200 flex items-center justify-center cursor-pointer"
            >
              {isDark ? <Sun className="w-4 h-4" /> : <Moon className="w-4 h-4" />}
            </button>

            <div className="hidden 2xl:flex items-center gap-2 text-xs text-slate-500 dark:text-slate-400 tabular-nums whitespace-nowrap shrink-0 mr-1">
              {activeCityIsLive && (
                <>
                  <span>{translateCondition(activeCity.current.condition, activeCity.current.conditionLabel)}</span>
                  <span aria-hidden="true">·</span>
                  <span className="font-mono text-blue-600 dark:text-sky-400">
                    {formatRainRate(activeCity.current.rainRateMmH, units)}
                  </span>
                </>
              )}
            </div>

          </div>
          <PWAInstallButton />
        </header>

        {/* Non-blocking Provider Notice Banner */}
        {providerNotice && (
          <div className="shrink-0 mx-5 sm:mx-7 mt-3 px-4 py-3 rounded-[18px] bg-amber-50 dark:bg-amber-500/12 border border-amber-200 dark:border-amber-400/25 text-amber-900 dark:text-amber-100 flex items-center justify-between gap-3">
            <div className="flex items-center gap-2.5 min-w-0 text-xs sm:text-sm">
              <AlertCircle className="w-4 h-4 text-amber-600 dark:text-amber-400 shrink-0" />
              <span className="truncate">{providerNotice}</span>
            </div>
            <div className="flex items-center gap-2 shrink-0">
              {(provider === 'openweathermap' || provider === 'google-weather') && (
                <button
                  type="button"
                  onClick={() => setProvider('open-meteo')}
                  className="min-h-[34px] px-3 rounded-[10px] bg-blue-600 hover:bg-blue-500 text-white text-xs font-semibold whitespace-nowrap cursor-pointer"
                >
                  {tr('Use Open-Meteo', 'Użyj Open-Meteo')}
                </button>
              )}
              <button
                type="button"
                onClick={() => setProviderNotice(null)}
                aria-label={tr('Dismiss notice', 'Zamknij powiadomienie')}
                className="w-8 h-8 rounded-[10px] hover:bg-black/5 dark:hover:bg-white/10 flex items-center justify-center cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
          </div>
        )}

        {/* Active Voice Briefing Banner (Non-blocking, dismissible) */}
        {voiceBannerText && (
          <div className="shrink-0 mx-5 sm:mx-7 mt-4 px-5 py-3.5 rounded-[20px] bg-blue-600 text-white flex items-center justify-between gap-4">
            <div className="flex items-center gap-3 min-w-0">
              {isGeneratingVoice ? (
                <Loader2 className="w-5 h-5 shrink-0 text-sky-200 animate-spin" />
              ) : (
                <Volume2 className="w-5 h-5 shrink-0 text-sky-200" />
              )}
              <p className="text-sm font-medium line-clamp-2">{voiceBannerText}</p>
            </div>
            <button
              type="button"
              onClick={stopVoice}
              className="min-h-[40px] px-3.5 py-1.5 rounded-[12px] bg-white/18 hover:bg-white/28 text-xs font-semibold whitespace-nowrap shrink-0 transition-colors cursor-pointer"
            >
              {tr('Stop', 'Zatrzymaj')}
            </button>
          </div>
        )}

        {/* Main Scrollable Infotainment Viewport */}
        <main className="flex-1 auto-scroll overflow-y-auto px-5 sm:px-7 py-5 pb-24 lg:pb-6">
          <div className="max-w-[1440px] mx-auto h-full">
            {!activeCityIsLive && activeView !== 'locations' && (
              <NoLiveDataPanel
                cityName={activeCity.name}
                isLoading={isRefreshing}
                onRetry={() => void refreshCityWeather(activeCity.id, provider)}
              />
            )}

            {activeCityIsLive && activeView === 'dashboard' && (
              <DashboardView
                city={activeCity}
                units={units}
                isDark={isDark}
                provider={provider}
                rainViewerManifest={rainViewerManifest}
                imgwManifest={imgwManifest}
                openWeatherConfigured={availability.openWeatherConfigured}
                onNavigate={setActiveView}
              />
            )}

            {activeCityIsLive && activeView === 'radar' && (
              <div className="h-full min-h-[580px] flex flex-col">
                <RainRadarCanvas
                  city={activeCity}
                  units={units}
                  isDark={isDark}
                  provider={provider}
                  rainViewerManifest={rainViewerManifest}
                  imgwManifest={imgwManifest}
                  openWeatherConfigured={availability.openWeatherConfigured}
                  headingDeg={35}
                />
              </div>
            )}

            {activeCityIsLive && activeView === 'forecast' && (
              <ForecastView city={activeCity} units={units} />
            )}

            {activeView === 'locations' && (
              <LocationsView
                cities={cities}
                selectedCityId={activeCity.id}
                units={units}
                provider={provider}
                isLocating={isLocating}
                forceGpsOnStart={forceGpsOnStart}
                gpsRefreshIntervalMin={gpsRefreshIntervalMin}
                widgetOpacityPercent={widgetOpacityPercent}
                morningFrostEnabled={morningFrostEnabled}
                morningFrostHour={morningFrostHour}
                onSelectCity={handleSelectCity}
                onAddCity={handleAddCity}
                onRemoveCity={handleRemoveCity}
                onPinCityToTop={handlePinCityToTop}
                onUseCurrentLocation={() => void handleUseCurrentLocation({ stayInView: true, forceFresh: true })}
                onToggleForceGpsOnStart={setForceGpsOnStart}
                onSelectGpsIntervalMin={setGpsRefreshIntervalMin}
                onSelectWidgetOpacity={setWidgetOpacityPercent}
                onToggleMorningFrost={setMorningFrostEnabled}
                onSelectMorningFrostHour={setMorningFrostHour}
              />
            )}

            {activeCityIsLive && activeView === 'aa-preview' && (
              <AndroidAutoPreviewView
                cities={cities}
                activeCity={activeCity}
                units={units}
                isDark={isDark}
                provider={provider}
                isLocating={isLocating}
                isSpeaking={isSpeaking}
                isGeneratingVoice={isGeneratingVoice}
                voiceBannerText={voiceBannerText}
                rainViewerManifest={rainViewerManifest}
                imgwManifest={imgwManifest}
                openWeatherConfigured={availability.openWeatherConfigured}
                widgetOpacityPercent={widgetOpacityPercent}
                onSelectWidgetOpacity={setWidgetOpacityPercent}
                onSelectCity={handleSelectCity}
                onUseCurrentLocation={() => void handleUseCurrentLocation({ stayInView: true })}
                onToggleUnits={() => setUnits((u) => (u === 'metric' ? 'imperial' : 'metric'))}
                onToggleTheme={() => setIsDark((d) => !d)}
                onSelectProvider={setProvider}
                onToggleVoice={() => void handleToggleVoice()}
                onRefreshLocationForVoice={refreshLocationForVoice}
              />
            )}
          </div>
        </main>
      </div>

      <OfflineIndicator />
    </div>
  );
}
