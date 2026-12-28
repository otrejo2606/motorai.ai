import { describe, expect, it } from 'vitest';
import { chunk, parseReferencePriceCsv, splitCsv } from './referencePriceCsv';

const OPTIONS = { currencies: ['CRC', 'USD'], today: '2026-12-18' };
const HEADER = 'marca,modelo,ano,precio,moneda,fuente,fecha_fuente,vigente_desde,vigente_hasta';
const ROW = 'Toyota,RAV4,2020,15000000,CRC,Lista agencia,2026-11-30,2026-12-01,2027-02-28';

describe('splitCsv', () => {
  it('reads quoted fields with commas, doubled quotes and line breaks', () => {
    expect(splitCsv('a,"b, c","d ""e"""\r\n"x\ny",z\n')).toEqual([
      { row: 1, fields: ['a', 'b, c', 'd "e"'] },
      { row: 2, fields: ['x\ny', 'z'] },
    ]);
  });

  it('reports an unclosed quote', () => {
    expect(splitCsv('a,"b\n')).toBeNull();
  });
});

describe('parseReferencePriceCsv', () => {
  it('reads a file with BOM, CRLF, free column order and quoted values', () => {
    const text =
      '\ufeffmoneda,Marca,Modelo,Año,precio,fuente,fecha_fuente,vigente_desde,vigente_hasta,km_min,km_max,notas,version\r\n' +
      'crc,Toyota,RAV4,2020,15000000.50,"Lista ""agencia"", diciembre",2026-11-30,2026-12-01,2027-02-28,0,50000,"Con, coma",XLE\r\n';
    const result = parseReferencePriceCsv(text, OPTIONS);
    expect(result.fileError).toBeNull();
    expect(result.errors).toEqual([]);
    expect(result.rows).toEqual([
      {
        row: 2,
        request: {
          brand: 'Toyota',
          model: 'RAV4',
          modelYear: 2020,
          versionLabel: 'XLE',
          mileageMin: 0,
          mileageMax: 50000,
          price: 15000000.5,
          currency: 'CRC',
          sourceName: 'Lista "agencia", diciembre',
          sourceDate: '2026-11-30',
          validFrom: '2026-12-01',
          validUntil: '2027-02-28',
          notes: 'Con, coma',
          catalogModelCode: undefined,
          catalogVersionCode: undefined,
        },
      },
    ]);
  });

  it('refuses the whole file when a required column is missing', () => {
    const result = parseReferencePriceCsv('marca,modelo,ano,precio,moneda\nToyota,RAV4,2020,1,CRC\n', OPTIONS);
    expect(result.fileError).toEqual({
      code: 'missingColumns',
      columns: ['fuente', 'fecha_fuente', 'vigente_desde', 'vigente_hasta'],
    });
    expect(result.rows).toEqual([]);
  });

  it('refuses unknown and duplicate columns, empty files and unclosed quotes', () => {
    expect(parseReferencePriceCsv(HEADER + ',precioo\n', OPTIONS).fileError).toEqual({
      code: 'unknownColumns',
      columns: ['precioo'],
    });
    expect(parseReferencePriceCsv(HEADER + ',marca\n', OPTIONS).fileError).toEqual({
      code: 'duplicateColumns',
      columns: ['marca'],
    });
    expect(parseReferencePriceCsv('\n\n', OPTIONS).fileError).toEqual({ code: 'empty' });
    expect(parseReferencePriceCsv(HEADER + '\n"Toyota,RAV4\n', OPTIONS).fileError).toEqual({ code: 'unclosedQuote' });
  });

  it('reports each bad row with its row number in the file and keeps the good ones', () => {
    const text = [
      HEADER + ',km_min,km_max',
      ROW + ',,',
      'Toyota,Corolla,19x0,15000000,CRC,Lista agencia,2026-11-30,2026-12-01,2027-02-28,,',
      'Toyota,Hilux,2020,12.500.000,EUR,Lista agencia,2026-02-30,2026-12-01,2026-11-01,,',
      'Toyota,Yaris,2020,9000000,USD,Lista agencia,2026-11-30,2026-12-01,2027-02-28,50000,10000',
      'Toyota,Prado,2020,9000000,USD,Lista agencia,2026-11-30,2026-12-01,2027-02-28,10000,',
      'Toyota,4Runner,2020,0,USD,,2027-01-01,2026-12-01,2027-02-28,,',
      'Toyota,Tacoma',
      '',
      ROW + ',,',
    ].join('\n');
    const result = parseReferencePriceCsv(text, OPTIONS);
    expect(result.fileError).toBeNull();
    expect(result.rows.map((row) => row.row)).toEqual([2, 10]);
    expect(result.errors).toEqual([
      { row: 3, problem: 'year', column: 'ano' },
      { row: 4, problem: 'price', column: 'precio' },
      { row: 4, problem: 'currency', column: 'moneda' },
      { row: 4, problem: 'date', column: 'fecha_fuente' },
      { row: 4, problem: 'validity', column: undefined },
      { row: 5, problem: 'mileageRange', column: undefined },
      { row: 6, problem: 'mileageRange', column: undefined },
      { row: 7, problem: 'required', column: 'fuente' },
      { row: 7, problem: 'price', column: 'precio' },
      { row: 7, problem: 'sourceDateFuture', column: 'fecha_fuente' },
      { row: 8, problem: 'columnCount', column: undefined },
    ]);
  });

  it('counts rows as in the file when a quoted field spans lines', () => {
    const text = HEADER + ',notas\n' + ROW + ',"una\nnota"\n' + ROW.replace('2020', '1900') + ',\n';
    const result = parseReferencePriceCsv(text, OPTIONS);
    expect(result.rows.map((row) => row.row)).toEqual([2]);
    expect(result.errors).toEqual([{ row: 4, problem: 'year', column: 'ano' }]);
  });

  it('refuses a mileage that is not plain digits and a version without its model', () => {
    const text =
      HEADER + ',km_min,km_max,codigo_version_catalogo\n' + ROW + ',"10,000",20000,TOYOTA.RAV4.XLE\n';
    expect(parseReferencePriceCsv(text, OPTIONS).errors).toEqual([
      { row: 2, problem: 'mileage', column: 'km_min' },
      { row: 2, problem: 'catalogVersion', column: 'codigo_version_catalogo' },
    ]);
  });
});

describe('chunk', () => {
  it('splits into chunks of at most the given size', () => {
    expect(chunk([1, 2, 3, 4, 5], 2)).toEqual([[1, 2], [3, 4], [5]]);
    expect(chunk([], 1000)).toEqual([]);
  });
});
