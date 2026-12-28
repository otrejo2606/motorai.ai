import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useListingTive, type Uuid } from '@motoria/api';
import { Badge, Card, TiveCardView } from '@motoria/ui';

/** Tarjeta TIVE del anuncio en su revision (add-lectura-tive-dekra): la confirmada y la pendiente, con enlace. */
export function ListingTiveCard({ listingId }: { listingId: Uuid }) {
  const { t } = useTranslation();
  const tive = useListingTive(listingId);
  const verified = tive.data?.verified;
  const pending = tive.data?.pending;
  if (!verified && !pending) return null;
  return (
    <Card title={t('tive.listing.title')}>
      {pending ? (
        <p>
          <Badge tone="warning">{t('tive.status.PENDING_REVIEW')}</Badge>{' '}
          <Link to={'/tive-cards/' + encodeURIComponent(pending.id)}>{t('tive.bo.reviewLink')}</Link>
        </p>
      ) : null}
      {verified ? (
        <>
          <p>
            <Link to={'/tive-cards/' + encodeURIComponent(verified.id)}>{t('tive.bo.reviewLink')}</Link>
          </p>
          <TiveCardView card={verified} identity />
        </>
      ) : null}
    </Card>
  );
}
