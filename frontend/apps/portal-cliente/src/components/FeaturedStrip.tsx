import { useTranslation } from 'react-i18next';
import { useFeaturedListings } from '@motoria/api';
import { ListingCard } from './ListingCard';
import './featured-strip.css';

/**
 * Franja de destacados pagados (add-promocion-redes, design D2): GET /listings/featured en orden aleatorio. Se rotula
 * como espacio pagado y no toca el orden de los resultados. Sin destacados o con error, no se muestra nada.
 */
export function FeaturedStrip({
  id,
  limit = 8,
  compact = false,
  wrapperClassName,
}: {
  id: string;
  limit?: number;
  compact?: boolean;
  /** Clase del contenedor externo (solo se pinta si hay destacados). */
  wrapperClassName?: string;
}) {
  const { t } = useTranslation();
  const featured = useFeaturedListings(limit);
  const items = featured.data ?? [];
  if (featured.isError || items.length === 0) return null;
  const strip = (
    <section className={'m-featured' + (compact ? ' m-featured--compact' : '')} aria-labelledby={id}>
      <div className="m-featured__header">
        <h2 id={id} className="m-featured__title">
          <svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true" focusable="false">
            <path d="M12 3l2.7 5.6 6.1.8-4.5 4.2 1.1 6.1L12 16.8 6.6 19.7l1.1-6.1-4.5-4.2 6.1-.8z" />
          </svg>
          {t('featured.title')}
        </h2>
        <p className="m-featured__note">{t('featured.paidNote')}</p>
      </div>
      <div className="m-featured__list">
        {items.map((listing) => (
          <ListingCard key={listing.id} listing={listing} />
        ))}
      </div>
    </section>
  );
  return wrapperClassName ? <div className={wrapperClassName}>{strip}</div> : strip;
}
