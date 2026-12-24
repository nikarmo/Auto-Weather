declare const __APP_VERSION__: string;
declare const __APP_BUILD__: string;
declare const __APP_BUILD_DATE__: string;
declare const __APP_IS_RELEASE_TAG__: boolean;

export interface AppVersionInfo {
  version: string;
  buildNumber: string;
  buildDate: string;
  isReleaseTag: boolean;
  label: string;
}

const version = typeof __APP_VERSION__ !== 'undefined' && __APP_VERSION__ ? __APP_VERSION__ : '1.0.0';
const buildNumber = typeof __APP_BUILD__ !== 'undefined' && __APP_BUILD__ ? __APP_BUILD__ : 'dev';
const buildDate =
  typeof __APP_BUILD_DATE__ !== 'undefined' && __APP_BUILD_DATE__
    ? __APP_BUILD_DATE__
    : new Date().toISOString();
const isReleaseTag =
  typeof __APP_IS_RELEASE_TAG__ !== 'undefined' ? Boolean(__APP_IS_RELEASE_TAG__) : false;

const label = isReleaseTag
  ? `v${version}`
  : buildNumber !== 'dev'
  ? `v${version}+b${buildNumber}`
  : `v${version}+dev`;

export const APP_VERSION_INFO: AppVersionInfo = {
  version,
  buildNumber,
  buildDate,
  isReleaseTag,
  label,
};

export function formatAppBuildDate(isoDate: string, lang: 'en' | 'pl' = 'pl'): string {
  const parsed = new Date(isoDate);
  if (Number.isNaN(parsed.getTime())) return isoDate;
  return parsed.toLocaleString(lang === 'pl' ? 'pl-PL' : 'en-GB', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  });
}
