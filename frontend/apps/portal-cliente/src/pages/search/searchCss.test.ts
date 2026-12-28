// @vitest-environment node
import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { parseCss } from '../../testing/cssContrast';

// Reglas de search.css que jsdom no puede medir. La geometría real (primera tarjeta a 360 px) se midió con Chrome.

const rules = parseCss(readFileSync(new URL('./search.css', import.meta.url), 'utf8'));
const mobile = (selector: string) =>
  new Map(
    rules
      .filter((rule) => rule.media !== null && /max-width:\s*959px/.test(rule.media) && rule.selectors.includes(selector))
      .flatMap((rule) => [...rule.declarations]),
  );
const base = (selector: string) =>
  new Map(rules.filter((rule) => rule.media === null && rule.selectors.includes(selector)).flatMap((rule) => [...rule.declarations]));

describe('search.css', () => {
  it('las filas de chips horizontales del móvil llevan una pista de desplazamiento (borde final difuminado)', () => {
    const quick = mobile('.m-search-quick');
    expect(quick.get('overflow-x')).toBe('auto');
    expect(quick.get('mask-image')).toMatch(/linear-gradient\(to right/);
    expect(quick.get('-webkit-mask-image')).toBe(quick.get('mask-image'));
    // Espacio al final: el último chip sale completo de la zona difuminada al llegar al tope.
    expect(quick.get('padding-inline-end')).toBeTruthy();
  });

  it('conserva el arreglo de los deslizadores: encabezado de filtros de alto fijo, y el anclaje de desplazamiento activo (lo usa «volver a la búsqueda»)', () => {
    expect(base('.m-search-layout').get('overflow-anchor')).toBeUndefined();
    expect(base('.m-search-aside__header').get('min-height')).toBe('44px');
  });

  it('en móvil los controles del encabezado siguen midiendo al menos 44 px de alto', () => {
    expect(base('.m-search-open').get('min-height')).toBe('44px');
    expect(base('.m-search-link').get('min-height')).toBe('44px');
    expect(base('.m-search-sort .m-input').get('min-height')).toBe('44px');
  });
});
