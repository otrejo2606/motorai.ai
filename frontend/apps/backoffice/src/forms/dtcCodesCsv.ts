import { DTC_SEVERITIES, DTC_SYSTEMS, type DtcRow, type ObdProtocol } from '@motoria/api';
import { normalizeColumn, splitCsv } from './referencePriceCsv';

/**
 * Lectura del CSV del catalogo de codigos de falla OBD (add-lectura-obd, solo ADMIN). Modulo puro: devuelve las filas
 * listas para enviar y los problemas; el backend vuelve a validar todo (la marca contra el catalogo de marcas).
 *
 * Columnas obligatorias: protocolo (OBD_I u OBD_II), codigo, descripcion, fuente. Opcionales: marca (codigo del
 * catalogo de marcas; vacio solo para un generico OBD-II), ano_desde, ano_hasta, sistema, gravedad. El orden es libre
 * y los nombres no distinguen mayusculas ni tildes. El encabezado es la fila 1.
 */

export const DTC_REQUIRED_COLUMNS = ['protocolo', 'codigo', 'descripcion', 'fuente'] as const;
export const DTC_OPTIONAL_COLUMNS = ['marca', 'ano_desde', 'ano_hasta', 'sistema', 'gravedad'] as const;
export type DtcCsvColumn = (typeof DTC_REQUIRED_COLUMNS)[number] | (typeof DTC_OPTIONAL_COLUMNS)[number];
const ALL_COLUMNS: readonly string[] = [...DTC_REQUIRED_COLUMNS, ...DTC_OPTIONAL_COLUMNS];

export type DtcCsvProblem =
  | 'columnCount'
  | 'required'
  | 'tooLong'
  | 'protocol'
  | 'obd1Code'
  | 'obd2Code'
  | 'makeRequired'
  | 'year'
  | 'years'
  | 'system'
  | 'severity'
  | 'duplicate';

export interface DtcCsvError {
  row: number;
  problem: DtcCsvProblem;
  column?: DtcCsvColumn;
}

export type DtcCsvFileError =
  | { code: 'empty' }
  | { code: 'unclosedQuote' }
  | { code: 'missingColumns'; columns: string[] }
  | { code: 'unknownColumns'; columns: string[] }
  | { code: 'duplicateColumns'; columns: string[] };

export interface DtcCsvRow {
  row: number;
  request: DtcRow;
}

export interface DtcCsvResult {
  rows: DtcCsvRow[];
  errors: DtcCsvError[];
  fileError: DtcCsvFileError | null;
}

const OBD2 = /^[PBCU][0-3][0-9A-F]{3}$/;
const OBD1 = /^[0-9]{2,4}$/;
const YEAR = /^\d{4}$/;
const MAX_LENGTH: Partial<Record<DtcCsvColumn, number>> = { marca: 40, descripcion: 300, fuente: 120 };

const isBlank = (fields: string[]) => fields.every((value) => value.trim() === '');

/** Protocolo escrito de cualquier forma razonable: OBD_II, OBD-II, obd2, 2. */
export function parseProtocol(value: string): ObdProtocol | null {
  const compact = value.trim().toUpperCase().replace(/[\s_-]/g, '');
  if (compact === 'OBDII' || compact === 'OBD2' || compact === 'II' || compact === '2') return 'OBD_II';
  if (compact === 'OBDI' || compact === 'OBD1' || compact === 'I' || compact === '1') return 'OBD_I';
  return null;
}

export function parseDtcCsv(text: string): DtcCsvResult {
  const records = splitCsv(text);
  if (records === null) return { rows: [], errors: [], fileError: { code: 'unclosedQuote' } };
  const first = records.findIndex((record) => !isBlank(record.fields));
  if (first < 0) return { rows: [], errors: [], fileError: { code: 'empty' } };
  const header = records[first].fields.map(normalizeColumn);
  const duplicates = header.filter((name, position) => name !== '' && header.indexOf(name) !== position);
  if (duplicates.length > 0) return { rows: [], errors: [], fileError: { code: 'duplicateColumns', columns: Array.from(new Set(duplicates)) } };
  const unknown = header.filter((name) => name !== '' && !ALL_COLUMNS.includes(name));
  if (unknown.length > 0) return { rows: [], errors: [], fileError: { code: 'unknownColumns', columns: unknown } };
  const missing = DTC_REQUIRED_COLUMNS.filter((name) => !header.includes(name));
  if (missing.length > 0) return { rows: [], errors: [], fileError: { code: 'missingColumns', columns: missing } };

  const rows: DtcCsvRow[] = [];
  const errors: DtcCsvError[] = [];
  const keys = new Set<string>();
  for (const record of records.slice(first + 1)) {
    if (isBlank(record.fields)) continue;
    const row = record.row;
    const problems: DtcCsvError[] = [];
    const add = (problem: DtcCsvProblem, column?: DtcCsvColumn) => problems.push({ row, problem, column });
    if (record.fields.length !== header.length) {
      errors.push({ row, problem: 'columnCount' });
      continue;
    }
    const value = (column: DtcCsvColumn) => {
      const position = header.indexOf(column);
      return position < 0 ? '' : record.fields[position].trim();
    };
    for (const column of DTC_REQUIRED_COLUMNS) if (value(column) === '') add('required', column);
    for (const [column, max] of Object.entries(MAX_LENGTH) as [DtcCsvColumn, number][]) {
      if (value(column).length > max) add('tooLong', column);
    }
    const protocol = value('protocolo') === '' ? null : parseProtocol(value('protocolo'));
    if (value('protocolo') !== '' && protocol === null) add('protocol', 'protocolo');
    const make = value('marca').toUpperCase();
    const rawCode = value('codigo');
    const code = protocol === 'OBD_I' ? rawCode : rawCode.toUpperCase().replace(/[\s-]/g, '');
    if (protocol === 'OBD_II' && code !== '' && !OBD2.test(code)) add('obd2Code', 'codigo');
    if (protocol === 'OBD_I' && code !== '' && !OBD1.test(code)) add('obd1Code', 'codigo');
    if (protocol === 'OBD_I' && make === '') add('makeRequired', 'marca');
    const year = (column: 'ano_desde' | 'ano_hasta'): number | undefined => {
      const text = value(column);
      if (text === '') return undefined;
      const parsed = Number(text);
      if (!YEAR.test(text) || parsed < 1950 || parsed > 2100) {
        add('year', column);
        return undefined;
      }
      return parsed;
    };
    const yearFrom = year('ano_desde');
    const yearTo = year('ano_hasta');
    if (yearFrom !== undefined && yearTo !== undefined && yearTo < yearFrom) add('years', 'ano_hasta');
    const system = value('sistema').toUpperCase();
    if (system !== '' && !(DTC_SYSTEMS as readonly string[]).includes(system)) add('system', 'sistema');
    const severity = value('gravedad').toUpperCase();
    if (severity !== '' && !(DTC_SEVERITIES as readonly string[]).includes(severity)) add('severity', 'gravedad');
    if (problems.length === 0 && protocol) {
      const key = [protocol, make, code, yearFrom ?? '', yearTo ?? ''].join('|');
      if (keys.has(key)) add('duplicate', 'codigo');
      keys.add(key);
    }
    if (problems.length > 0 || protocol === null) {
      errors.push(...problems);
      continue;
    }
    rows.push({
      row,
      request: {
        protocol,
        make: make || undefined,
        yearFrom,
        yearTo,
        code,
        system: system || undefined,
        description: value('descripcion'),
        severity: severity || undefined,
        source: value('fuente'),
      },
    });
  }
  return { rows, errors, fileError: null };
}
