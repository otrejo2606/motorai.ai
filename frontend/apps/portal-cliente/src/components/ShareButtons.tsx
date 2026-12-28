import { useEffect, useRef, useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { buildShareLinks, listingShareUrl } from './share';
import './share-buttons.css';

function Icon({ children }: { children: ReactNode }) {
  return (
    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" focusable="false">
      {children}
    </svg>
  );
}

const SHARE_ICON = (
  <Icon>
    <circle cx="18" cy="5" r="2.5" />
    <circle cx="6" cy="12" r="2.5" />
    <circle cx="18" cy="19" r="2.5" />
    <path d="M8.2 10.8l7.6-4.4M8.2 13.2l7.6 4.4" />
  </Icon>
);

const WHATSAPP_ICON = (
  <Icon>
    <path d="M4 20l1.3-3.9A8 8 0 1 1 8 18.8z" />
    <path d="M9 8.5c0 3.5 2.7 6.5 6.5 6.5l1-1.6-2-1-1 .9c-1.1-.5-2-1.4-2.6-2.6l.9-1-1-2z" />
  </Icon>
);

const FACEBOOK_ICON = (
  <Icon>
    <path d="M14 8h2.5V4.5H14A3.5 3.5 0 0 0 10.5 8v2.5H8V14h2.5v6.5H14V14h2.5l.5-3.5h-3V8.6c0-.3.3-.6.6-.6z" />
  </Icon>
);

const LINK_ICON = (
  <Icon>
    <path d="M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1" />
    <path d="M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1" />
  </Icon>
);

const CHECK_ICON = (
  <Icon>
    <path d="M5 12.5l4.5 4.5L19 7.5" />
  </Icon>
);

type CopyState = 'idle' | 'copied' | 'failed';

export interface ShareButtonsProps {
  listingId: string;
  title: string;
  /** Origen del portal; por defecto window.location.origin. */
  origin?: string;
}

/**
 * Compartir un anuncio (add-promocion-redes, design D1): menu nativo si el navegador lo ofrece (en el telefono incluye
 * Instagram y TikTok), WhatsApp, Facebook y copiar el enlace. Los enlaces externos abren en otra pestana sin opener.
 */
export function ShareButtons({ listingId, title, origin }: ShareButtonsProps) {
  const { t } = useTranslation();
  const [copy, setCopy] = useState<CopyState>('idle');
  const timer = useRef<number | undefined>(undefined);
  const url = listingShareUrl(origin ?? window.location.origin, listingId);
  const links = buildShareLinks(title, url);
  const canShare = typeof navigator !== 'undefined' && typeof navigator.share === 'function';

  useEffect(() => () => window.clearTimeout(timer.current), []);

  const flash = (next: CopyState) => {
    setCopy(next);
    window.clearTimeout(timer.current);
    timer.current = window.setTimeout(() => setCopy('idle'), 2500);
  };

  const copyLink = async () => {
    try {
      await navigator.clipboard.writeText(url);
      flash('copied');
    } catch {
      flash('failed');
    }
  };

  const nativeShare = async () => {
    try {
      await navigator.share({ title, text: title, url });
    } catch {
      // La persona cerro el menu o el navegador lo rechazo: no hay nada que avisar.
    }
  };

  return (
    <section className="m-share" aria-label={t('share.label')}>
      <h2 className="m-share__title">{t('share.title')}</h2>
      <ul className="m-share__list">
        {canShare ? (
          <li>
            <button type="button" className="m-share__btn m-share__btn--native" onClick={() => void nativeShare()}>
              {SHARE_ICON}
              <span>{t('share.native')}</span>
            </button>
          </li>
        ) : null}
        <li>
          <a
            className="m-share__btn m-share__btn--whatsapp"
            href={links.whatsapp}
            target="_blank"
            rel="noopener noreferrer"
            aria-label={t('share.whatsappLabel')}
          >
            {WHATSAPP_ICON}
            <span>{t('share.whatsapp')}</span>
          </a>
        </li>
        <li>
          <a
            className="m-share__btn m-share__btn--facebook"
            href={links.facebook}
            target="_blank"
            rel="noopener noreferrer"
            aria-label={t('share.facebookLabel')}
          >
            {FACEBOOK_ICON}
            <span>{t('share.facebook')}</span>
          </a>
        </li>
        <li>
          <button
            type="button"
            className={'m-share__btn' + (copy === 'copied' ? ' m-share__btn--done' : '')}
            onClick={() => void copyLink()}
          >
            {copy === 'copied' ? CHECK_ICON : LINK_ICON}
            <span>{copy === 'copied' ? t('share.copied') : t('share.copy')}</span>
          </button>
        </li>
      </ul>
      <p className="m-share__status" role="status" aria-live="polite">
        {copy === 'copied' ? t('share.copied') : copy === 'failed' ? t('share.copyFailed') : ''}
      </p>
    </section>
  );
}
