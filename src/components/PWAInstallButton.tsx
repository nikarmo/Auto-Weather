import { useState } from 'react';
import { createPortal } from 'react-dom';
import { Download, X, Share, Smartphone, Monitor } from 'lucide-react';
import { usePWAInstall } from '../hooks/usePWAInstall';
import { tr } from '../i18n/translations';

// Always the newest APK, published with the site by .github/workflows/deploy-github-pages.yml
const APK_URL = 'https://nikarmo.github.io/Auto-Weather/AutoWeather.apk';

export function PWAInstallButton() {
  const { isInstallable, isInstalled, isIOS, isAndroid, isInIframe, install } = usePWAInstall();
  const [showGuide, setShowGuide] = useState(false);

  // Suppress button when already running as an installed standalone PWA
  if (isInstalled) {
    return null;
  }

  const handleClick = async () => {
    // On Android the dialog also offers the native app
    if (isInstallable && !isAndroid) {
      await install();
      return;
    }
    setShowGuide(true);
  };

  return (
    <>
      <button
        type="button"
        onClick={handleClick}
        aria-label={tr('Install App', 'Zainstaluj')}
        title={tr('Install App', 'Zainstaluj')}
        className="order-2 lg:order-none min-h-[40px] min-w-[40px] justify-center sm:px-3.5 lg:px-0 2xl:px-3.5 py-2 rounded-[14px] bg-blue-600 hover:bg-blue-500 text-white text-xs font-semibold inline-flex items-center gap-1.5 transition-colors whitespace-nowrap shrink-0 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-500 cursor-pointer"
      >
        <Download className="w-4 h-4 shrink-0" />
        <span className="hidden sm:inline lg:hidden 2xl:inline">{tr('Install App', 'Zainstaluj')}</span>
      </button>

      {/* In a portal: the header's backdrop blur would otherwise trap this fixed overlay inside it */}
      {showGuide && createPortal(
        <div
          role="dialog"
          aria-modal="true"
          aria-labelledby="pwa-install-title"
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 backdrop-blur-sm p-4"
        >
          <div className="w-full max-w-md rounded-[28px] bg-white dark:bg-[#151A23] border border-slate-200 dark:border-white/10 p-6 shadow-xl">
            <div className="flex items-start justify-between gap-4">
              <div>
                <h3
                  id="pwa-install-title"
                  className="font-display text-xl font-semibold text-slate-900 dark:text-white"
                >
                  {tr('Install Auto Weather', 'Zainstaluj Auto Weather')}
                </h3>
                <p className="mt-1 text-sm text-slate-500 dark:text-slate-400">
                  {tr(
                    'Run fullscreen offline on Android, tablet, or desktop',
                    'Uruchamiaj na pełnym ekranie offline na telefonie, tablecie lub komputerze'
                  )}
                </p>
              </div>
              <button
                type="button"
                onClick={() => setShowGuide(false)}
                aria-label={tr('Close install instructions', 'Zamknij instrukcję instalacji')}
                className="min-h-[40px] min-w-[40px] rounded-[12px] bg-slate-100 dark:bg-white/[0.07] hover:bg-slate-200 dark:hover:bg-white/[0.12] text-slate-600 dark:text-slate-300 flex items-center justify-center transition-colors cursor-pointer"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="mt-5 space-y-4 text-sm text-slate-700 dark:text-slate-200">
              {isIOS ? (
                <div className="space-y-2.5">
                  <div className="flex items-center gap-2 font-semibold text-slate-900 dark:text-white">
                    <Share className="w-4 h-4 text-blue-600 dark:text-sky-400" />
                    <span>{tr('On iPhone / iPad (Safari)', 'Na iPhonie / iPadzie (Safari)')}</span>
                  </div>
                  <ol className="list-decimal list-inside space-y-1.5 text-slate-600 dark:text-slate-300">
                    <li>{tr('Open the app directly in Safari.', 'Otwórz aplikację bezpośrednio w Safari.')}</li>
                    <li>
                      {tr('Tap the ', 'Dotknij przycisku ')}
                      <strong className="text-slate-900 dark:text-white">{tr('Share', 'Udostępnij')}</strong>
                      {tr(' button in the browser toolbar.', ' na pasku przeglądarki.')}
                    </li>
                    <li>
                      {tr('Scroll down and tap ', 'Przewiń w dół i wybierz ')}
                      <strong className="text-slate-900 dark:text-white">
                        {tr('Add to Home Screen', 'Do ekranu początkowego')}
                      </strong>
                      .
                    </li>
                  </ol>
                </div>
              ) : (
                <>
                  {isAndroid && (
                    <div className="pb-4 border-b border-slate-100 dark:border-white/[0.06] space-y-2.5">
                      <div className="flex items-center gap-2 font-semibold text-slate-900 dark:text-white">
                        <Download className="w-4 h-4 text-blue-600 dark:text-sky-400" />
                        <span>{tr('Android app', 'Aplikacja na Androida')}</span>
                      </div>
                      <p className="text-slate-600 dark:text-slate-300 leading-relaxed">
                        {tr(
                          'With home screen widgets and alerts. It tells you about new versions. Open the downloaded file to install it.',
                          'Ma widżety na ekran główny i alerty, a o nowych wersjach sama powiadomi. Po pobraniu otwórz plik, aby ją zainstalować.'
                        )}
                      </p>
                      <a
                        href={APK_URL}
                        className="min-h-[48px] rounded-[16px] bg-blue-600 hover:bg-blue-500 text-white text-sm font-semibold flex items-center justify-center transition-colors"
                      >
                        {tr('Download APK (12 MB)', 'Pobierz APK (12 MB)')}
                      </a>
                    </div>
                  )}
                  {isInIframe && (
                    <p className="text-xs text-slate-500 dark:text-slate-400 leading-relaxed">
                      {tr(
                        'Browser install prompts are disabled inside embedded previews. Open this app in its own tab first to trigger one-tap installation.',
                        'Okna instalacji są wyłączone w osadzonym podglądzie. Otwórz aplikację w osobnej karcie, aby zainstalować jednym dotknięciem.'
                      )}
                    </p>
                  )}

                  <div className="space-y-2">
                    <div className="flex items-center gap-2 font-semibold text-slate-900 dark:text-white">
                      <Smartphone className="w-4 h-4 text-blue-600 dark:text-sky-400" />
                      <span>
                        {isAndroid ? tr('Web app', 'Aplikacja webowa') : 'Android (Chrome / Samsung Internet)'}
                      </span>
                    </div>
                    {isInstallable ? (
                      <button
                        type="button"
                        onClick={() => {
                          setShowGuide(false);
                          void install();
                        }}
                        className="w-full min-h-[48px] rounded-[16px] bg-slate-100 dark:bg-white/[0.07] hover:bg-slate-200 dark:hover:bg-white/[0.12] text-slate-900 dark:text-white text-sm font-semibold transition-colors cursor-pointer"
                      >
                        {tr('Install without a download', 'Zainstaluj bez pobierania pliku')}
                      </button>
                    ) : (
                      <p className="text-slate-600 dark:text-slate-300 leading-relaxed">
                        {tr(
                          'Open the app URL in Chrome or Samsung Internet, tap the menu button, and choose ',
                          'Otwórz aplikację w Chrome lub Samsung Internet, dotknij menu i wybierz '
                        )}
                        <strong className="text-slate-900 dark:text-white">
                          {tr('Install app', 'Zainstaluj aplikację')}
                        </strong>
                        {tr(' or ', ' lub ')}
                        <strong className="text-slate-900 dark:text-white">
                          {tr('Add to Home screen', 'Dodaj do ekranu głównego')}
                        </strong>
                        .
                      </p>
                    )}
                  </div>

                  {!isAndroid && (
                    <div className="pt-3 border-t border-slate-100 dark:border-white/[0.06] space-y-2">
                      <div className="flex items-center gap-2 font-semibold text-slate-900 dark:text-white">
                        <Monitor className="w-4 h-4 text-blue-600 dark:text-sky-400" />
                        <span>{tr('Desktop (Chrome / Edge)', 'Komputer (Chrome / Edge)')}</span>
                      </div>
                      <p className="text-slate-600 dark:text-slate-300 leading-relaxed">
                        {tr(
                          'Open in a standalone browser tab and click the ',
                          'Otwórz w osobnej karcie przeglądarki i kliknij ikonę '
                        )}
                        <strong className="text-slate-900 dark:text-white">{tr('Install', 'Zainstaluj')}</strong>
                        {tr(' icon on the right side of the address bar.', ' po prawej stronie paska adresu.')}
                      </p>
                    </div>
                  )}
                </>
              )}
            </div>

            <button
              type="button"
              onClick={() => setShowGuide(false)}
              className={`mt-6 w-full min-h-[48px] rounded-[16px] text-sm font-semibold transition-colors cursor-pointer ${
                isAndroid
                  ? 'text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-white/[0.07]'
                  : 'bg-blue-600 hover:bg-blue-500 text-white'
              }`}
            >
              {isAndroid ? tr('Close', 'Zamknij') : tr('Got it', 'Rozumiem')}
            </button>
          </div>
        </div>,
        document.body
      )}
    </>
  );
}
