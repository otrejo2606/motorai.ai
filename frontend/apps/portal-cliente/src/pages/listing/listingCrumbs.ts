import type { TFunction } from 'i18next';
import type { BreadcrumbOverride } from '@motoria/ui';

/**
 * Migas de la ficha de un anuncio con su nombre real (marca, modelo y año o el título). La ruta por defecto
 * (Inicio › Comprar › Buscar › …) sale de breadcrumbs.tsx, con «Buscar» hacia la última búsqueda; los vehículos de
 * colección se ven dentro de su vitrina: Inicio › Comprar › Gama alta y colección › Colección › nombre.
 */
export function listingCrumbs(t: TFunction, name: string, collection: boolean): BreadcrumbOverride {
  if (!collection) return { current: name };
  return {
    items: [
      { label: t('crumbs.buy') },
      { label: t('crumbs.highEnd'), to: '/gama-alta' },
      { label: t('crumbs.collection'), to: '/gama-alta?seccion=coleccion' },
      { label: name },
    ],
  };
}
