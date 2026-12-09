import { useId } from 'react';
import type { WeatherCondition } from '../types/weather';

interface WeatherIconProps {
  condition: WeatherCondition;
  size?: number;
  className?: string;
  isDay?: boolean;
}

/**
 * Custom Samsung One UI-inspired layered vector weather glyphs.
 * Crisp silhouettes with soft atmospheric depth that stay legible on automotive screens.
 */
export function WeatherIcon({ condition, size = 48, className = '', isDay = true }: WeatherIconProps) {
  const uid = useId().replace(/:/g, '');

  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 64 64"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      className={className}
      aria-hidden="true"
    >
      <defs>
        <linearGradient id={`sun-${uid}`} x1="16" y1="12" x2="48" y2="52" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#FFE169" />
          <stop offset="100%" stopColor="#F59E0B" />
        </linearGradient>
        <linearGradient id={`moon-${uid}`} x1="18" y1="12" x2="48" y2="52" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#FEF9C3" />
          <stop offset="100%" stopColor="#FACC15" />
        </linearGradient>
        <linearGradient id={`cloud-light-${uid}`} x1="20" y1="18" x2="46" y2="48" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#FFFFFF" />
          <stop offset="100%" stopColor="#CBD5E1" />
        </linearGradient>
        <linearGradient id={`cloud-storm-${uid}`} x1="18" y1="14" x2="48" y2="46" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#CBD5E1" />
          <stop offset="100%" stopColor="#64748B" />
        </linearGradient>
        <linearGradient id={`drop-${uid}`} x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="#7DD3FC" />
          <stop offset="100%" stopColor="#2563EB" />
        </linearGradient>
      </defs>

      {condition === 'clear' && isDay && (
        <g>
          <circle cx="32" cy="32" r="16" fill={`url(#sun-${uid})`} />
          <circle cx="32" cy="32" r="22" stroke="#FBBF24" strokeOpacity="0.24" strokeWidth="4" />
        </g>
      )}

      {condition === 'clear' && !isDay && (
        <g>
          <circle cx="31" cy="33" r="20" fill="#FEF08A" fillOpacity="0.14" />
          <path
            d="M42.8 40.5A15.8 15.8 0 0 1 24.4 16.4A16.5 16.5 0 1 0 47.4 39.2A15.8 15.8 0 0 1 42.8 40.5Z"
            fill={`url(#moon-${uid})`}
          />
          <path d="M46 15L47.3 18.7L51 20L47.3 21.3L46 25L44.7 21.3L41 20L44.7 18.7Z" fill="#FDE047" />
          <path d="M37 11L37.8 13.2L40 14L37.8 14.8L37 17L36.2 14.8L34 14L36.2 13.2Z" fill="#E0F2FE" />
        </g>
      )}

      {condition === 'partly-cloudy' && (
        <g>
          {isDay ? (
            <circle cx="42" cy="23" r="11" fill={`url(#sun-${uid})`} />
          ) : (
            <g>
              <path
                d="M48.6 28.8A10.2 10.2 0 0 1 37.2 13.2A10.6 10.6 0 1 0 51.6 28A10.2 10.2 0 0 1 48.6 28.8Z"
                fill={`url(#moon-${uid})`}
              />
              <path d="M51 11L51.8 13.2L54 14L51.8 14.8L51 17L50.2 14.8L48 14L50.2 13.2Z" fill="#FDE047" />
            </g>
          )}
          <path
            d="M19 46H45C50.5228 46 55 41.5228 55 36C55 30.8691 51.1355 26.6426 46.1583 26.0663C44.5446 19.696 38.7745 15 31.9 15C23.8351 15 17.3 21.5351 17.3 29.6C17.3 30.0445 17.3199 30.4844 17.3587 30.9189C13.1518 32.0258 10 35.853 10 40.4C10 43.4928 14.0294 46 19 46Z"
            fill={`url(#cloud-light-${uid})`}
          />
        </g>
      )}

      {condition === 'cloudy' && (
        <g>
          <path
            d="M23 36H49C53.4183 36 57 32.4183 57 28C57 23.8549 53.8458 20.4452 49.8056 20.0405C48.4366 14.8443 43.7113 11 38.09 11C31.5037 11 26.16 16.3437 26.16 22.93C26.16 23.225 26.1707 23.5174 26.1918 23.8068C22.7406 24.7166 20.2 27.848 20.2 31.57C20.2 34.0166 21.4536 36 23 36Z"
            fill="#94A3B8"
            fillOpacity="0.6"
          />
          <path
            d="M17 48H45C50.5228 48 55 43.5228 55 38C55 32.8691 51.1355 28.6426 46.1583 28.0663C44.5446 21.696 38.7745 17 31.9 17C23.8351 17 17.3 23.5351 17.3 31.6C17.3 32.0445 17.3199 32.4844 17.3587 32.9189C13.1518 34.0258 10 37.853 10 42.4C10 45.4928 13.134 48 17 48Z"
            fill={`url(#cloud-light-${uid})`}
          />
        </g>
      )}

      {condition === 'fog' && (
        <g>
          <path
            d="M18 36H46C50.9706 36 55 31.9706 55 27C55 22.3568 51.4844 18.5349 46.9682 18.0513C45.4796 12.2683 40.2333 8 33.99 8C26.6788 8 20.75 13.9288 20.75 21.24C20.75 21.6335 20.7672 22.023 20.8009 22.4077C17.0159 23.4263 14.2 26.8757 14.2 30.97C14.2 33.748 15.9013 36 18 36Z"
            fill={`url(#cloud-light-${uid})`}
          />
          <rect x="12" y="41.5" width="40" height="3.6" rx="1.8" fill="#CBD5E1" fillOpacity="0.9" />
          <rect x="16" y="48.5" width="33" height="3.6" rx="1.8" fill="#CBD5E1" fillOpacity="0.72" />
          <rect x="21" y="55.5" width="22" height="3.4" rx="1.7" fill="#CBD5E1" fillOpacity="0.52" />
        </g>
      )}

      {condition === 'drizzle' && (
        <g>
          <path
            d="M17 40H46C51.5228 40 56 35.5228 56 30C56 24.8691 52.1355 20.6426 47.1583 20.0663C45.5446 13.696 39.7745 9 32.9 9C24.8351 9 18.3 15.5351 18.3 23.6C18.3 24.0445 18.3199 24.4844 18.3587 24.9189C14.1518 26.0258 11 29.853 11 34.4C11 37.4928 13.6863 40 17 40Z"
            fill={`url(#cloud-light-${uid})`}
          />
          <line x1="24" y1="45" x2="21.5" y2="52" stroke="#38BDF8" strokeWidth="3.2" strokeLinecap="round" />
          <line x1="34" y1="45" x2="31.5" y2="54" stroke="#38BDF8" strokeWidth="3.2" strokeLinecap="round" />
          <line x1="44" y1="45" x2="41.5" y2="51" stroke="#38BDF8" strokeWidth="3.2" strokeLinecap="round" />
        </g>
      )}

      {condition === 'rain' && (
        <g>
          <path
            d="M16 39H46C51.5228 39 56 34.5228 56 29C56 23.8691 52.1355 19.6426 47.1583 19.0663C45.5446 12.696 39.7745 8 32.9 8C24.8351 8 18.3 14.5351 18.3 22.6C18.3 23.0445 18.3199 23.4844 18.3587 23.9189C14.1518 25.0258 11 28.853 11 33.4C11 36.4928 13.2386 39 16 39Z"
            fill={`url(#cloud-storm-${uid})`}
          />
          <line x1="22" y1="44" x2="18.5" y2="55" stroke={`url(#drop-${uid})`} strokeWidth="3.5" strokeLinecap="round" />
          <line x1="32" y1="44" x2="28.5" y2="57" stroke={`url(#drop-${uid})`} strokeWidth="3.5" strokeLinecap="round" />
          <line x1="42" y1="44" x2="38.5" y2="55" stroke={`url(#drop-${uid})`} strokeWidth="3.5" strokeLinecap="round" />
        </g>
      )}

      {condition === 'heavy-rain' && (
        <g>
          <path
            d="M15 37H47C52.5228 37 57 32.5228 57 27C57 21.8691 53.1355 17.6426 48.1583 17.0663C46.5446 10.696 40.7745 6 33.9 6C25.8351 6 19.3 12.5351 19.3 20.6C19.3 21.0445 19.3199 21.4844 19.3587 21.9189C15.1518 23.0258 12 26.853 12 31.4C12 34.4928 13.3431 37 15 37Z"
            fill={`url(#cloud-storm-${uid})`}
          />
          <line x1="19" y1="42" x2="14.5" y2="55" stroke="#38BDF8" strokeWidth="3.4" strokeLinecap="round" />
          <line x1="28" y1="42" x2="23.5" y2="58" stroke="#3B82F6" strokeWidth="3.6" strokeLinecap="round" />
          <line x1="37" y1="42" x2="32.5" y2="55" stroke="#38BDF8" strokeWidth="3.4" strokeLinecap="round" />
          <line x1="46" y1="42" x2="41.5" y2="58" stroke="#3B82F6" strokeWidth="3.6" strokeLinecap="round" />
        </g>
      )}

      {condition === 'sleet' && (
        <g>
          <path
            d="M16 39H46C51.5228 39 56 34.5228 56 29C56 23.8691 52.1355 19.6426 47.1583 19.0663C45.5446 12.696 39.7745 8 32.9 8C24.8351 8 18.3 14.5351 18.3 22.6C18.3 23.0445 18.3199 23.4844 18.3587 23.9189C14.1518 25.0258 11 28.853 11 33.4C11 36.4928 13.2386 39 16 39Z"
            fill={`url(#cloud-light-${uid})`}
          />
          <line x1="21" y1="44" x2="17.5" y2="54.5" stroke="#38BDF8" strokeWidth="3.4" strokeLinecap="round" />
          <line x1="45" y1="44" x2="41.5" y2="54.5" stroke="#38BDF8" strokeWidth="3.4" strokeLinecap="round" />
          <g stroke="#E0F2FE" strokeWidth="2.5" strokeLinecap="round">
            <line x1="32.5" y1="46.5" x2="32.5" y2="56.5" />
            <line x1="28.2" y1="49" x2="36.8" y2="54" />
            <line x1="28.2" y1="54" x2="36.8" y2="49" />
          </g>
        </g>
      )}

      {condition === 'snow' && (
        <g>
          <path
            d="M17 39H46C51.5228 39 56 34.5228 56 29C56 23.8691 52.1355 19.6426 47.1583 19.0663C45.5446 12.696 39.7745 8 32.9 8C24.8351 8 18.3 14.5351 18.3 22.6C18.3 23.0445 18.3199 23.4844 18.3587 23.9189C14.1518 25.0258 11 28.853 11 33.4C11 36.4928 13.6863 39 17 39Z"
            fill={`url(#cloud-light-${uid})`}
          />
          {[
            { cx: 22, cy: 48 },
            { cx: 33, cy: 53 },
            { cx: 44, cy: 48 },
          ].map((f, idx) => (
            <g key={idx} stroke="#E0F2FE" strokeWidth="2.4" strokeLinecap="round">
              <line x1={f.cx} y1={f.cy - 4.2} x2={f.cx} y2={f.cy + 4.2} />
              <line x1={f.cx - 3.6} y1={f.cy - 2.1} x2={f.cx + 3.6} y2={f.cy + 2.1} />
              <line x1={f.cx - 3.6} y1={f.cy + 2.1} x2={f.cx + 3.6} y2={f.cy - 2.1} />
            </g>
          ))}
        </g>
      )}

      {condition === 'thunderstorm' && (
        <g>
          <path
            d="M15 36H47C52.5228 36 57 31.5228 57 26C57 20.8691 53.1355 16.6426 48.1583 16.0663C46.5446 9.696 40.7745 5 33.9 5C25.8351 5 19.3 11.5351 19.3 19.6C19.3 20.0445 19.3199 20.4844 19.3587 20.9189C15.1518 22.0258 12 25.853 12 30.4C12 33.4928 13.3431 36 15 36Z"
            fill={`url(#cloud-storm-${uid})`}
          />
          <path
            d="M34.5 34L27 46.5H33.5L30.5 58L41 43.5H34.5L37.5 34H34.5Z"
            fill="#FBBF24"
          />
          <line x1="20" y1="42" x2="17" y2="52" stroke="#38BDF8" strokeWidth="3.2" strokeLinecap="round" />
          <line x1="45" y1="42" x2="42" y2="52" stroke="#38BDF8" strokeWidth="3.2" strokeLinecap="round" />
        </g>
      )}
    </svg>
  );
}
