import { tr } from '../i18n/translations';

export function bearingToCompass(deg: number): string {
  const dirs = ['N', 'NE', 'E', 'SE', 'S', 'SW', 'W', 'NW'] as const;
  return dirs[Math.round((((deg % 360) + 360) % 360) / 45) % 8];
}

export function formatUpdatedAgo(lastUpdatedIso?: string): string {
  if (!lastUpdatedIso) return tr('Updated just now', 'Zaktualizowano przed chwilą');
  const ts = Date.parse(lastUpdatedIso);
  if (Number.isNaN(ts)) return tr('Updated just now', 'Zaktualizowano przed chwilą');
  const diffMin = Math.max(0, Math.round((Date.now() - ts) / 60000));
  if (diffMin <= 1) return tr('Updated just now', 'Zaktualizowano przed chwilą');
  if (diffMin < 60) return tr(`Updated ${diffMin}m ago`, `Zaktualizowano ${diffMin} min temu`);
  const hours = Math.round(diffMin / 60);
  return tr(`Updated ${hours}h ago`, `Zaktualizowano ${hours} godz. temu`);
}
