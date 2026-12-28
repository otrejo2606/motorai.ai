import { describe, expect, it } from 'vitest';
import { parseDtcCsv, parseProtocol } from './dtcCodesCsv';

const HEADER = 'protocolo,marca,año desde,año hasta,codigo,sistema,descripción,gravedad,fuente';

describe('parseDtcCsv (catalogo de codigos OBD por marca)', () => {
  it('lee genericos OBD-II y codigos de una marca', () => {
    const result = parseDtcCsv(
      [HEADER, 'OBD_II,,,,p0-300,POWERTRAIN,Falla de encendido aleatoria,high,Fuente X', 'OBD-I,marca-a,1988,1995,21,,Sensor de oxigeno,,Fuente X'].join('\n'),
    );
    expect(result.fileError).toBeNull();
    expect(result.errors).toEqual([]);
    expect(result.rows.map((row) => row.request)).toEqual([
      { protocol: 'OBD_II', make: undefined, yearFrom: undefined, yearTo: undefined, code: 'P0300', system: 'POWERTRAIN', description: 'Falla de encendido aleatoria', severity: 'HIGH', source: 'Fuente X' },
      { protocol: 'OBD_I', make: 'MARCA-A', yearFrom: 1988, yearTo: 1995, code: '21', system: undefined, description: 'Sensor de oxigeno', severity: undefined, source: 'Fuente X' },
    ]);
  });

  it('reporta cada problema con su fila', () => {
    const result = parseDtcCsv(
      [
        HEADER,
        'OBD_II,,,,X0300,,D,,F',
        'OBD_I,,,,21,,D,,F',
        'OBD_I,MARCA-A,1995,1990,P0300,MOTOR,D,GRAVE,F',
        'OBD_III,,,,P0300,,D,,F',
        'OBD_II,,,,P0300,,D,,F',
        'OBD_II,,,,P0300,,D,,F',
        'OBD_II,,,,P0301,,,,F',
      ].join('\n'),
    );
    const problems = result.errors.map((error) => error.row + ':' + error.problem);
    expect(problems).toEqual([
      '2:obd2Code',
      '3:makeRequired',
      '4:obd1Code',
      '4:years',
      '4:system',
      '4:severity',
      '5:protocol',
      '7:duplicate',
      '8:required',
    ]);
    expect(result.rows.map((row) => row.row)).toEqual([6]);
  });

  it('errores del archivo', () => {
    expect(parseDtcCsv('').fileError).toEqual({ code: 'empty' });
    expect(parseDtcCsv('protocolo,codigo\n').fileError).toEqual({ code: 'missingColumns', columns: ['descripcion', 'fuente'] });
    expect(parseDtcCsv('protocolo,codigo,descripcion,fuente,color\n').fileError).toEqual({ code: 'unknownColumns', columns: ['color'] });
    expect(parseDtcCsv('protocolo,codigo,descripcion,fuente\n"OBD_II,P0300').fileError).toEqual({ code: 'unclosedQuote' });
  });

  it('protocolo escrito de varias formas', () => {
    expect(parseProtocol('obd2')).toBe('OBD_II');
    expect(parseProtocol('OBD-II')).toBe('OBD_II');
    expect(parseProtocol('obd i')).toBe('OBD_I');
    expect(parseProtocol('EOBD')).toBeNull();
  });
});
