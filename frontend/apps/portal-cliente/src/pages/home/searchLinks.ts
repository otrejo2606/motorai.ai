import type { Currency } from '@motoria/api';
import { emptySearch, serializeSearch, type SearchState } from '../search/searchState';

/** Enlace a la busqueda con el estado dado: la misma URL que produce la pagina de busqueda. */
export function searchHref(patch: Partial<SearchState>, currency: Currency): string {
  const params = serializeSearch({ ...emptySearch(currency), ...patch }, currency).toString();
  return params ? '/search?' + params : '/search';
}
