import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';
import { es } from './locales/es';
import { highEndEn, highEndEs, withHighEnd } from './locales/highEnd';

export type { LocaleShape, Messages } from './locales/es';
// El inglés NO se exporta aquí: se descarga aparte solo cuando hace falta (ver lazyEnglish) y un import estático lo
// devolvería al paquete inicial. Quien necesite sus textos los lee de i18n (getResourceBundle) o de './locales/en'.
export { es };
export { highEndEn, highEndEs };

export const SUPPORTED_LANGUAGES = ['es', 'en'] as const;
export type Language = (typeof SUPPORTED_LANGUAGES)[number];

/** Solo guarda la preferencia de idioma; nunca datos personales ni tokens. */
const LANGUAGE_STORAGE_KEY = 'motoria.language';

function isLanguage(value: string | null | undefined): value is Language {
  return value === 'es' || value === 'en';
}

function readStoredLanguage(): Language | null {
  try {
    const stored = window.localStorage.getItem(LANGUAGE_STORAGE_KEY);
    return isLanguage(stored) ? stored : null;
  } catch {
    return null;
  }
}

function storeLanguage(language: string): void {
  try {
    window.localStorage.setItem(LANGUAGE_STORAGE_KEY, language);
  } catch {
    // Sin almacenamiento disponible: el idioma vale solo para esta sesion.
  }
}

function detectLanguage(fallback: Language): Language {
  const stored = readStoredLanguage();
  if (stored) return stored;
  const browser = typeof navigator !== 'undefined' ? navigator.language.slice(0, 2) : '';
  return isLanguage(browser) ? browser : fallback;
}

/** Valor de <html lang>: el español del portal es el de Costa Rica, igual que en index.html. */
function htmlLang(language: string): string {
  return language.startsWith('es') ? 'es-CR' : language;
}

/**
 * El español viaja en el paquete inicial (es el idioma por defecto y el de respaldo); el inglés (~300 kB) se descarga
 * al elegirlo. i18next lo pide por esta «backend» antes de cambiar de idioma, así no se ven textos a medias.
 */
const lazyEnglish = {
  type: 'backend' as const,
  init() {},
  read(language: string, _namespace: string, callback: (error: unknown, data: unknown) => void) {
    if (language !== 'en') {
      callback(null, {});
      return;
    }
    import('./locales/en').then(
      ({ en }) => callback(null, withHighEnd(en, highEndEn)),
      (error: unknown) => callback(error, null),
    );
  },
};

let ready: Promise<unknown> = Promise.resolve();

/** Se resuelve cuando el idioma inicial está cargado; las apps esperan esto antes de pintar. */
export function whenI18nReady(): Promise<void> {
  return ready.then(
    () => undefined,
    () => undefined,
  );
}

export function initI18n(defaultLanguage: string | undefined) {
  const fallback: Language = isLanguage(defaultLanguage) ? defaultLanguage : 'es';
  if (!i18n.isInitialized) {
    const language = detectLanguage(fallback);
    ready = i18n.use(lazyEnglish).use(initReactI18next).init({
      resources: {
        // add-gama-alta-coleccion: los textos del módulo viven en su propio archivo.
        es: { translation: withHighEnd(es, highEndEs) },
      },
      // El español va incluido; el inglés lo trae lazyEnglish.
      partialBundledLanguages: true,
      // Sin Suspense: mientras llega el inglés se muestran los textos de respaldo (español) en vez de suspender.
      react: { useSuspense: false },
      lng: language,
      fallbackLng: fallback,
      supportedLngs: [...SUPPORTED_LANGUAGES],
      interpolation: { escapeValue: false },
      initAsync: false,
    });
    document.documentElement.lang = htmlLang(language);
    i18n.on('languageChanged', (next) => {
      document.documentElement.lang = htmlLang(next);
      storeLanguage(next);
    });
  }
  return i18n;
}

export { i18n };
