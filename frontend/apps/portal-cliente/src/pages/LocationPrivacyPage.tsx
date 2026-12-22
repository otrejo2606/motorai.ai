import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Alert, Button, Card, PageTitle, locationLabel, useBuyerLocation } from '@motoria/ui';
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
  const { location, clearLocation } = useBuyerLocation();
  const [dialog, setDialog] = useState(false);
  const [cleared, setCleared] = useState(false);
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
        {cleared ? <Alert tone="success">{t('location.privacy.cleared')}</Alert> : null}
        <p>
          <Button variant="secondary" onClick={() => setDialog(true)}>
            {location ? t('location.change') : t('location.buttonEmpty')}
          </Button>{' '}
          {location ? (
            <Button
              variant="danger"
              onClick={() => {
                clearLocation();
                setCleared(true);
              }}
            >
              {t('location.clear')}
            </Button>
          ) : null}
        </p>
      </Card>
      <LocationDialog open={dialog} onClose={() => setDialog(false)} />
    </>
  );
}
