import { describe, expect, it } from 'vitest';
import { wmiKey } from './catalog';

describe('wmiKey (el VIN completo no sale del navegador)', () => {
  it('envia solo las 3 primeras posiciones', () => {
    expect(wmiKey('JTDBR32E720123456')).toBe('JTD');
  });

  it('fabricante de bajo volumen: posiciones 1 a 3 y 12 a 14', () => {
    expect(wmiKey('1S9AAAAAAAA136AAA')).toBe('1S9136');
  });

  it('normaliza mayusculas, espacios y guiones', () => {
    expect(wmiKey(' jtd-br32 ')).toBe('JTD');
  });

  it('sin VIN suficiente no consulta', () => {
    expect(wmiKey('JT')).toBe('');
    expect(wmiKey(null)).toBe('');
  });
});
