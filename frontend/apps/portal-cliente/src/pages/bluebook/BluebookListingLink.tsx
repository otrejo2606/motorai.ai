import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { bluebookPath, catalogSlug } from '@motoria/api';

/**
 * Enlace pequeño de la ficha del anuncio a la guía de precios de su modelo y año (add-bluebook). La marca y el modelo
 * del anuncio se convierten al mismo slug con que el backend agrupa los anuncios sin código de catálogo; si el texto
 * no deja un slug, no hay enlace.
 */
export function BluebookListingLink({ brand, model, modelYear }: { brand: string | null; model: string | null; modelYear: number | null }) {
  const { t } = useTranslation();
  const make = catalogSlug(brand);
  const modelSlug = catalogSlug(model);
  const path = make && modelSlug ? bluebookPath(make, make + '.' + modelSlug, modelYear) : null;
  if (!path) return null;
  return (
    <p style={{ margin: '4px 0 0', fontSize: '0.875rem' }}>
      <Link to={path}>{t('bluebook.listingLink')}</Link>
    </p>
  );
}
