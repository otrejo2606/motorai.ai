import { useState } from 'react';
import { createPortal } from 'react-dom';
import { useTranslation } from 'react-i18next';
import { locationLabel, useBuyerLocation } from '@motoria/ui';
import { LocationDialog } from './LocationDialog';
import './location.css';

/** «Cerca de: Escazú, San José ▾» del encabezado (add-ubicacion-cercania); abre el diálogo de ubicación. */
export function LocationButton() {
  const { t } = useTranslation();
  const { location } = useBuyerLocation();
  const [open, setOpen] = useState(false);
  const place = location ? locationLabel(location, t('province.' + location.province)) : null;
  return (
    <>
      <button
        type="button"
        className="m-location-button"
        aria-haspopup="dialog"
        aria-expanded={open}
        aria-label={place ? t('location.buttonAria', { place }) : t('location.buttonEmpty')}
        onClick={() => setOpen(true)}
      >
        <svg className="m-location-button__pin" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" aria-hidden="true">
          <path d="M12 21s-7-6.2-7-11a7 7 0 0114 0c0 4.8-7 11-7 11z" />
          <circle cx="12" cy="10" r="2.5" />
        </svg>
        <span className="m-location-button__text">
          {place ? (
            <>
              <span className="m-location-button__prefix">{t('location.buttonPrefix')}</span>
              <span className="m-location-button__place">{place}</span>
            </>
          ) : (
            <span className="m-location-button__place">{t('location.buttonEmpty')}</span>
          )}
        </span>
        <span aria-hidden="true" className="m-location-button__caret">▾</span>
      </button>
      {/* Fuera del encabezado: su backdrop-filter haría que el diálogo (position: fixed) se ubique respecto a él. */}
      {createPortal(<LocationDialog open={open} onClose={() => setOpen(false)} />, document.body)}
    </>
  );
}
