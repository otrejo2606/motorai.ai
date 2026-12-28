import type { TFunction } from 'i18next';
import { makeOfCode, type ListingFacets } from '@motoria/api';
import type { BreadcrumbOverride, Crumb } from '@motoria/ui';
import type { SearchState } from './searchState';

/** Nombre legible de un código del catálogo mientras llegan las facetas: «LAND-ROVER» → «Land Rover». */
export function prettyCode(code: string): string {
  return code
    .toLowerCase()
    .split(/[-_\s]+/)
    .filter(Boolean)
    .map((word) => word.charAt(0).toUpperCase() + word.slice(1))
    .join(' ');
}

/**
 * Migas de la búsqueda cuando está acotada a una sección, una marca, un modelo o una provincia (las vitrinas que
 * también tienen página para buscadores): Inicio › Comprar › Buscar › Motos, … › Buscar › Toyota › Corolla o
 * … › Buscar › Heredia. Con otros filtros (o varios a la vez) queda «Buscar»: null deja la ruta por defecto.
 */
export function searchCrumbs(
  t: TFunction,
  state: Pick<SearchState, 'category' | 'makes' | 'catalogModels' | 'provinces'>,
  facets: Pick<ListingFacets, 'makes' | 'catalogModels'> | undefined,
): BreadcrumbOverride | null {
  const steps: Crumb[] = [];
  const params = new URLSearchParams();
  const push = (label: string, key: string, value: string) => {
    if (!label) return;
    params.set(key, value);
    steps.push({ label, to: '/search?' + params.toString() });
  };
  if (state.category) push(t('search.section.' + state.category, { defaultValue: '' }), 'category', state.category);
  const make = state.makes.length === 1 ? state.makes[0] : null;
  const model =
    state.catalogModels.length === 1 && (make === null || makeOfCode(state.catalogModels[0]) === make)
      ? state.catalogModels[0]
      : null;
  const makeCode = make ?? (model ? makeOfCode(model) : null);
  if (makeCode) {
    const name = facets?.makes.find((item) => item.code === makeCode)?.name ?? prettyCode(makeCode);
    push(name, 'make', makeCode);
  }
  if (model) {
    const full = facets?.catalogModels.find((item) => item.code === model)?.name ?? null;
    const name = full ? full.replace(makeCode + '.', '') : prettyCode(model.slice(model.indexOf('.') + 1));
    params.delete('make');
    push(name, 'modelCode', model);
  }
  if (!makeCode && state.provinces.length === 1) {
    push(t('province.' + state.provinces[0]), 'province', state.provinces[0]);
  }
  if (steps.length === 0) return null;
  // El último paso es la página actual (sin enlace).
  const current = { label: steps[steps.length - 1].label };
  return {
    items: [{ label: t('crumbs.buy') }, { label: t('crumbs.search'), to: '/search' }, ...steps.slice(0, -1), current],
  };
}
