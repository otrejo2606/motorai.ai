import type { CreateReferencePriceRequest } from '@motoria/api';

/**
 * Lectura del CSV de precios de referencia (importacion masiva del backoffice). Modulo puro: recibe el texto del
 * archivo y devuelve las filas listas para enviar y los problemas encontrados; no quita ni adivina nada en silencio.
 *
 * Formato: UTF-8 (con o sin BOM), separado por comas, comillas dobles para los campos con comas, saltos de linea o
 * comillas (una comilla dentro se escribe doble), fin de linea LF o CRLF. La primera fila es el encabezado y el orden
 * de las columnas es libre; los nombres no distinguen mayusculas ni tildes («año» vale como «ano»).
 *
 * Columnas obligatorias: marca, modelo, ano, precio, moneda, fuente, fecha_fuente, vigente_desde, vigente_hasta.
 * Opcionales: version, km_min, km_max, notas, codigo_modelo_catalogo, codigo_version_catalogo.
 * Fechas AAAA-MM-DD; numeros solo con cifras (el precio admite un punto decimal y hasta dos decimales). El pais no va
 * en el archivo: lo pone el backend. Las filas se numeran como en el archivo: el encabezado es la fila 1.
 */

export const REQUIRED_COLUMNS = [
  'marca',
  'modelo',
  'ano',
  'precio',
  'moneda',
  'fuente',
  'fecha_fuente',
  'vigente_desde',
  'vigente_hasta',
] as const;

export const OPTIONAL_COLUMNS = [
  'version',
  'km_min',
  'km_max',
  'notas',
  'codigo_modelo_catalogo',
  'codigo_version_catalogo',
] as const;

export type CsvColumn = (typeof REQUIRED_COLUMNS)[number] | (typeof OPTIONAL_COLUMNS)[number];

const ALL_COLUMNS: readonly string[] = [...REQUIRED_COLUMNS, ...OPTIONAL_COLUMNS];

/** Largo maximo de los textos, el mismo que valida el backend. */
const MAX_LENGTH: Partial<Record<CsvColumn, number>> = {
  marca: 80,
  modelo: 80,
  version: 80,
  fuente: 200,
  notas: 500,
  codigo_modelo_catalogo: 120,
  codigo_version_catalogo: 160,
};

export const MAX_MILEAGE = 2000000;

export type CsvRowProblem =
  | 'columnCount'
  | 'required'
  | 'tooLong'
  | 'year'
  | 'price'
  | 'currency'
  | 'mileage'
  | 'mileageRange'
  | 'date'
  | 'sourceDateFuture'
  | 'validity'
  | 'catalogVersion';

export interface CsvRowError {
  /** Fila del archivo; el encabezado es la fila 1. */
  row: number;
  problem: CsvRowProblem;
  column?: CsvColumn;
}

export type CsvFileError =
  | { code: 'empty' }
  | { code: 'unclosedQuote' }
  | { code: 'missingColumns'; columns: string[] }
  | { code: 'unknownColumns'; columns: string[] }
  | { code: 'duplicateColumns'; columns: string[] };

export interface CsvReferencePrice {
  /** Fila del archivo; el encabezado es la fila 1. */
  row: number;
  request: CreateReferencePriceRequest;
}

export interface CsvParseResult {
  rows: CsvReferencePrice[];
  errors: CsvRowError[];
  /** Problema del archivo entero (encabezado o comillas): no se lee ninguna fila. */
  fileError: CsvFileError | null;
}

export interface CsvParseOptions {
  /** Monedas aceptadas, en mayusculas. */
  currencies: readonly string[];
  /** Fecha de hoy AAAA-MM-DD: la fecha de la fuente no puede ser posterior. */
  today: string;
}

const DATE = /^(\d{4})-(\d{2})-(\d{2})$/;
const INTEGER = /^\d{1,9}$/;
const PRICE = /^\d{1,16}(?:\.\d{1,2})?$/;
const YEAR = /^\d{4}$/;

/**
 * Separa el texto en registros y campos (RFC 4180). Devuelve null si una comilla queda sin cerrar.
 * Cada registro lleva la fila del archivo donde empieza, contando desde 1.
 */
export function splitCsv(text: string): { row: number; fields: string[] }[] | null {
  const source = text.charCodeAt(0) === 0xfeff ? text.slice(1) : text;
  const records: { row: number; fields: string[] }[] = [];
  let fields: string[] = [];
  let field = '';
  let quoted = false;
  let line = 1;
  let recordRow = 1;
  let index = 0;
  const endRecord = () => {
    fields.push(field);
    records.push({ row: recordRow, fields });
    fields = [];
    field = '';
  };
  while (index < source.length) {
    const char = source[index];
    if (quoted) {
      if (char === '"') {
        if (source[index + 1] === '"') {
          field += '"';
          index += 2;
          continue;
        }
        quoted = false;
        index += 1;
        continue;
      }
      if (char === '\n') line += 1;
      field += char;
      index += 1;
      continue;
    }
    if (char === '"' && field === '') {
      quoted = true;
      index += 1;
    } else if (char === ',') {
      fields.push(field);
      field = '';
      index += 1;
    } else if (char === '\r' || char === '\n') {
      endRecord();
      index += char === '\r' && source[index + 1] === '\n' ? 2 : 1;
      line += 1;
      recordRow = line;
    } else {
      field += char;
      index += 1;
    }
  }
  if (quoted) return null;
  if (field !== '' || fields.length > 0) endRecord();
  return records;
}

/** Nombre de columna normalizado: sin espacios a los lados, minusculas, sin tildes y con _ en lugar de espacios. */
export function normalizeColumn(name: string): string {
  return name
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .trim()
    .toLowerCase()
    .replace(/[\s-]+/g, '_');
}

function isRealDate(value: string): boolean {
  const match = DATE.exec(value);
  if (!match) return false;
  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  const date = new Date(Date.UTC(year, month - 1, day));
  return date.getUTCFullYear() === year && date.getUTCMonth() === month - 1 && date.getUTCDate() === day;
}

const isBlankRecord = (fields: string[]) => fields.every((value) => value.trim() === '');

export function parseReferencePriceCsv(text: string, options: CsvParseOptions): CsvParseResult {
  const records = splitCsv(text);
  if (records === null) return { rows: [], errors: [], fileError: { code: 'unclosedQuote' } };
  const firstIndex = records.findIndex((record) => !isBlankRecord(record.fields));
  if (firstIndex < 0) return { rows: [], errors: [], fileError: { code: 'empty' } };

  const header = records[firstIndex].fields.map(normalizeColumn);
  const duplicates = header.filter((name, position) => name !== '' && header.indexOf(name) !== position);
  if (duplicates.length > 0) {
    return { rows: [], errors: [], fileError: { code: 'duplicateColumns', columns: Array.from(new Set(duplicates)) } };
  }
  const unknown = header.filter((name) => name !== '' && !ALL_COLUMNS.includes(name));
  if (unknown.length > 0) return { rows: [], errors: [], fileError: { code: 'unknownColumns', columns: unknown } };
  const missing = REQUIRED_COLUMNS.filter((name) => !header.includes(name));
  if (missing.length > 0) return { rows: [], errors: [], fileError: { code: 'missingColumns', columns: missing } };

  const currencies = options.currencies.map((currency) => currency.toUpperCase());
  const rows: CsvReferencePrice[] = [];
  const errors: CsvRowError[] = [];
  for (const record of records.slice(firstIndex + 1)) {
    if (isBlankRecord(record.fields)) continue;
    const row = record.row;
    const problems: CsvRowError[] = [];
    const add = (problem: CsvRowProblem, column?: CsvColumn) => problems.push({ row, problem, column });
    if (record.fields.length !== header.length) {
      add('columnCount');
      errors.push(...problems);
      continue;
    }
    const value = (column: CsvColumn): string => {
      const position = header.indexOf(column);
      return position < 0 ? '' : record.fields[position].trim();
    };
    for (const column of REQUIRED_COLUMNS) {
      if (value(column) === '') add('required', column);
    }
    for (const [column, max] of Object.entries(MAX_LENGTH) as [CsvColumn, number][]) {
      if (value(column).length > max) add('tooLong', column);
    }

    const yearText = value('ano');
    const year = Number(yearText);
    if (yearText !== '' && (!YEAR.test(yearText) || year < 1950 || year > 2100)) add('year', 'ano');

    const priceText = value('precio');
    const price = Number(priceText);
    if (priceText !== '' && (!PRICE.test(priceText) || !(price > 0))) add('price', 'precio');

    const currency = value('moneda').toUpperCase();
    if (currency !== '' && !currencies.includes(currency)) add('currency', 'moneda');

    const mileage = (column: 'km_min' | 'km_max'): number | undefined | null => {
      const raw = value(column);
      if (raw === '') return undefined;
      const parsed = Number(raw);
      if (!INTEGER.test(raw) || parsed > MAX_MILEAGE) {
        add('mileage', column);
        return null;
      }
      return parsed;
    };
    const mileageMin = mileage('km_min');
    const mileageMax = mileage('km_max');
    if (mileageMin !== null && mileageMax !== null) {
      if ((mileageMin === undefined) !== (mileageMax === undefined)) add('mileageRange');
      else if (mileageMin !== undefined && mileageMax !== undefined && mileageMax < mileageMin) add('mileageRange');
    }

    const dates: ('fecha_fuente' | 'vigente_desde' | 'vigente_hasta')[] = ['fecha_fuente', 'vigente_desde', 'vigente_hasta'];
    const goodDate = (column: (typeof dates)[number]) => isRealDate(value(column));
    for (const column of dates) {
      if (value(column) !== '' && !goodDate(column)) add('date', column);
    }
    if (goodDate('fecha_fuente') && value('fecha_fuente') > options.today) add('sourceDateFuture', 'fecha_fuente');
    if (goodDate('vigente_desde') && goodDate('vigente_hasta') && value('vigente_hasta') < value('vigente_desde')) {
      add('validity');
    }

    const modelCode = value('codigo_modelo_catalogo');
    const versionCode = value('codigo_version_catalogo');
    if (versionCode !== '' && modelCode === '') add('catalogVersion', 'codigo_version_catalogo');

    if (problems.length > 0) {
      errors.push(...problems);
      continue;
    }
    rows.push({
      row,
      request: {
        brand: value('marca'),
        model: value('modelo'),
        modelYear: year,
        versionLabel: value('version') || undefined,
        mileageMin: mileageMin ?? undefined,
        mileageMax: mileageMax ?? undefined,
        price,
        currency,
        sourceName: value('fuente'),
        sourceDate: value('fecha_fuente'),
        validFrom: value('vigente_desde'),
        validUntil: value('vigente_hasta'),
        notes: value('notas') || undefined,
        catalogModelCode: modelCode || undefined,
        catalogVersionCode: versionCode || undefined,
      },
    });
  }
  return { rows, errors, fileError: null };
}

/** Parte las filas en tandas de a lo sumo {@code size} para enviarlas una tras otra. */
export function chunk<T>(items: readonly T[], size: number): T[][] {
  const chunks: T[][] = [];
  for (let start = 0; start < items.length; start += size) chunks.push(items.slice(start, start + size));
  return chunks;
}
