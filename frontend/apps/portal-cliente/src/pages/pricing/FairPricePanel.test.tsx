// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it } from 'vitest';
import { cleanup, render, screen } from '@testing-library/react';
import { initI18n } from '@motoria/i18n';
import type { FairPrice } from '@motoria/api';
import { FairPriceSummary } from './FairPricePanel';

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});
afterEach(cleanup);

const base: FairPrice = {
  listingId: 'l1',
  inferenceId: 'i1',
  status: 'ESTIMATED',
  currency: 'CRC',
  price: 14900000,
  low: 13600000,
  center: 14800000,
  high: 16000000,
  confidence: 0.8,
  confidenceLevel: 'HIGH',
  position: 'WITHIN',
  deviation: 0.01,
  ownComparables: 12,
  soldComparables: 3,
  referenceCount: 0,
  referenceWeight: 0,
  minComparables: 5,
  factors: [],
  modelVersion: 'v1',
  computedAt: '2026-12-20T10:00:00Z',
};

describe('FairPriceSummary', () => {
  it('con confianza baja muestra solo el rango como estimación preliminar, sin «Confianza 0 %» ni comparables', () => {
    const { container } = render(
      <FairPriceSummary
        fairPrice={{ ...base, status: 'LOW_CONFIDENCE', confidence: 0, confidenceLevel: 'LOW', ownComparables: 0, soldComparables: 0 }}
        showFactors
        price={14900000}
      />,
    );
    expect(screen.getByTestId('fair-price-preliminary').textContent).toContain('Estimación preliminar');
    expect(container.textContent).toMatch(/Entre .*13.600.000.* y .*16.000.000/);
    expect(container.textContent).not.toMatch(/Confianza/);
    expect(container.textContent).not.toMatch(/comparables/);
    expect(container.textContent).not.toMatch(/0\s?%/);
  });

  it('sin rango no muestra nada', () => {
    const { container } = render(
      <FairPriceSummary fairPrice={{ ...base, status: 'NO_DATA', low: null, high: null, center: null, confidence: 0, confidenceLevel: 'LOW' }} showFactors />,
    );
    expect(container.textContent).toBe('');
  });

  it('con datos suficientes conserva el resumen completo', () => {
    const { container } = render(<FairPriceSummary fairPrice={base} showFactors={false} />);
    expect(container.textContent).toContain('Rango justo');
    expect(container.textContent).toContain('Confianza: Alta');
  });

  it('con referencias de mercado da la nota de método y nunca nombra la fuente', () => {
    const { container } = render(
      <FairPriceSummary fairPrice={{ ...base, status: 'REFERENCE_BASED', confidenceLevel: 'MEDIUM', ownComparables: 2, soldComparables: 0, referenceCount: 4, referenceWeight: 0.6 }} showFactors price={14900000} />,
    );
    expect(screen.getByTestId('fair-price-method').textContent).toBe(
      'Calculado por Motoria con anuncios publicados en Motoria y referencias de mercado de anuncios públicos de terceros.',
    );
    expect(screen.getByTestId('fair-price-basis').textContent).toContain('2 anuncios comparables publicados en Motoria');
    expect(screen.getByTestId('fair-price-basis').textContent).toContain('4 referencias de mercado');
    expect(container.textContent).toContain('No es un avalúo');
    expect(container.textContent).not.toMatch(/crautos|Fuente|precios de referencia de [A-Z]/);
  });

  it('solo con referencias dice «basada en referencias de mercado» sin número de anuncios de Motoria', () => {
    render(
      <FairPriceSummary fairPrice={{ ...base, status: 'REFERENCE_BASED', confidenceLevel: 'MEDIUM', ownComparables: 0, soldComparables: 0, referenceCount: 6, referenceWeight: 1 }} showFactors price={14900000} />,
    );
    const basis = screen.getByTestId('fair-price-basis').textContent ?? '';
    expect(basis).toBe('Estimación de Motoria basada en referencias de mercado.');
    expect(basis).not.toMatch(/\d+ anuncios/);
  });

  it('los textos en inglés dicen lo mismo', async () => {
    const { en } = await import('../../../../../packages/i18n/src/locales/en');
    expect(en.pricing.fairPrice.method).toBe('Calculated by Motoria with listings published in Motoria and market references from third-party public listings.');
    expect(en.pricing.fairPrice.basisReferenceOnly).toBe('Motoria estimate based on market references.');
    expect(en.bluebook.references.askingPrice).toBe('It is an asking price, not a sale price. It is not an appraisal.');
    expect(JSON.stringify(en.pricing.fairPrice)).not.toMatch(/\{\{sources\}\}/);
  });
});
