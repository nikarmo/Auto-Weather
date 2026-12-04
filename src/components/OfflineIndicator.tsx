import { WifiOff } from 'lucide-react';
import { useOnlineStatus } from '../hooks/useOnlineStatus';
import { tr } from '../i18n/translations';

export function OfflineIndicator() {
  const isOnline = useOnlineStatus();

  if (isOnline) {
    return null;
  }

  return (
    <div
      role="status"
      aria-live="polite"
      className="fixed bottom-20 lg:bottom-5 left-5 lg:left-[112px] z-50 flex items-center gap-2.5 rounded-[16px] bg-amber-500 px-4 py-2.5 text-xs font-semibold text-slate-950 shadow-lg"
    >
      <WifiOff className="w-4 h-4 shrink-0" />
      <span>{tr('Offline Mode — Showing cached forecast data', 'Tryb offline — Zapisane dane prognozy')}</span>
    </div>
  );
}
