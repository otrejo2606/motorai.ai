import { useEffect, useId, useRef, type KeyboardEvent as ReactKeyboardEvent, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';

const FOCUSABLE =
  'button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), a[href], [tabindex]:not([tabindex="-1"])';

export interface DialogProps {
  open: boolean;
  title: ReactNode;
  onClose: () => void;
  children: ReactNode;
  /** Botones al pie (por ejemplo Cancelar y Confirmar). */
  footer?: ReactNode;
  /** «wide» para contenido tabular (por ejemplo la tabla de amortización). */
  size?: 'default' | 'wide';
}

/**
 * Dialogo modal (add-captacion-mercado), con el mismo manejo de foco que la hoja de filtros de la busqueda: el foco
 * entra al dialogo, queda atrapado con Tab, Escape cierra y al cerrar vuelve al elemento que lo abrio.
 */
export function Dialog({ open, title, onClose, children, footer, size = 'default' }: DialogProps) {
  const { t } = useTranslation();
  const panel = useRef<HTMLDivElement>(null);
  const titleId = useId();

  useEffect(() => {
    if (!open) return undefined;
    const previous = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    const overflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    const first = panel.current?.querySelector('.m-dialog__body')?.querySelector<HTMLElement>(FOCUSABLE);
    (first ?? panel.current)?.focus();
    return () => {
      document.body.style.overflow = overflow;
      previous?.focus();
    };
  }, [open]);

  if (!open) return null;

  const onKeyDown = (event: ReactKeyboardEvent<HTMLDivElement>) => {
    if (event.key === 'Escape') {
      event.stopPropagation();
      onClose();
      return;
    }
    if (event.key !== 'Tab' || !panel.current) return;
    const focusable = Array.from(panel.current.querySelectorAll<HTMLElement>(FOCUSABLE));
    if (focusable.length === 0) return;
    const firstElement = focusable[0];
    const last = focusable[focusable.length - 1];
    if (event.shiftKey && (document.activeElement === firstElement || document.activeElement === panel.current)) {
      event.preventDefault();
      last.focus();
    } else if (!event.shiftKey && document.activeElement === last) {
      event.preventDefault();
      firstElement.focus();
    }
  };

  return (
    <div className="m-dialog" onKeyDown={onKeyDown}>
      <div className="m-dialog__backdrop" aria-hidden="true" onClick={onClose} />
      <div ref={panel} className={size === 'wide' ? 'm-dialog__panel m-dialog__panel--wide' : 'm-dialog__panel'} role="dialog" aria-modal="true" aria-labelledby={titleId} tabIndex={-1}>
        <div className="m-dialog__header">
          <h2 id={titleId} className="m-dialog__title">
            {title}
          </h2>
          <button type="button" className="m-dialog__close" onClick={onClose} aria-label={t('common.close')}>
            <span aria-hidden="true">×</span>
          </button>
        </div>
        <div className="m-dialog__body">{children}</div>
        {footer ? <div className="m-dialog__footer">{footer}</div> : null}
      </div>
    </div>
  );
}
