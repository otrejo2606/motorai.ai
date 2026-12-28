// @vitest-environment node
import { describe, expect, it } from 'vitest';
import { readFileSync } from 'node:fs';
import { contrastRatio, declarationsOf, parseCss, resolveColor, type CssRule, type Theme } from './testing/cssContrast';

// F17 (WCAG 2.2, 1.4.3): el texto jade sobre su fondo jade claro daba ≈4,24:1 en etiquetas de 11 px. Estas pruebas
// calculan el contraste con los colores de las hojas reales, en claro y en oscuro, para los pares «jade sobre jade
// claro» del portal. Mínimo AA para texto normal: 4,5:1.

const AA = 4.5;
const read = (path: string) => readFileSync(new URL(path, import.meta.url), 'utf8');
const tokensCss = read('../../../packages/ui/src/styles.css');
const serviciosCss = read('./pages/servicios/servicios.css');
const accesoriosCss = read('./pages/accesorios/accesorios.css');
const listingCardCss = read('./components/listing-card.css');
const shareCss = read('./components/share-buttons.css');
const marketCss = read('./pages/market/market.css');
const notaryCaseCss = read('./pages/notary-case/notaryCase.css');
const tokens = parseCss(tokensCss);

/** Variables vigentes: tokens de :root y, encima, las del contenedor de la página (por ejemplo .m-svc). */
function environment(theme: Theme, sheet: CssRule[], scopes: string[]): Map<string, string> {
  const env = declarationsOf(tokens, ':root', theme);
  for (const scope of scopes) declarationsOf(sheet, scope, theme).forEach((value, name) => env.set(name, value));
  return env;
}

interface Pair {
  name: string;
  css: string;
  /** Contenedores que definen variables locales. */
  scopes?: string[];
  /** Selector que fija el color del texto y selector que fija el fondo. */
  text: string;
  background: string;
}

const PAIRS: Pair[] = [
  { name: 'servicios · etiqueta (.m-svc-flag)', css: serviciosCss, scopes: ['.m-svc'], text: '.m-svc-flag', background: '.m-svc-flag' },
  { name: 'servicios · etiqueta de aviso (.m-svc-flag--warn)', css: serviciosCss, scopes: ['.m-svc'], text: '.m-svc-flag--warn', background: '.m-svc-flag--warn' },
  { name: 'servicios · llamada al informe, destacados (.m-svc-ia b)', css: serviciosCss, scopes: ['.m-svc'], text: '.m-svc-ia b', background: '.m-svc-ia' },
  { name: 'servicios · llamada al informe, texto (.m-svc-ia)', css: serviciosCss, scopes: ['.m-svc'], text: '.m-svc', background: '.m-svc-ia' },
  { name: 'accesorios · chip (.m-parts-chip)', css: accesoriosCss, text: '.m-parts-chip', background: '.m-parts-chip' },
  { name: 'tarjeta de anuncio · etiquetas (.m-lcard__tags li)', css: listingCardCss, text: '.m-lcard__tags li', background: '.m-lcard__tags li' },
  { name: 'compartir · «copiado» (.m-share__btn--done)', css: shareCss, text: '.m-share__btn--done', background: '.m-share__btn--done' },
  { name: 'mercado · baja de precio (.m-price-drop__label)', css: marketCss, text: '.m-price-drop__label', background: '.m-price-drop__label' },
  { name: 'ui compartida · estado declarado «sí» (.m-status-badge--yes)', css: tokensCss, text: '.m-status-badge--yes', background: '.m-status-badge--yes' },
  { name: 'expediente notarial · estado (.m-ncase-status)', css: notaryCaseCss, scopes: ['.m-ncase-shell'], text: '.m-ncase-status', background: '.m-ncase-status' },
  { name: 'expediente notarial · píldora (.m-ncase-pill--ok)', css: notaryCaseCss, scopes: ['.m-ncase-shell'], text: '.m-ncase-pill--ok', background: '.m-ncase-pill--ok' },
];

describe('utilidad de contraste', () => {
  it('calcula la razón WCAG y resuelve var() y color-mix()', () => {
    expect(contrastRatio([0, 0, 0], [255, 255, 255])).toBeCloseTo(21, 5);
    // El par del hallazgo: rgb(0,127,117) sobre rgb(227,242,239) ≈ 4,24:1.
    expect(contrastRatio([0, 127, 117], [227, 242, 239])).toBeCloseTo(4.24, 1);
    const env = new Map([['--a', '#000'], ['--b', 'var(--missing, #ffffff)']]);
    expect(resolveColor('color-mix(in srgb, var(--a) 25%, var(--b))', env)).toEqual([191, 191, 191]);
    expect(() => resolveColor('var(--nope)', env)).toThrow();
  });
});

describe.each(['light', 'dark'] as const)('contraste del texto jade sobre fondo jade claro (%s)', (theme) => {
  it.each(PAIRS)('$name ≥ 4,5:1', (pair) => {
    const sheet = parseCss(pair.css);
    const env = environment(theme, sheet, pair.scopes ?? []);
    const color = declarationsOf(sheet, pair.text, theme).get('color');
    const background = declarationsOf(sheet, pair.background, theme).get('background');
    expect(color, 'sin color en ' + pair.text).toBeTruthy();
    expect(background, 'sin fondo en ' + pair.background).toBeTruthy();
    const ratio = contrastRatio(resolveColor(color!, env), resolveColor(background!, env));
    expect(ratio, pair.name + ' → ' + ratio.toFixed(2) + ':1').toBeGreaterThanOrEqual(AA);
  });
});
