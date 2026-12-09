import type { WeatherCondition } from '../types/weather';

function buildWeatherFaviconSvg(condition: WeatherCondition, isDay = true): string {
  switch (condition) {
    case 'clear':
      if (!isDay) {
        return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64">
          <defs><linearGradient id="bg" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="#182752"/><stop offset="100%" stop-color="#0B132B"/></linearGradient></defs>
          <rect width="64" height="64" rx="16" fill="url(#bg)"/>
          <circle cx="15" cy="17" r="1.2" fill="#E0F2FE" fill-opacity="0.6"/>
          <circle cx="49" cy="48" r="1.1" fill="#E0F2FE" fill-opacity="0.5"/>
          <circle cx="31" cy="33" r="18" fill="#FEF08A" fill-opacity="0.16"/>
          <path d="M41.5 39.8A14.5 14.5 0 0 1 24.8 17.6A15 15 0 1 0 46 38.4A14.5 14.5 0 0 1 41.5 39.8Z" fill="#FEF08A"/>
          <path d="M45 16L46.2 19.3L49.5 20.5L46.2 21.7L45 25L43.8 21.7L40.5 20.5L43.8 19.3Z" fill="#FDE047"/>
        </svg>`;
      }
      return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64">
        <defs><linearGradient id="bg" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="#2D82E6"/><stop offset="100%" stop-color="#1B64C7"/></linearGradient></defs>
        <rect width="64" height="64" rx="16" fill="url(#bg)"/>
        <circle cx="32" cy="32" r="19" fill="#FDE047" fill-opacity="0.22"/>
        <g stroke="#FCD34D" stroke-width="3.2" stroke-linecap="round">
          <line x1="32" y1="10" x2="32" y2="15"/><line x1="32" y1="49" x2="32" y2="54"/>
          <line x1="10" y1="32" x2="15" y2="32"/><line x1="49" y1="32" x2="54" y2="32"/>
          <line x1="16.5" y1="16.5" x2="20" y2="20"/><line x1="44" y1="44" x2="47.5" y2="47.5"/>
          <line x1="47.5" y1="16.5" x2="44" y2="20"/><line x1="20" y1="44" x2="16.5" y2="47.5"/>
        </g>
        <circle cx="32" cy="32" r="12" fill="#FBBF24"/>
        <circle cx="29.5" cy="29" r="6" fill="#FDE68A"/>
      </svg>`;

    case 'partly-cloudy':
      if (!isDay) {
        return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64">
          <defs><linearGradient id="bg" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="#1E305C"/><stop offset="100%" stop-color="#111C38"/></linearGradient></defs>
          <rect width="64" height="64" rx="16" fill="url(#bg)"/>
          <g transform="translate(-3.75, 2.25)">
            <path d="M48 29A9.2 9.2 0 0 1 37.8 14.8A9.5 9.5 0 1 0 50.8 28.2A9.2 9.2 0 0 1 48 29Z" fill="#FEF08A"/>
            <path d="M18 45H46C50.4 45 54 41.4 54 37C54 32.9 50.9 29.5 46.8 29.1C45.5 23.9 40.9 20 35.3 20C28.8 20 23.5 25.3 23.5 31.8C23.5 32.2 23.5 32.6 23.6 33C20.1 33.9 17.5 37 17.5 40.7C17.5 43.1 16.9 45 18 45Z" fill="#E2E8F0"/>
          </g>
        </svg>`;
      }
      return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64">
        <defs><linearGradient id="bg" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="#2C6BB8"/><stop offset="100%" stop-color="#1E4E8C"/></linearGradient></defs>
        <rect width="64" height="64" rx="16" fill="url(#bg)"/>
        <g transform="translate(-3.75, 2.25)">
          <circle cx="42" cy="24" r="9.5" fill="#FBBF24"/>
          <path d="M18 45H46C50.4 45 54 41.4 54 37C54 32.9 50.9 29.5 46.8 29.1C45.5 23.9 40.9 20 35.3 20C28.8 20 23.5 25.3 23.5 31.8C23.5 32.2 23.5 32.6 23.6 33C20.1 33.9 17.5 37 17.5 40.7C17.5 43.1 16.9 45 18 45Z" fill="#FFFFFF"/>
        </g>
      </svg>`;

    case 'cloudy':
      return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64">
        <defs><linearGradient id="bg" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="#415875"/><stop offset="100%" stop-color="#2D3F57"/></linearGradient></defs>
        <rect width="64" height="64" rx="16" fill="url(#bg)"/>
        <g transform="translate(-2.95, 1.1)">
          <path d="M26 35H49C52.6 35 55.5 32.2 55.5 28.6C55.5 25.2 53 22.5 49.7 22.1C48.7 17.9 44.9 14.8 40.4 14.8C35.2 14.8 31 19 31 24.2C31 24.5 31 24.8 31.1 25.1C28.3 25.9 26.3 28.4 26.3 31.3C26.3 33.3 25.4 35 26 35Z" fill="#94A3B8"/>
          <path d="M15 47H44C48.6 47 52.3 43.3 52.3 38.7C52.3 34.4 49 30.8 44.8 30.4C43.4 25 38.6 21 32.8 21C26 21 20.5 26.5 20.5 33.3C20.5 33.7 20.5 34.1 20.6 34.5C17 35.4 14.4 38.7 14.4 42.5C14.4 45 14.4 47 15 47Z" fill="#E2E8F0"/>
        </g>
      </svg>`;

    case 'thunderstorm':
      return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64">
        <defs><linearGradient id="bg" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="#1D2B4D"/><stop offset="100%" stop-color="#111A30"/></linearGradient></defs>
        <rect width="64" height="64" rx="16" fill="url(#bg)"/>
        <g transform="translate(0, -1.5)">
          <path transform="translate(-3.75, 0)" d="M16 37H46C50.4 37 54 33.4 54 29C54 24.9 50.9 21.5 46.8 21.1C45.5 15.9 40.9 12 35.3 12C28.8 12 23.5 17.3 23.5 23.8C23.5 24.2 23.5 24.6 23.6 25C20.1 25.9 17.5 29 17.5 32.7C17.5 35.1 15.4 37 16 37Z" fill="#CBD5E1"/>
          <polygon points="33.5,35 25.5,46 31.3,46 28,56 38.5,43 33,43 36.5,35" fill="#FBBF24"/>
          <g stroke="#38BDF8" stroke-width="3" stroke-linecap="round">
            <line x1="21" y1="42" x2="19" y2="50"/><line x1="44" y1="42" x2="42" y2="50"/>
          </g>
        </g>
      </svg>`;

    case 'snow':
      return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64">
        <defs><linearGradient id="bg" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="#3B82C4"/><stop offset="100%" stop-color="#1D4E89"/></linearGradient></defs>
        <rect width="64" height="64" rx="16" fill="url(#bg)"/>
        <g transform="translate(0, -1.2)">
          <path transform="translate(-3.75, 1.2)" d="M16 36H46C50.4 36 54 32.4 54 28C54 23.9 50.9 20.5 46.8 20.1C45.5 14.9 40.9 11 35.3 11C28.8 11 23.5 16.3 23.5 22.8C23.5 23.2 23.5 23.6 23.6 24C20.1 24.9 17.5 28 17.5 31.7C17.5 34.1 15.4 36 16 36Z" fill="#93C5FD" fill-opacity="0.45"/>
          <path transform="translate(-3.75, 0)" d="M16 36H46C50.4 36 54 32.4 54 28C54 23.9 50.9 20.5 46.8 20.1C45.5 14.9 40.9 11 35.3 11C28.8 11 23.5 16.3 23.5 22.8C23.5 23.2 23.5 23.6 23.6 24C20.1 24.9 17.5 28 17.5 31.7C17.5 34.1 15.4 36 16 36Z" fill="#FFFFFF"/>
          <circle cx="32" cy="46.5" r="7" fill="#BAE6FD" fill-opacity="0.28"/>
          <g stroke="#FFFFFF" stroke-width="2" stroke-linecap="round">
            <line x1="32" y1="41" x2="32" y2="52"/><line x1="27.2" y1="43.8" x2="36.8" y2="49.2"/><line x1="27.2" y1="49.2" x2="36.8" y2="43.8"/>
          </g>
          <circle cx="32" cy="46.5" r="1.6" fill="#E0F2FE"/>
          <g stroke="#E0F2FE" stroke-width="1.7" stroke-linecap="round">
            <line x1="19.5" y1="40" x2="19.5" y2="48"/><line x1="16" y1="42" x2="23" y2="46"/><line x1="16" y1="46" x2="23" y2="42"/>
            <line x1="44.5" y1="40" x2="44.5" y2="48"/><line x1="41" y1="42" x2="48" y2="46"/><line x1="41" y1="46" x2="48" y2="42"/>
          </g>
          <circle cx="24.5" cy="54" r="1.6" fill="#BAE6FD"/>
          <circle cx="39.5" cy="54" r="1.6" fill="#FFFFFF"/>
        </g>
      </svg>`;

    case 'sleet':
      return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64">
        <defs><linearGradient id="bg" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="#2E5078"/><stop offset="100%" stop-color="#1C3554"/></linearGradient></defs>
        <rect width="64" height="64" rx="16" fill="url(#bg)"/>
        <g transform="translate(0, -1.2)">
          <path transform="translate(-3.75, 0)" d="M16 37H46C50.4 37 54 33.4 54 29C54 24.9 50.9 21.5 46.8 21.1C45.5 15.9 40.9 12 35.3 12C28.8 12 23.5 17.3 23.5 23.8C23.5 24.2 23.5 24.6 23.6 25C20.1 25.9 17.5 29 17.5 32.7C17.5 35.1 15.4 37 16 37Z" fill="#E2E8F0"/>
          <g stroke="#38BDF8" stroke-width="3.2" stroke-linecap="round">
            <line x1="22" y1="42" x2="19" y2="52"/><line x1="38" y1="42" x2="35" y2="52"/>
          </g>
          <circle cx="30" cy="45" r="3" fill="#FFFFFF"/>
          <circle cx="44" cy="48" r="2.8" fill="#E0F2FE"/>
          <circle cx="27" cy="53.5" r="2.3" fill="#BAE6FD"/>
        </g>
      </svg>`;

    case 'fog':
      return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64">
        <defs><linearGradient id="bg" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="#4E657A"/><stop offset="100%" stop-color="#344657"/></linearGradient></defs>
        <rect width="64" height="64" rx="16" fill="url(#bg)"/>
        <g transform="translate(0, -1.0)">
          <path transform="translate(-4.3, 0)" d="M17 35H46C50.1 35 53.5 31.6 53.5 27.5C53.5 23.6 50.6 20.4 46.8 20C45.6 15.1 41.2 11.5 35.9 11.5C29.7 11.5 24.7 16.5 24.7 22.7C24.7 23.1 24.7 23.5 24.8 23.8C21.5 24.7 19.1 27.6 19.1 31.1C19.1 33.4 16.6 35 17 35Z" fill="#E2E8F0"/>
          <line x1="14" y1="41" x2="50" y2="41" stroke="#F1F5F9" stroke-width="3.4" stroke-linecap="round"/>
          <line x1="18" y1="47.5" x2="46" y2="47.5" stroke="#CBD5E1" stroke-width="3.4" stroke-linecap="round"/>
          <line x1="23" y1="53.5" x2="41" y2="53.5" stroke="#94A3B8" stroke-width="3.2" stroke-linecap="round"/>
        </g>
      </svg>`;

    case 'drizzle':
    case 'rain':
    case 'heavy-rain':
    default:
      return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64">
        <defs><linearGradient id="bg" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="#215091"/><stop offset="100%" stop-color="#163A70"/></linearGradient></defs>
        <rect width="64" height="64" rx="16" fill="url(#bg)"/>
        <g transform="translate(0, -1.5)">
          <path transform="translate(-3.75, 0)" d="M16 38H46C50.4 38 54 34.4 54 30C54 25.9 50.9 22.5 46.8 22.1C45.5 16.9 40.9 13 35.3 13C28.8 13 23.5 18.3 23.5 24.8C23.5 25.2 23.5 25.6 23.6 26C20.1 26.9 17.5 30 17.5 33.7C17.5 36.1 15.4 38 16 38Z" fill="#E2E8F0"/>
          <g stroke="#38BDF8" stroke-width="3.5" stroke-linecap="round">
            <line x1="23.5" y1="43" x2="20" y2="52"/><line x1="33.5" y1="43" x2="30" y2="54"/><line x1="43.5" y1="43" x2="40" y2="52"/>
          </g>
        </g>
      </svg>`;
  }
}

export function updateDynamicWeatherFavicon(condition: WeatherCondition, isDay = true): void {
  if (typeof document === 'undefined') return;
  const svg = buildWeatherFaviconSvg(condition, isDay);
  const href = `data:image/svg+xml;charset=utf-8,${encodeURIComponent(svg)}`;
  let link = document.querySelector<HTMLLinkElement>('link[rel="icon"]');
  if (!link) {
    link = document.createElement('link');
    link.rel = 'icon';
    link.type = 'image/svg+xml';
    document.head.appendChild(link);
  }
  if (link.href !== href) {
    link.type = 'image/svg+xml';
    link.href = href;
  }
}
