import { Link, useInRouterContext } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import './safety-tips.css';

/** Página con los consejos completos. */
export const SAFETY_TIPS_PATH = '/consejos-seguridad';

/** Orden de los consejos en la página (claves de safety.tips.*). */
export const SAFETY_TIPS = ['payAfter', 'verify', 'codes', 'owner', 'meet', 'price', 'channel', 'report'] as const;

function ShieldIcon() {
  return (
    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinejoin="round" aria-hidden="true" focusable="false">
      <path d="M12 3l7 3v6c0 4.5-3 7.7-7 9-4-1.3-7-4.5-7-9V6l7-3z" />
      <path d="M9 12l2 2 4-4" strokeLinecap="round" />
    </svg>
  );
}

/**
 * Consejo corto de seguridad junto a «Contactar al vendedor» (ficha del anuncio y panel de la búsqueda), con enlace a
 * la página de consejos. Fuera de un router (pruebas aisladas) el enlace es un <a> normal.
 */
export function SafetyTipsNote({ compact = false }: { compact?: boolean }) {
  const { t } = useTranslation();
  const inRouter = useInRouterContext();
  return (
    <aside className={'m-safety-note' + (compact ? ' m-safety-note--compact' : '')} aria-label={t('safety.title')}>
      <ShieldIcon />
      <p>
        <strong>{t('safety.title')}.</strong> {t('safety.short')}{' '}
        {inRouter ? (
          <Link to={SAFETY_TIPS_PATH}>{t('safety.link')}</Link>
        ) : (
          <a href={SAFETY_TIPS_PATH}>{t('safety.link')}</a>
        )}
      </p>
    </aside>
  );
}
