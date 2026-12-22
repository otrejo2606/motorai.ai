import { Link, useLocation } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useOpenSellerWhatsapp } from './ContactButtons';
import { ErrorAlert, useFormat } from '@motoria/ui';
import { appConfig } from '../config';
import {
  FROM_SEARCH_STATE,
  RESTORE_SCROLL_STATE,
  cameFromSearch,
  readSearchResults,
  resultPosition,
  searchBackHref,
} from '../pages/search/searchReturn';
import './results-nav.css';

/**
 * Barra superior de la ficha cuando se llego desde una busqueda: «← N resultados» vuelve a la misma busqueda (filtros,
 * pagina y posicion exacta del desplazamiento) y «‹ Anterior · k de N · Siguiente ›» recorre los resultados de esa
 * pagina sin volver a la lista. Sin busqueda de origen devuelve null (la ficha muestra su enlace de siempre).
 */
export function ResultsNav({ listingId }: { listingId: string }) {
  const { t } = useTranslation();
  const location = useLocation();
  const format = useFormat(appConfig.currency);
  if (!cameFromSearch(location.state)) return null;
  const position = resultPosition(readSearchResults(), listingId);
  if (!position) return null;
  const state = FROM_SEARCH_STATE;
  return (
    <nav className="m-results-nav" aria-label={t('resultsNav.label')}>
      <Link className="m-results-nav__back" to={searchBackHref()} state={RESTORE_SCROLL_STATE} aria-label={t('resultsNav.backLabel')}>
        <span aria-hidden="true">← </span>
        {t('resultsNav.back', { count: position.total, value: format.number(position.total) })}
      </Link>
      <div className="m-results-nav__steps">
        {position.previousId ? (
          <Link className="m-results-nav__step" to={'/listings/' + encodeURIComponent(position.previousId)} state={state} replace>
            <span aria-hidden="true">‹ </span>
            {t('resultsNav.previous')}
          </Link>
        ) : (
          <span className="m-results-nav__step m-results-nav__step--off" aria-disabled="true">
            <span aria-hidden="true">‹ </span>
            {t('resultsNav.previous')}
          </span>
        )}
        <span className="m-results-nav__position" aria-current="page">
          {t('resultsNav.position', { index: format.number(position.index), total: format.number(position.total) })}
        </span>
        {position.nextId ? (
          <Link className="m-results-nav__step" to={'/listings/' + encodeURIComponent(position.nextId)} state={state} replace>
            {t('resultsNav.next')}
            <span aria-hidden="true"> ›</span>
          </Link>
        ) : (
          <span className="m-results-nav__step m-results-nav__step--off" aria-disabled="true">
            {t('resultsNav.next')}
            <span aria-hidden="true"> ›</span>
          </span>
        )}
      </div>
    </nav>
  );
}

/**
 * Barra fija al pie de la ficha en el celular: el precio y UNA acción, «Contactar» (WhatsApp del vendedor o, si atiende
 * por cita, el bloque de citas). El financiamiento queda en el panel de precio, justo debajo de las fotos.
 */
export function MobileListingActions({
  listingId,
  sellerWhatsapp,
  priceText,
}: {
  listingId: string;
  sellerWhatsapp: boolean;
  priceText: string;
}) {
  const { t } = useTranslation();
  const { open, whatsapp } = useOpenSellerWhatsapp(listingId);
  return (
    <div className="m-listing-actionbar" role="region" aria-label={t('resultsNav.actionsLabel')}>
      {whatsapp.error ? (
        <div className="m-listing-actionbar__error">
          <ErrorAlert error={whatsapp.error} />
        </div>
      ) : null}
      <p className="m-listing-actionbar__price">
        <span>{t('ronda2.aside.mobilePrice')}</span>
        <strong>{priceText}</strong>
      </p>
      {sellerWhatsapp ? (
        <button type="button" className="m-listing-actionbar__btn" onClick={open} disabled={whatsapp.isPending}>
          {t('resultsNav.contact')}
        </button>
      ) : (
        <a className="m-listing-actionbar__btn" href="#agendar">
          {t('resultsNav.contact')}
        </a>
      )}
    </div>
  );
}
