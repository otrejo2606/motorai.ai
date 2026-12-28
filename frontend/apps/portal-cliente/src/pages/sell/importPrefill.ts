import { CURRENCIES, PROVINCES, TRANSMISSIONS, type ParsedListing } from '@motoria/api';

// Texto pegado de otro sitio (add-captacion-mercado, design D6). Se analiza en el primer paso (placa) y se usa para
// pre-llenar los datos declarados del borrador nuevo. Vive en sessionStorage solo hasta aplicarse.

export const IMPORT_PREFILL_KEY = 'motoria.sell.imported';

/** Campos del formulario «Datos del anuncio» que el texto puede sugerir. */
export interface ImportPrefill {
  price?: number;
  currency?: (typeof CURRENCIES)[number];
  mileage?: number;
  province?: (typeof PROVINCES)[number];
  transmission?: (typeof TRANSMISSIONS)[number];
  negotiable?: boolean;
  title?: string;
  description?: string;
}

function oneOf<T extends string>(value: unknown, values: readonly T[]): T | undefined {
  return typeof value === 'string' && (values as readonly string[]).includes(value) ? (value as T) : undefined;
}

function positiveNumber(value: unknown, max: number, integer: boolean): number | undefined {
  if (typeof value !== 'number' || !Number.isFinite(value) || value < 0 || value > max) return undefined;
  if (integer && !Number.isInteger(value)) return undefined;
  return value;
}

function text(value: unknown, max: number): string | undefined {
  if (typeof value !== 'string') return undefined;
  const trimmed = value.trim();
  return trimmed ? trimmed.slice(0, max) : undefined;
}

/** Solo los campos que el formulario tiene, con los mismos limites que su validacion. */
export function prefillFromParsed(parsed: Partial<ParsedListing> | null | undefined): ImportPrefill {
  if (!parsed) return {};
  const result: ImportPrefill = {
    price: positiveNumber(parsed.price, 10_000_000_000, false),
    currency: oneOf(parsed.currency, CURRENCIES),
    mileage: positiveNumber(parsed.mileage, 2_000_000, true),
    province: oneOf(parsed.province, PROVINCES),
    transmission: oneOf(parsed.transmission, TRANSMISSIONS),
    negotiable: typeof parsed.negotiable === 'boolean' ? parsed.negotiable : undefined,
    title: text(parsed.title, 120),
    description: text(parsed.description, 1024),
  };
  if (result.price !== undefined && result.price <= 0) result.price = undefined;
  return Object.fromEntries(Object.entries(result).filter(([, value]) => value !== undefined)) as ImportPrefill;
}

export function storeImportPrefill(prefill: ImportPrefill): void {
  try {
    if (Object.keys(prefill).length === 0) window.sessionStorage.removeItem(IMPORT_PREFILL_KEY);
    else window.sessionStorage.setItem(IMPORT_PREFILL_KEY, JSON.stringify(prefill));
  } catch {
    // Sin almacenamiento: no se pre-llena.
  }
}

/** Lee y borra la sugerencia (se aplica una sola vez). Se valida de nuevo: el almacenamiento pudo cambiar. */
export function takeImportPrefill(): ImportPrefill {
  try {
    const raw = window.sessionStorage.getItem(IMPORT_PREFILL_KEY);
    window.sessionStorage.removeItem(IMPORT_PREFILL_KEY);
    if (!raw) return {};
    return prefillFromParsed(JSON.parse(raw) as Partial<ParsedListing>);
  } catch {
    return {};
  }
}
