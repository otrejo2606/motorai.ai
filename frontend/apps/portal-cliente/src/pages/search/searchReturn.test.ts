import { describe, expect, it } from 'vitest';
import { isSearchUrl, parseSearchReturn, searchBackHref, shouldRestoreSearchScroll, wantsScrollRestore } from './searchReturn';

describe('vuelta a la busqueda desde el detalle', () => {
  it('solo acepta rutas de la busqueda propia', () => {
    expect(isSearchUrl('/search')).toBe(true);
    expect(isSearchUrl('/search?brand=Toyota&page=2')).toBe(true);
    expect(isSearchUrl('https://evil.example/search')).toBe(false);
    expect(isSearchUrl('//evil.example')).toBe(false);
    expect(isSearchUrl('/searching')).toBe(false);
    expect(isSearchUrl(42)).toBe(false);
  });

  it('lee lo guardado y descarta valores invalidos', () => {
    expect(parseSearchReturn(JSON.stringify({ url: '/search?q=hilux', scrollY: 640 }))).toEqual({
      url: '/search?q=hilux',
      scrollY: 640,
    });
    expect(parseSearchReturn(JSON.stringify({ url: '/search', scrollY: -3 }))).toEqual({ url: '/search', scrollY: 0 });
    expect(parseSearchReturn(JSON.stringify({ url: '/admin', scrollY: 10 }))).toBeNull();
    expect(parseSearchReturn('{roto')).toBeNull();
    expect(parseSearchReturn(null)).toBeNull();
  });

  it('enlaza a la ultima busqueda o a la busqueda vacia', () => {
    expect(searchBackHref({ url: '/search?fuel=DIESEL&page=3', scrollY: 0 })).toBe('/search?fuel=DIESEL&page=3');
    expect(searchBackHref(null)).toBe('/search');
  });

  it('reconoce el estado de navegacion que pide restaurar el desplazamiento', () => {
    expect(wantsScrollRestore({ restoreSearchScroll: true })).toBe(true);
    expect(wantsScrollRestore(null)).toBe(false);
    expect(wantsScrollRestore({ restoreSearchScroll: 'yes' })).toBe(false);
  });

  it('Atrás y Adelante del navegador restauran la posición; una navegación nueva y la primera carga empiezan arriba', () => {
    expect(shouldRestoreSearchScroll(null, 'POP', 'k3x9a1')).toBe(true);
    expect(shouldRestoreSearchScroll(null, 'PUSH', 'k3x9a1')).toBe(false);
    expect(shouldRestoreSearchScroll(null, 'REPLACE', 'k3x9a1')).toBe(false);
    // Primera carga de la página (o recarga): react-router la marca con la clave «default».
    expect(shouldRestoreSearchScroll(null, 'POP', 'default', false)).toBe(false);
    // Quien entró directo a /search, abrió una ficha y vuelve con Atrás cae en esa misma entrada «default».
    expect(shouldRestoreSearchScroll(null, 'POP', 'default', true)).toBe(true);
    expect(shouldRestoreSearchScroll(null, 'PUSH', 'default', true)).toBe(false);
    // Los enlaces que lo piden siguen restaurando aunque sean una navegación nueva.
    expect(shouldRestoreSearchScroll({ restoreSearchScroll: true }, 'PUSH', 'k3x9a1')).toBe(true);
  });
});
