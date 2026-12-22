import { useTranslation } from 'react-i18next';
import { useListingTive, type Uuid } from '@motoria/api';
import { TiveCardView } from '@motoria/ui';

/**
 * Revision tecnica verificada con la tarjeta TIVE de DEKRA en la ficha del anuncio (add-lectura-tive-dekra). Solo la
 * tarjeta confirmada por Motoria; sin placa, VIN ni numero de tarjeta, y sin logos de terceros.
 */
export function ListingTiveSection({ listingId }: { listingId: Uuid }) {
  const { t } = useTranslation();
  const tive = useListingTive(listingId);
  const card = tive.data?.verified;
  if (!card) return null;
  return (
    <section className="m-listing-section" aria-labelledby="listing-tive-title">
      <h2 id="listing-tive-title">{t('tive.listing.title')}</h2>
      <p>{t('tive.listing.verified')}</p>
      <TiveCardView card={card} />
    </section>
  );
}
