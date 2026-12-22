// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { initI18n } from '@motoria/i18n';
import type { FiscalStatsReport } from '@motoria/api';

const enough = { samples: 6, excluded: 1, enoughSamples: true, medianRatio: 1.2, meanRatio: 1.25, medianDeviationPct: 20, p25Ratio: 1.05, p75Ratio: 1.4, stdDevRatio: 0.2 };
const enoughLow = { ...enough, samples: 5, excluded: 0, medianRatio: 0.9, medianDeviationPct: -10 };
const few = { samples: 2, excluded: 0, enoughSamples: false, medianRatio: null, meanRatio: null, medianDeviationPct: null, p25Ratio: null, p75Ratio: null, stdDevRatio: null };

const report: FiscalStatsReport = {
  countryCode: 'CR',
  source: 'LISTING',
  groupBy: 'BODY_TYPE',
  minSamples: 5,
  colonesPerDollar: 505,
  minRatio: 0.1,
  maxRatio: 10,
  vehiclesWithFiscalValue: 14,
  pairs: 13,
  excluded: 1,
  overall: enough,
  groups: [
    { brand: null, model: null, modelYear: null, yearFrom: null, yearTo: null, bodyType: 'HATCHBACK', stats: few },
    { brand: null, model: null, modelYear: null, yearFrom: null, yearTo: null, bodyType: 'SUV', stats: enough },
    { brand: null, model: null, modelYear: null, yearFrom: null, yearTo: null, bodyType: 'SEDAN', stats: enoughLow },
  ],
  histogram: [
    { code: 'M10_0', fromPct: -10, toPct: 0, count: 4 },
    { code: '0_10', fromPct: 0, toPct: 10, count: 9 },
  ],
};

const useFiscalStats = vi.fn();

vi.mock('@motoria/api', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@motoria/api')>();
  return { ...actual, useFiscalStats: (...args: unknown[]) => useFiscalStats(...args) };
});

const { FiscalStatsPage } = await import('./FiscalStatsPage');

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(() => {
  cleanup();
  useFiscalStats.mockReset();
});

describe('valor fiscal frente al valor de mercado', () => {
  it('marca los grupos con pocas muestras, sin cifras, y ordena por la desviación', () => {
    useFiscalStats.mockReturnValue({ data: report, isLoading: false, error: null });
    render(<FiscalStatsPage />);

    const table = screen.getByRole('table', { name: /por grupo/i });
    const rows = within(table).getAllByRole('row').slice(1);
    // Por muestras (mayor primero); el grupo sin cifras al final.
    expect(rows.map((row) => within(row).getByRole('rowheader').textContent)).toEqual(['SUV', 'Sedán', 'Hatchback pocas muestras']);
    expect(within(rows[2]).getAllByText('—').length).toBeGreaterThan(0);

    fireEvent.click(screen.getByRole('button', { name: 'Ordenar por Desviación mediana' }));
    const sorted = within(table).getAllByRole('row').slice(1);
    expect(within(sorted[0]).getByRole('rowheader').textContent).toBe('SUV');
    fireEvent.click(screen.getByRole('button', { name: 'Ordenar por Desviación mediana' }));
    expect(within(within(table).getAllByRole('row')[1]).getByRole('rowheader').textContent).toBe('Sedán');

    expect(screen.getByRole('listitem', { name: '0 % a 10 %: 9 vehículos' })).toBeTruthy();
    expect(screen.getAllByText('+20 %')).toHaveLength(2);
  });

  it('pide los datos con la fuente elegida y no aplica años fuera de orden', () => {
    useFiscalStats.mockReturnValue({ data: undefined, isLoading: true, error: null });
    render(<FiscalStatsPage />);

    fireEvent.change(screen.getByLabelText('Valor de mercado'), { target: { value: 'CLOSING' } });
    expect(useFiscalStats).toHaveBeenLastCalledWith(expect.objectContaining({ source: 'CLOSING', groupBy: 'BRAND_MODEL' }));

    fireEvent.change(screen.getByLabelText('Año desde'), { target: { value: '2020' } });
    fireEvent.change(screen.getByLabelText('Año hasta'), { target: { value: '2010' } });
    fireEvent.click(screen.getByRole('button', { name: 'Aplicar filtros' }));
    expect(screen.getByText('El año desde no puede ser mayor que el año hasta.')).toBeTruthy();
    expect(useFiscalStats).toHaveBeenLastCalledWith(expect.not.objectContaining({ yearFrom: 2020 }));
  });
});
