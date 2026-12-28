import { describe, expect, it } from 'vitest';
import { logoFileProblem, makeLogoMap, wmiKey, type CatalogMake } from './catalog';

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

describe('logos de marcas (add-logos-marcas)', () => {
  it('acepta SVG, PNG y WEBP de hasta 200 KB', () => {
    expect(logoFileProblem({ name: 'toyota.svg', type: 'image/svg+xml', size: 2_000 })).toBeNull();
    expect(logoFileProblem({ name: 'kia.PNG', type: '', size: 200 * 1024 })).toBeNull();
    expect(logoFileProblem({ name: 'bmw.webp', type: 'image/webp', size: 10 })).toBeNull();
  });

  it('rechaza otros tipos y archivos grandes', () => {
    expect(logoFileProblem({ name: 'logo.jpg', type: 'image/jpeg', size: 10 })).toBe('wrongType');
    expect(logoFileProblem({ name: 'logo.html', type: 'text/html', size: 10 })).toBe('wrongType');
    expect(logoFileProblem({ name: 'logo.svg', type: 'image/svg+xml', size: 200 * 1024 + 1 })).toBe('tooLarge');
  });

  it('el mapa de logos solo trae las marcas con logo activo', () => {
    const base: Omit<CatalogMake, 'code' | 'name'> = {
      manufacturerCode: null,
      vehicleTypes: [],
      source: 'MOTORIA',
      active: true,
    };
    const map = makeLogoMap([
      { ...base, code: 'TOYOTA', name: 'Toyota', logoUrl: 'https://media.test/toyota.svg', logoType: 'SVG' },
      { ...base, code: 'KIA', name: 'Kia', logoUrl: null },
      { ...base, code: 'BMW', name: 'BMW' },
    ]);
    expect([...map.entries()]).toEqual([['TOYOTA', 'https://media.test/toyota.svg']]);
    expect(makeLogoMap(undefined).size).toBe(0);
  });
});
