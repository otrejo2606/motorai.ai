import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Alert, Button, Card, PageTitle, locationLabel, useBuyerLocation, type AccountSync } from '@motoria/ui';
import { usePageMeta } from '../seo';
import { LocationDialog } from '../components/location/LocationDialog';
import '../components/location/location.css';

/**
 * «Su ubicación en Motoria» (add-ubicacion-cercania): para qué se usa la ubicación, qué se guarda y cómo borrarla.
 * Pública; enlazada desde el diálogo de ubicación y desde Consentimientos.
 */
export function LocationPrivacyPage() {
  const { t } = useTranslation();
  usePageMeta({ title: t('location.privacy.title'), description: t('location.privacy.intro'), canonicalPath: '/ubicacion' });
  const { location, pendingSync, clearLocation, retrySync } = useBuyerLocation();
  const [dialog, setDialog] = useState(false);
  // Resultado del último borrado pedido aquí: el mensaje de éxito completo solo se muestra con la confirmación del
  // servidor ('synced'); sin sesión ('local') se habla solo del navegador. Un fallo queda en pendingSync.
  const [cleared, setCleared] = useState<AccountSync | null>(null);
  const [working, setWorking] = useState(false);
  const run = async (action: () => Promise<AccountSync>, isClear: boolean) => {
    setWorking(true);
    if (isClear) setCleared(null);
    try {
      const result = await action();
      if (isClear) setCleared(result);
    } finally {
      setWorking(false);
    }
  };
  const points = ['use', 'browser', 'stored', 'listings', 'noTracking', 'delete'] as const;
  return (
    <>
      <PageTitle subtitle={t('location.privacy.intro')}>{t('location.privacy.title')}</PageTitle>
      <Card>
        <ul className="m-location-privacy">
          {points.map((point) => (
            <li key={point}>{t('location.privacy.points.' + point)}</li>
          ))}
        </ul>
      </Card>
      <Card title={t('location.privacy.yours')}>
        {location ? (
          <p>{t('location.current', { place: locationLabel(location, t('province.' + location.province)) })}</p>
        ) : (
          <p>{t('location.privacy.none')}</p>
        )}
        <div aria-live="polite">
          {working ? <p role="status">{t('location.privacy.clearing')}</p> : null}
          {!working && pendingSync === null && cleared === 'synced' ? (
            <Alert tone="success">{t('location.privacy.cleared')}</Alert>
          ) : null}
          {!working && cleared === 'local' ? <Alert tone="success">{t('location.privacy.clearedLocal')}</Alert> : null}
        </div>
        {pendingSync === 'DELETE' ? (
          <Alert tone="error" title={t('location.privacy.clearedBrowserOnly')}>
            <Button variant="secondary" loading={working} disabled={working} onClick={() => void run(retrySync, true)}>
              {t('location.privacy.retryDelete')}
            </Button>
          </Alert>
        ) : null}
        {pendingSync === 'SAVE' ? (
          <Alert tone="warning" title={t('location.privacy.saveFailed')}>
            <Button variant="secondary" loading={working} disabled={working} onClick={() => void run(retrySync, false)}>
              {t('location.privacy.retrySave')}
            </Button>
          </Alert>
        ) : null}
        <p>
          <Button variant="secondary" onClick={() => setDialog(true)}>
            {location ? t('location.change') : t('location.buttonEmpty')}
          </Button>{' '}
          {location ? (
            <Button variant="danger" loading={working} disabled={working} onClick={() => void run(clearLocation, true)}>
              {t('location.clear')}
            </Button>
          ) : null}
        </p>
      </Card>
      <LocationDialog open={dialog} onClose={() => setDialog(false)} />
    </>
  );
}
