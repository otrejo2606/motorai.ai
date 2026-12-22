import { useEffect } from 'react';
import { useTranslation } from 'react-i18next';

export interface ToastMessage {
  /** Cambia con cada aviso nuevo (reinicia el temporizador). */
  key: number;
  text: string;
  note?: string;
  onUndo?: () => void;
}

export const TOAST_TIMEOUT_MS = 7000;

/** Aviso breve abajo al centro (role="status"), con «Deshacer» opcional; se cierra solo. */
export function SearchToast({ toast, onDismiss }: { toast: ToastMessage | null; onDismiss: () => void }) {
  const { t } = useTranslation();
  useEffect(() => {
    if (!toast) return undefined;
    const timer = window.setTimeout(onDismiss, TOAST_TIMEOUT_MS);
    return () => window.clearTimeout(timer);
  }, [toast, onDismiss]);
  return (
    <div className="m-search-toast-region" role="status" aria-live="polite">
      {toast ? (
        <div className="m-search-toast" key={toast.key}>
          <span>
            {toast.text}
            {toast.note ? <span className="m-search-toast__note"> {toast.note}</span> : null}
          </span>
          {toast.onUndo ? (
            <button
              type="button"
              className="m-search-toast__undo"
              onClick={() => {
                toast.onUndo?.();
                onDismiss();
              }}
            >
              {t('searchSplit.undo')}
            </button>
          ) : null}
          <button type="button" className="m-search-toast__close" aria-label={t('searchSplit.dismiss')} onClick={onDismiss}>
            <span aria-hidden="true">×</span>
          </button>
        </div>
      ) : null}
    </div>
  );
}
