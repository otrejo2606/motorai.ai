import { useTranslation } from 'react-i18next';
import { useListingWarranty, type Uuid } from '@motoria/api';
import { Badge, useFormat } from '@motoria/ui';
import './coverage.css';

/**
 * Sello de garantia del anuncio (add-respaldo-aliados, design D12): solo con una garantia realmente activa (contrato con
 * numero, inicio y canal de reclamos, dentro de su vigencia). Ya no existe «Se vende con garantía».
 */
export function ListingWarrantyBadge({ listingId }: { listingId: Uuid }) {
  const { t } = useTranslation();
  const format = useFormat('USD');
  const warranty = useListingWarranty(listingId);
  const data = warranty.data;
  if (!data || !data.active) return null;
  if (!data.endsAt || Date.parse(data.endsAt) <= Date.now()) return null;
  const components = data.components.map((component) => t('coverage.component.' + component)).join(', ');
  return (
    <div className="m-coverage-badge">
      <Badge tone="success">{t('coverage.badge.label')}</Badge>
      <p>{t('coverage.badge.body', { components, date: format.date(data.endsAt) })}</p>
      <p className="m-field__hint">{t('coverage.badge.terms')}</p>
    </div>
  );
}
