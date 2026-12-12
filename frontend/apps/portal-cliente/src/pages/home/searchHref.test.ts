import { describe, expect, it } from 'vitest';
import { searchHref } from './searchLinks';

describe('searchHref', () => {
  it('sin filtros lleva a /search', () => {
    expect(searchHref({}, 'CRC')).toBe('/search');
  });

  it('serializa con los mismos parametros que la busqueda', () => {
    const href = searchHref({ q: 'hilux', brands: ['Toyota'], bodyTypes: ['PICKUP'], certified: true, maxPrice: 12000000 }, 'CRC');
    const params = new URLSearchParams(href.split('?')[1]);
    expect(href.startsWith('/search?')).toBe(true);
    expect(params.get('q')).toBe('hilux');
    expect(params.get('brand')).toBe('Toyota');
    expect(params.get('bodyType')).toBe('PICKUP');
    expect(params.get('certified')).toBe('true');
    expect(params.get('maxPrice')).toBe('12000000');
  });
});
