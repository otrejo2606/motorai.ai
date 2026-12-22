import { useTranslation } from 'react-i18next';
import type { ListingDetail } from '@motoria/api';
import { Alert, AttributeList, Button, useBlockedReason } from '@motoria/ui';
import { registryDifferences, registryState } from './registrySummary';
import type { SellStep } from './wizard';

const TONE = { verified: 'success', differences: 'warning', inReview: 'info', rejected: 'error', pending: 'info' } as const;

/**
 * El resultado del Registro Nacional en un solo bloque: «Verificado» o «Hay diferencias: revise», con el detalle
 * plegable. La consulta, el informe PDF de contingencia y su revision siguen siendo los mismos pasos; aqui solo se
 * resume en que quedaron y se ofrece volver a ellos.
 */
export function RegistrySummary({ listing, go }: { listing: ListingDetail; go: (step: SellStep) => void }) {
  const { t } = useTranslation();
  const blockedReason = useBlockedReason();
  const state = registryState(listing);
  const differences = registryDifferences(listing);
  const vehicle = listing.vehicle;
  const attributes = vehicle && vehicle.registryDataVisible !== false ? vehicle.attributes : [];

  return (
    <Alert tone={TONE[state]} title={t('sell.registrySummary.' + state + 'Title')}>
      <p>{t('sell.registrySummary.' + state + 'Body')}</p>
      {differences.length > 0 ? (
        <ul>
          {differences.map((difference) => (
            <li key={difference.field}>
              {t('sell.registrySummary.difference.' + difference.field, {
                declared: difference.declared,
                registry: difference.registry,
              })}
            </li>
          ))}
        </ul>
      ) : null}
      {differences.length > 0 ? <p>{t('sell.registrySummary.differenceHint')}</p> : null}
      {vehicle?.transferBlocked ? (
        <p>
          {t('sell.vehicle.blockedBody')}
          {vehicle.transferBlockedReason ? ' ' + blockedReason(vehicle.transferBlockedReason) : ''}
        </p>
      ) : null}
      {attributes.length > 0 ? (
        <details>
          <summary>{t('sell.registrySummary.detail')}</summary>
          <AttributeList attributes={attributes} showSource />
        </details>
      ) : null}
      <div className="m-actions">
        {state === 'verified' || state === 'differences' ? (
          <Button variant="secondary" onClick={() => go('vehicle')}>
            {t('sell.registrySummary.openSheet')}
          </Button>
        ) : null}
        {state === 'inReview' || state === 'rejected' ? (
          <Button variant="secondary" onClick={() => go('status')}>
            {t('sell.vehicle.goToStatus')}
          </Button>
        ) : null}
        {differences.length > 0 && (listing.status === 'DRAFT' || listing.status === 'REJECTED') ? (
          <Button variant="secondary" onClick={() => go('data')}>
            {t('sell.registrySummary.fixData')}
          </Button>
        ) : null}
      </div>
    </Alert>
  );
}
