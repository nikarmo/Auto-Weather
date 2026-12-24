import { CloudOff, Loader2, RefreshCw } from 'lucide-react';
import { tr } from '../i18n/translations';

interface NoLiveDataPanelProps {
  cityName: string;
  isLoading: boolean;
  onRetry: () => void;
}

/** Shown instead of a forecast until a place has received real weather data. */
export function NoLiveDataPanel({ cityName, isLoading, onRetry }: NoLiveDataPanelProps) {
  return (
    <section
      role="status"
      className="min-h-[360px] rounded-[28px] bg-white dark:bg-[#151A23] border border-slate-200/80 dark:border-white/[0.06] flex flex-col items-center justify-center gap-4 p-8 text-center"
    >
      {isLoading ? (
        <Loader2 className="w-10 h-10 text-blue-600 dark:text-sky-400 animate-spin" />
      ) : (
        <CloudOff className="w-10 h-10 text-slate-400" />
      )}
      <h2 className="font-display text-2xl font-semibold">{cityName}</h2>
      <p className="text-sm text-slate-500 dark:text-slate-400 max-w-md">
        {isLoading
          ? tr('Loading live weather…', 'Pobieranie pogody na żywo…')
          : tr(
              'No forecast yet. Check your connection and try again.',
              'Brak prognozy. Sprawdź połączenie i spróbuj ponownie.'
            )}
      </p>
      {!isLoading && (
        <button
          type="button"
          onClick={onRetry}
          className="min-h-[44px] px-5 rounded-[14px] bg-blue-600 hover:bg-blue-500 text-white text-sm font-semibold inline-flex items-center gap-2 cursor-pointer"
        >
          <RefreshCw className="w-4 h-4" />
          {tr('Try again', 'Spróbuj ponownie')}
        </button>
      )}
    </section>
  );
}
