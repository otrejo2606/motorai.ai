import {
  useEffect,
  useId,
  useRef,
  type KeyboardEvent as ReactKeyboardEvent,
  type TouchEvent as ReactTouchEvent,
} from 'react';
import { createPortal } from 'react-dom';
import { useTranslation } from 'react-i18next';
import './photo-lightbox.css';

const FOCUSABLE = 'button:not([disabled]), a[href], [tabindex]:not([tabindex="-1"])';
/** Desplazamiento horizontal minimo (px) para contar un deslizamiento como cambio de foto. */
const SWIPE_MIN = 48;

export interface LightboxPhoto {
  src: string;
  caption: string;
}

/** Indice circular: despues de la ultima foto viene la primera y antes de la primera, la ultima. */
export function wrapIndex(index: number, total: number): number {
  if (total <= 0) return 0;
  return ((index % total) + total) % total;
}

/** -1 (anterior), 1 (siguiente) o 0 si el gesto no es un deslizamiento horizontal claro. */
export function swipeStep(dx: number, dy: number): -1 | 0 | 1 {
  if (Math.abs(dx) < SWIPE_MIN || Math.abs(dx) <= Math.abs(dy)) return 0;
  return dx < 0 ? 1 : -1;
}

export interface PhotoLightboxProps {
  photos: LightboxPhoto[];
  /** Foto abierta; null con el visor cerrado. */
  index: number | null;
  /** Nombre del vehiculo, para el rotulo del visor. */
  name: string;
  onChange: (index: number) => void;
  onClose: () => void;
}

/**
 * Visor de fotos a pantalla completa: el foco entra y queda atrapado, Escape cierra y el foco vuelve a la miniatura
 * que lo abrio, el fondo no se desplaza; flechas del teclado, botones y deslizamiento para cambiar de foto.
 */
export function PhotoLightbox({ photos, index, name, onChange, onClose }: PhotoLightboxProps) {
  const { t } = useTranslation();
  const root = useRef<HTMLDivElement>(null);
  const closeButton = useRef<HTMLButtonElement>(null);
  const touchStart = useRef<{ x: number; y: number } | null>(null);
  const hintId = useId();
  const open = index !== null && photos.length > 0;

  useEffect(() => {
    if (!open) return undefined;
    const previous = document.activeElement instanceof HTMLElement ? document.activeElement : null;
    const overflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    closeButton.current?.focus();
    return () => {
      document.body.style.overflow = overflow;
      previous?.focus();
    };
  }, [open]);

  if (!open || index === null) return null;

  const total = photos.length;
  const current = wrapIndex(index, total);
  const photo = photos[current];
  const go = (step: number) => onChange(wrapIndex(current + step, total));

  const onKeyDown = (event: ReactKeyboardEvent<HTMLDivElement>) => {
    if (event.key === 'Escape') {
      event.stopPropagation();
      onClose();
      return;
    }
    if (event.key === 'ArrowLeft' || event.key === 'ArrowRight') {
      event.preventDefault();
      if (total > 1) go(event.key === 'ArrowLeft' ? -1 : 1);
      return;
    }
    if (event.key !== 'Tab' || !root.current) return;
    const focusable = Array.from(root.current.querySelectorAll<HTMLElement>(FOCUSABLE));
    if (focusable.length === 0) return;
    const first = focusable[0];
    const last = focusable[focusable.length - 1];
    if (event.shiftKey && (document.activeElement === first || document.activeElement === root.current)) {
      event.preventDefault();
      last.focus();
    } else if (!event.shiftKey && document.activeElement === last) {
      event.preventDefault();
      first.focus();
    }
  };

  const onTouchStart = (event: ReactTouchEvent) => {
    const touch = event.touches[0];
    touchStart.current = touch ? { x: touch.clientX, y: touch.clientY } : null;
  };
  const onTouchEnd = (event: ReactTouchEvent) => {
    const start = touchStart.current;
    const touch = event.changedTouches[0];
    touchStart.current = null;
    if (!start || !touch || total < 2) return;
    const step = swipeStep(touch.clientX - start.x, touch.clientY - start.y);
    if (step !== 0) go(step);
  };

  return createPortal(
    <div
      ref={root}
      className="m-lightbox"
      role="dialog"
      aria-modal="true"
      aria-label={t('listing.gallery.viewerLabel', { name })}
      aria-describedby={total > 1 ? hintId : undefined}
      tabIndex={-1}
      onKeyDown={onKeyDown}
    >
      <div className="m-lightbox__bar">
        <p className="m-lightbox__counter" aria-hidden="true">
          {current + 1} / {total}
        </p>
        <p className="m-visually-hidden" aria-live="polite">
          {t('listing.gallery.counter', { current: current + 1, total, label: photo.caption })}
        </p>
        {total > 1 ? (
          <p id={hintId} className="m-visually-hidden">
            {t('listing.gallery.hint')}
          </p>
        ) : null}
        <button
          ref={closeButton}
          type="button"
          className="m-lightbox__btn m-lightbox__close"
          onClick={onClose}
          aria-label={t('listing.gallery.close')}
        >
          <span aria-hidden="true">×</span>
        </button>
      </div>
      <figure className="m-lightbox__stage" onTouchStart={onTouchStart} onTouchEnd={onTouchEnd}>
        <img key={photo.src} className="m-lightbox__img" src={photo.src} alt={photo.caption} />
        <figcaption className="m-lightbox__caption">{photo.caption}</figcaption>
      </figure>
      {total > 1 ? (
        <>
          <button
            type="button"
            className="m-lightbox__btn m-lightbox__nav m-lightbox__nav--prev"
            onClick={() => go(-1)}
            aria-label={t('listing.gallery.previous')}
          >
            <span aria-hidden="true">‹</span>
          </button>
          <button
            type="button"
            className="m-lightbox__btn m-lightbox__nav m-lightbox__nav--next"
            onClick={() => go(1)}
            aria-label={t('listing.gallery.next')}
          >
            <span aria-hidden="true">›</span>
          </button>
        </>
      ) : null}
    </div>,
    document.body,
  );
}
