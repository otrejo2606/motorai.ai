// Utilidad de pruebas: calcula el contraste WCAG 2.x de pares texto/fondo leyendo las hojas de estilo reales (no una
// copia de los colores). Resuelve var(--x, respaldo), color-mix(in srgb, …) y hexadecimales; cubre el tema claro y el
// oscuro (@media (prefers-color-scheme: dark)). No es un motor de CSS: basta para reglas planas con colores sólidos.

export type Rgb = [number, number, number];
export type Theme = 'light' | 'dark';

export interface CssRule {
  /** Condición del @media que envuelve la regla, o null. */
  media: string | null;
  selectors: string[];
  declarations: Map<string, string>;
}

/** Reglas de una hoja (un nivel de @media); los comentarios se descartan. */
export function parseCss(css: string): CssRule[] {
  const source = css.replace(/\/\*[\s\S]*?\*\//g, '');
  const rules: CssRule[] = [];
  const walk = (text: string, media: string | null) => {
    let index = 0;
    while (index < text.length) {
      const open = text.indexOf('{', index);
      if (open === -1) return;
      const prelude = text.slice(index, open).trim();
      let depth = 1;
      let close = open + 1;
      while (close < text.length && depth > 0) {
        if (text[close] === '{') depth += 1;
        else if (text[close] === '}') depth -= 1;
        close += 1;
      }
      const body = text.slice(open + 1, close - 1);
      // Un at-rule que precede a su bloque puede venir tras otros sin bloque (@import …;).
      const head = prelude.slice(prelude.lastIndexOf(';') + 1).trim();
      if (head.startsWith('@media')) walk(body, head.slice('@media'.length).trim());
      else if (!head.startsWith('@')) {
        const declarations = new Map<string, string>();
        for (const part of body.split(';')) {
          const colon = part.indexOf(':');
          if (colon === -1) continue;
          declarations.set(part.slice(0, colon).trim(), part.slice(colon + 1).trim());
        }
        rules.push({ media, selectors: head.split(',').map((selector) => selector.trim().replace(/\s+/g, ' ')), declarations });
      }
      index = close;
    }
  };
  walk(source, null);
  return rules;
}

function applies(rule: CssRule, theme: Theme): boolean {
  if (rule.media === null) return true;
  return theme === 'dark' && /prefers-color-scheme:\s*dark/.test(rule.media);
}

/** Declaraciones de un selector exacto en el tema dado, en orden de cascada (la última gana). */
export function declarationsOf(rules: CssRule[], selector: string, theme: Theme): Map<string, string> {
  const merged = new Map<string, string>();
  for (const rule of rules) {
    if (!applies(rule, theme) || !rule.selectors.includes(selector)) continue;
    rule.declarations.forEach((value, property) => merged.set(property, value));
  }
  return merged;
}

/** Parte por comas de primer nivel (sin entrar en paréntesis). */
function splitTopLevel(text: string): string[] {
  const parts: string[] = [];
  let depth = 0;
  let start = 0;
  for (let i = 0; i < text.length; i += 1) {
    if (text[i] === '(') depth += 1;
    else if (text[i] === ')') depth -= 1;
    else if (text[i] === ',' && depth === 0) {
      parts.push(text.slice(start, i).trim());
      start = i + 1;
    }
  }
  parts.push(text.slice(start).trim());
  return parts;
}

function hexToRgb(hex: string): Rgb {
  const digits = hex.slice(1);
  const full = digits.length === 3 ? digits.replace(/./g, (char) => char + char) : digits.slice(0, 6);
  return [0, 2, 4].map((offset) => parseInt(full.slice(offset, offset + 2), 16)) as Rgb;
}

/** Color sólido de una expresión CSS con las variables de `env`. Lanza si no la sabe resolver (mejor que adivinar). */
export function resolveColor(expression: string, env: Map<string, string>, seen: string[] = []): Rgb {
  const value = expression.trim();
  if (/^#[0-9a-f]{3}$|^#[0-9a-f]{6}$/i.test(value)) return hexToRgb(value);
  if (value === 'white') return [255, 255, 255];
  if (value === 'black') return [0, 0, 0];
  const call = /^([a-z-]+)\(([\s\S]*)\)$/i.exec(value);
  if (call && call[1] === 'var') {
    const [name, ...fallback] = splitTopLevel(call[2]);
    const found = env.get(name);
    if (found !== undefined && !seen.includes(name)) return resolveColor(found, env, [...seen, name]);
    if (fallback.length > 0) return resolveColor(fallback.join(', '), env, seen);
    throw new Error('Variable sin valor: ' + name);
  }
  if (call && call[1] === 'color-mix') {
    const [space, first, second] = splitTopLevel(call[2]);
    if (space !== 'in srgb' || !first || !second) throw new Error('color-mix no soportado: ' + value);
    const part = (text: string): { color: Rgb; pct: number | null } => {
      const match = /^([\s\S]*?)\s+([\d.]+)%$/.exec(text);
      return match ? { color: resolveColor(match[1], env, seen), pct: Number(match[2]) } : { color: resolveColor(text, env, seen), pct: null };
    };
    const a = part(first);
    const b = part(second);
    const pa = a.pct ?? (b.pct === null ? 50 : 100 - b.pct);
    const pb = b.pct ?? 100 - pa;
    const sum = pa + pb;
    return a.color.map((channel, i) => Math.round((channel * pa + b.color[i] * pb) / sum)) as Rgb;
  }
  throw new Error('Color no soportado: ' + value);
}

function luminance([r, g, b]: Rgb): number {
  const linear = (channel: number) => {
    const s = channel / 255;
    return s <= 0.04045 ? s / 12.92 : ((s + 0.055) / 1.055) ** 2.4;
  };
  return 0.2126 * linear(r) + 0.7152 * linear(g) + 0.0722 * linear(b);
}

/** Razón de contraste WCAG (1 a 21). */
export function contrastRatio(foreground: Rgb, background: Rgb): number {
  const a = luminance(foreground);
  const b = luminance(background);
  return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
}
