// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it } from 'vitest';
import { cleanup, render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { initI18n } from '@motoria/i18n';
import type { RunningCosts } from '@motoria/api';
import { RunningCostsView } from './RunningCostsCard';

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});
afterEach(cleanup);

const EPA_NOTE =
  'Consumo de referencia según pruebas de la EPA (EE. UU.) para una versión equivalente. La versión vendida en Costa Rica y su manejo pueden variar.';

const full: RunningCosts = {
  listingId: 'l1',
  fuel: 'GASOLINE',
  consumption: {
    source: 'EPA',
    matchLevel: 'EXACT',
    approximate: false,
    referenceYear: 2019,
    variants: 1,
    cityKml: 11.1,
    highwayKml: 14.6,
    combinedKml: 12.5,
    cityL100: 9,
    highwayL100: 6.8,
    combinedL100: 8,
    kwhPer100Km: null,
    sourceName: null,
    sourceDate: null,
  },
  fuelCost: {
    fuel: 'GASOLINE',
    pricePerUnit: 700,
    unit: 'LITER',
    currency: 'CRC',
    priceDate: '2026-01-01',
    priceSource: 'Valor de ejemplo del demo',
    annualKm: 15000,
    monthly: 70000,
    yearly: 840000,
  },
  maintenance: {
    vehicleSize: 'SUV',
    minWorkshops: 3,
    services: [
      { kind: 'OIL_CHANGE', min: 34000, median: 42000, max: 46000, workshops: 3, currency: 'CRC' },
      { kind: 'BRAKE_PADS', min: 58000, median: 62000, max: 66000, workshops: 3, currency: 'CRC' },
    ],
    withheld: 2,
    plan: [],
    yearly: null,
  },
};

function show(costs: RunningCosts, modelYear: number | null = 2019) {
  return render(
    <MemoryRouter>
      <RunningCostsView costs={costs} modelYear={modelYear} />
    </MemoryRouter>,
  );
}

describe('RunningCostsView', () => {
  it('muestra ciudad, carretera y combinado en km/L y L/100 km, con la procedencia de la EPA', () => {
    const { container } = show(full);
    expect(screen.getByRole('heading', { name: 'Costo de uso estimado' })).toBeTruthy();
    const figures = container.querySelectorAll('.m-usecost__figure');
    expect(figures).toHaveLength(3);
    expect(figures[0]!.textContent).toContain('Ciudad');
    expect(figures[0]!.textContent).toContain('11,1 km/L');
    expect(figures[0]!.textContent).toContain('9 L/100 km');
    expect(figures[1]!.textContent).toContain('Carretera');
    expect(figures[1]!.textContent).toContain('14,6 km/L');
    expect(figures[2]!.textContent).toContain('Combinado');
    expect(figures[2]!.textContent).toContain('12,5 km/L');
    expect(figures[2]!.textContent).toContain('8 L/100 km');
    expect(screen.getByTestId('running-costs-source').textContent).toBe(EPA_NOTE);
    expect(screen.getByText('Versión equivalente')).toBeTruthy();
    // Nunca se presenta como dato del fabricante.
    expect(container.textContent).not.toMatch(/fabricante/i);
  });

  it('dice «versión aproximada» cuando la coincidencia no es exacta', () => {
    const { container, unmount } = show({
      ...full,
      consumption: { ...full.consumption!, matchLevel: 'NO_TRANSMISSION', approximate: true, variants: 3 },
    });
    expect(screen.getByText('Versión aproximada')).toBeTruthy();
    expect(container.textContent).toContain('sin distinguir la transmisión');
    expect(screen.queryByText('Versión equivalente')).toBeNull();
    unmount();

    show({ ...full, consumption: { ...full.consumption!, matchLevel: 'NEAREST_YEAR', approximate: true, referenceYear: 2017 } });
    expect(screen.getByText(/se muestra el del año modelo 2017/)).toBeTruthy();
    cleanup();

    // Coincidencia exacta de año y motor, pero el modelo se encontró por un nombre más corto.
    show({ ...full, consumption: { ...full.consumption!, matchLevel: 'EXACT', approximate: true } });
    expect(screen.getByText('Versión aproximada')).toBeTruthy();
    expect(screen.getByText(/se encontró por el nombre del modelo/)).toBeTruthy();
  });

  it('muestra el gasto mensual con sus supuestos: kilómetros al año, precio, vigencia y fuente', () => {
    const { container } = show(full);
    const text = container.textContent ?? '';
    expect(text).toMatch(/Cerca de ₡\s?70[.\s]000 al mes/);
    expect(text).toMatch(/Cerca de ₡\s?840[.\s]000 al año/);
    expect(text).toContain('Supuestos de este cálculo');
    expect(text).toMatch(/15[.\s]000 km recorridos al año/);
    expect(text).toMatch(/Gasolina a ₡\s?700 por litro/);
    expect(text).toContain('Precio vigente desde el');
    expect(text).toContain('Fuente del precio: Valor de ejemplo del demo.');
  });

  it('redondea el gasto estimado (miles en colones, unidades en dólares): sin precisión falsa', () => {
    const { container, unmount } = show({ ...full, fuelCost: { ...full.fuelCost!, monthly: 77434, yearly: 929208 } });
    const text = container.textContent ?? '';
    expect(text).toMatch(/Cerca de ₡\s?77[.\s]000 al mes/);
    expect(text).toMatch(/Cerca de ₡\s?929[.\s]000 al año/);
    expect(text).not.toMatch(/77[.\s]434/);
    expect(text).not.toMatch(/929[.\s]208/);
    unmount();

    const usd = show({ ...full, fuelCost: { ...full.fuelCost!, currency: 'USD', pricePerUnit: 1.38, monthly: 151.47, yearly: 1817.64 } });
    const usdText = usd.container.textContent ?? '';
    expect(usdText).toMatch(/Cerca de USD\s151 al mes/);
    expect(usdText).toMatch(/Cerca de USD\s1[.,\s]?818 al año/);
    expect(usdText).not.toMatch(/151[.,]47/);
  });

  it('sin precio configurado muestra el consumo pero no inventa el gasto', () => {
    const { container } = show({ ...full, fuelCost: null });
    expect(container.textContent).toContain('12,5 km/L');
    expect(container.textContent).toContain('no calcula el gasto mensual');
    expect(container.textContent).not.toMatch(/al mes/);
  });

  it('un eléctrico muestra kWh/100 km y no km/L', () => {
    const { container } = show({
      ...full,
      fuel: 'ELECTRIC',
      consumption: {
        ...full.consumption!,
        cityKml: null,
        highwayKml: null,
        combinedKml: null,
        cityL100: null,
        highwayL100: null,
        combinedL100: null,
        kwhPer100Km: 18.6,
      },
      fuelCost: { ...full.fuelCost!, fuel: 'ELECTRICITY', unit: 'KWH', pricePerUnit: 100, monthly: 23250, yearly: 279000 },
    });
    expect(container.querySelectorAll('.m-usecost__figure')).toHaveLength(1);
    expect(container.textContent).toContain('18,6 kWh/100 km');
    expect(container.textContent).not.toContain('km/L');
    expect(container.textContent).toMatch(/Electricidad a ₡\s?100 por kWh/);
  });

  it('un consumo cargado por Motoria muestra su fuente y no la nota de la EPA', () => {
    const { container } = show({
      ...full,
      consumption: {
        ...full.consumption!,
        source: 'ADMIN',
        matchLevel: null,
        cityKml: null,
        highwayKml: null,
        cityL100: null,
        highwayL100: null,
        combinedKml: 10,
        combinedL100: 10,
        sourceName: 'Ficha técnica del importador',
        sourceDate: '2026-03-01',
      },
    });
    expect(container.querySelectorAll('.m-usecost__figure')).toHaveLength(1);
    expect(screen.getByTestId('running-costs-source').textContent).toContain('Fuente: Ficha técnica del importador');
    expect(container.textContent).not.toContain('EPA');
    expect(screen.queryByText('Versión equivalente')).toBeNull();
  });

  it('la tabla de mantenimiento trae precio típico, rango y talleres por servicio', () => {
    show(full);
    const table = screen.getByRole('table', { name: 'Precio de cada servicio de mantenimiento en los talleres aliados' });
    const rows = within(table).getAllByRole('row');
    expect(rows).toHaveLength(3);
    expect(rows[1]!.textContent).toContain('Cambio de aceite y filtro');
    expect(rows[1]!.textContent).toMatch(/₡\s?42[.\s]000/);
    expect(rows[1]!.textContent).toMatch(/₡\s?34[.\s]000 a ₡\s?46[.\s]000/);
    expect(rows[1]!.textContent).toContain('3 talleres');
    expect(rows[2]!.textContent).toContain('Cambio de pastillas de freno');
    expect(screen.getByText(/tamaño SUV/)).toBeTruthy();
    expect(screen.getByText(/Hay 2 servicios más con precio publicado/)).toBeTruthy();
    const quote = screen.getByRole('link', { name: 'Pedir cotización a un taller aliado' });
    expect(quote.getAttribute('href')).toBe('/servicios/mantenimiento?anuncio=l1');
  });

  it('sin datos dice «Sin datos suficientes todavía» y ofrece pedir cotización', () => {
    const { container } = show({
      ...full,
      consumption: null,
      fuelCost: null,
      maintenance: { vehicleSize: null, minWorkshops: 3, services: [], withheld: 0, plan: [], yearly: null },
    });
    expect(screen.getByTestId('running-costs-no-maintenance').textContent).toContain('Sin datos suficientes todavía.');
    expect(container.textContent).toContain('al menos 3 talleres aliados');
    expect(container.textContent).toContain('Motoria no tiene un consumo de referencia para este modelo y año.');
    expect(screen.queryByRole('table')).toBeNull();
    // Sin consumo no hay sección de gasto de combustible.
    expect(screen.queryByRole('heading', { name: 'Gasto estimado de combustible' })).toBeNull();
    expect(screen.getByRole('link', { name: 'Pedir cotización a un taller aliado' })).toBeTruthy();
  });

  it('muestra el plan de referencia del ADMIN con intervalo, costo, alcance y fuente', () => {
    show({
      ...full,
      maintenance: {
        ...full.maintenance,
        services: [],
        withheld: 0,
        plan: [
          {
            kind: 'OIL_CHANGE',
            intervalKm: 10000,
            intervalMonths: 6,
            costMin: 30000,
            costMax: 45000,
            currency: 'CRC',
            scope: 'MODEL',
            sourceName: 'Manual del propietario',
            sourceDate: '2026-03-01',
          },
        ],
        yearly: { amount: 450000, currency: 'CRC', sourceName: 'Taller de la marca', sourceDate: '2026-03-01' },
      },
    });
    const table = screen.getByRole('table', { name: /plan de mantenimiento de referencia/ });
    const row = within(table).getAllByRole('row')[1]!;
    expect(row.textContent).toMatch(/Cada 10[.\s]000 km o cada 6 meses/);
    expect(row.textContent).toMatch(/₡\s?30[.\s]000 a ₡\s?45[.\s]000/);
    expect(row.textContent).toContain('Para este modelo');
    expect(row.textContent).toContain('Fuente: Manual del propietario');
    expect(screen.getByText(/Mantenimiento por año: ₡\s?450[.\s]000\. Fuente: Taller de la marca/)).toBeTruthy();
  });
});
