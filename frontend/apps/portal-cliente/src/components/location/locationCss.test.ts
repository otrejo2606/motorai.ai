// @vitest-environment node
import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { parseCss } from '../../testing/cssContrast';

// F18: a 360 px el botón «Indique su ubicación para ver los más cercanos» medía ≈375 px y se recortaba, porque
// white-space: nowrap le impedía partir la línea. jsdom no calcula geometría: se comprueba la regla que lo causaba.

const rules = parseCss(readFileSync(new URL('./location.css', import.meta.url), 'utf8'));
const of = (selector: string) => rules.filter((rule) => rule.selectors.includes(selector));

describe('botón «Indique su ubicación…» de la búsqueda', () => {
  it('en móvil puede partir la línea y nunca supera el ancho de su contenedor', () => {
    const base = of('.m-nearby-controls__set').filter((rule) => rule.media === null);
    expect(base.length).toBeGreaterThan(0);
    const merged = new Map(base.flatMap((rule) => [...rule.declarations]));
    expect(merged.get('white-space')).not.toBe('nowrap');
    expect(merged.get('max-width')).toBe('100%');
  });

  it('solo se mantiene en una línea desde el ancho de escritorio', () => {
    const nowrap = of('.m-nearby-controls__set').filter((rule) => rule.declarations.get('white-space') === 'nowrap');
    for (const rule of nowrap) expect(rule.media).toMatch(/min-width:\s*960px/);
  });
});
