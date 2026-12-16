import { useTranslation } from 'react-i18next';
import type { ListingPublication } from '@motoria/api';
import { Alert } from '@motoria/ui';

/**
 * Estado de la publicacion pagada y de la consulta al Registro Nacional (add-publicacion-pagada).
 * Solo lo ve el vendedor: el registro confirma datos y titularidad, nunca impide publicar.
 */
export function PublicationStatusCard({ publication }: { publication: ListingPublication }) {
  const { t } = useTranslation();
  if (publication.fee != null && !publication.paid) {
    return publication.awaitingPayment ? <Alert tone="warning" title={t('listing.registryCheck.awaitingPayment')} /> : null;
  }
  if (publication.registryCheck === 'NOT_REQUESTED') {
    return null;
  }
  const ownershipTone = publication.sellerOwnership === 'MATCH' ? 'success' : 'warning';
  return (
    <section aria-labelledby="registry-check-title">
      <h2 id="registry-check-title">{t('listing.registryCheck.title')}</h2>
      {publication.registryCheck === 'DONE' && publication.sellerOwnership ? (
        <Alert tone={ownershipTone} title={t('listing.registryCheck.ownership.' + publication.sellerOwnership)} />
      ) : (
        <p>{t('listing.registryCheck.status.' + publication.registryCheck)}</p>
      )}
      {publication.corrections.length > 0 ? (
        <p>
          {t('listing.registryCheck.corrected', {
            fields: publication.corrections.map((field) => t('listing.registryCheck.field.' + field)).join(', '),
          })}
        </p>
      ) : null}
    </section>
  );
}
