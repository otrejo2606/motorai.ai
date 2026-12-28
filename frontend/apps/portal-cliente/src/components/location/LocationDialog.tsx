import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { geoApi, useApiClient, useGeoPlaces, type GeoPlace } from '@motoria/api';
import {
  Alert,
  Button,
  Dialog,
  locationLabel,
  requestBrowserPosition,
  useBuyerLocation,
  type AccountSync,
  type BrowserPositionError,
} from '@motoria/ui';
import { PlaceSelects, type PlaceValue } from './PlaceSelects';
import { placeOfCode } from './places';

type BrowserState = { kind: 'idle' } | { kind: 'locating' } | { kind: 'error'; reason: BrowserPositionError | 'LOOKUP' };

export interface LocationDialogProps {
  open: boolean;
  onClose: () => void;
}

/**
 * «Su ubicación» (add-ubicacion-cercania): usar la ubicación actual del navegador (con permiso, una sola vez) o elegir
 * provincia, cantón y distrito a mano. Antes de pedir el permiso se explica para qué se usa. La posición del navegador
 * se redondea a ~1 km, sirve para encontrar el cantón más cercano y se descarta; solo se guarda el lugar elegido.
 */
export function LocationDialog({ open, onClose }: LocationDialogProps) {
  const { t } = useTranslation();
  const client = useApiClient();
  const places = useGeoPlaces(open);
  const { location, signedIn, setLocation, clearLocation, retrySync } = useBuyerLocation();
  // La cuenta no confirmó el guardado o el borrado: el diálogo no se cierra en silencio, avisa y ofrece reintentar.
  const [accountFailure, setAccountFailure] = useState<'SAVE' | 'DELETE' | null>(null);
  const [syncing, setSyncing] = useState(false);
  /** Aplica el cambio (en el navegador es inmediato) y cierra solo si la cuenta no falló. */
  const applyAndClose = async (kind: 'SAVE' | 'DELETE', action: () => Promise<AccountSync>) => {
    setSyncing(true);
    setAccountFailure(null);
    let result: AccountSync = 'failed';
    try {
      result = await action();
    } finally {
      setSyncing(false);
    }
    if (result === 'failed') setAccountFailure(kind);
    else onClose();
  };
  const [browser, setBrowser] = useState<BrowserState>({ kind: 'idle' });
  const [manual, setManual] = useState<PlaceValue>({ province: '', cantonCode: '', districtCode: '' });

  useEffect(() => {
    if (!open) return;
    setBrowser({ kind: 'idle' });
    setManual(
      location
        ? { province: location.province, cantonCode: location.cantonCode, districtCode: location.districtCode ?? '' }
        : { province: '', cantonCode: '', districtCode: '' },
    );
  }, [open, location]);

  // Al abrir se empieza sin avisos de la vez anterior (no al cambiar la ubicación: el aviso es de ese cambio).
  useEffect(() => {
    if (open) setAccountFailure(null);
  }, [open]);

  const useBrowser = async () => {
    setBrowser({ kind: 'locating' });
    let point;
    try {
      point = await requestBrowserPosition();
    } catch (reason) {
      setBrowser({ kind: 'error', reason: reason as BrowserPositionError });
      return;
    }
    try {
      const place = await geoApi(client).nearest(point.latitude, point.longitude);
      setBrowser({ kind: 'idle' });
      await applyAndClose('SAVE', () => setLocation(place, 'BROWSER'));
    } catch {
      setBrowser({ kind: 'error', reason: 'LOOKUP' });
    }
  };

  const chosen: GeoPlace | null = placeOfCode(places.data, manual.districtCode || manual.cantonCode || null);
  const saveManual = () => {
    if (!chosen) return;
    void applyAndClose('SAVE', () => setLocation(chosen, 'MANUAL'));
  };

  return (
    <Dialog
      open={open}
      onClose={onClose}
      title={t('location.dialogTitle')}
      footer={
        <>
          {location ? (
            <Button
              variant="link"
              disabled={syncing}
              onClick={() => void applyAndClose('DELETE', clearLocation)}
            >
              {t('location.clear')}
            </Button>
          ) : null}
          <Button variant="secondary" onClick={onClose}>
            {t('common.cancel')}
          </Button>
          <Button disabled={!chosen || syncing} loading={syncing} onClick={saveManual}>
            {t('location.save')}
          </Button>
        </>
      }
    >
      <div className="m-location-dialog">
        <p>{t('location.intro')}</p>
        {accountFailure ? (
          <Alert tone="error" title={t(accountFailure === 'SAVE' ? 'location.accountSaveFailed' : 'location.accountDeleteFailed')}>
            <Button
              variant="secondary"
              loading={syncing}
              disabled={syncing}
              onClick={() => void applyAndClose(accountFailure, retrySync)}
            >
              {t('location.retryAccount')}
            </Button>
          </Alert>
        ) : null}
        {location ? (
          <p className="m-location-dialog__current">
            {t('location.current', { place: locationLabel(location, t('province.' + location.province)) })}
          </p>
        ) : null}
        <section className="m-location-dialog__browser" aria-labelledby="location-browser-title">
          <h3 id="location-browser-title" className="m-location-dialog__subtitle">
            {t('location.useCurrent')}
          </h3>
          <p className="m-field__hint">{t('location.useCurrentExplain')}</p>
          <Button variant="secondary" loading={browser.kind === 'locating'} onClick={() => void useBrowser()}>
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" aria-hidden="true">
              <circle cx="12" cy="12" r="3" />
              <path d="M12 2v3M12 19v3M2 12h3M19 12h3" />
              <circle cx="12" cy="12" r="7" />
            </svg>
            {browser.kind === 'locating' ? t('location.locating') : t('location.useCurrent')}
          </Button>
          {browser.kind === 'error' ? <Alert tone="warning">{t('location.errors.' + browser.reason)}</Alert> : null}
        </section>
        <section className="m-location-dialog__manual" aria-labelledby="location-manual-title">
          <h3 id="location-manual-title" className="m-location-dialog__subtitle">
            {t('location.manualTitle')}
          </h3>
          <div className="m-form-grid">
            <PlaceSelects value={manual} onChange={setManual} />
          </div>
        </section>
        <p className="m-field__hint">
          {signedIn ? t('location.savedAccount') : t('location.savedLocally')}{' '}
          <Link to="/ubicacion" onClick={onClose}>
            {t('location.privacyLink')}
          </Link>
        </p>
      </div>
    </Dialog>
  );
}
