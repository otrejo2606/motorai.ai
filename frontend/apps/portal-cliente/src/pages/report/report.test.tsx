// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider, type HealthyMileage, type MarketPoints, type ReviewMileage, type VehicleReport } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { es } from '../../../../../packages/i18n/src/locales/es';
import { en } from '../../../../../packages/i18n/src/locales/en';
import { HealthyMileageChart, trajectory } from './HealthyMileageChart';
import { HealthyMileageChip, HealthyMileageSummary, ReviewMileageBlock } from './HealthyMileage';
import { MarketScatter, PricePositionBar } from './PriceComparison';
import { VehicleReportPage } from './VehicleReportPage';
import { interpolate, median, niceRangeTicks, niceTicks } from './chartMath';

// add-informe-vehiculo: informe, kilometraje saludable y comparación de precios.

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

const LISTING_ID = 'b3010000-0000-4000-8000-000000000302';
const NOW = Date.parse('2026-12-22T12:00:00Z');

function band(): HealthyMileage['band'] {
  return Array.from({ length: 16 }, (_, age) => ({ ageYears: age, low: age * 7500, median: age * 15000, high: age * 22500 }));
}

function healthy(overrides: Partial<HealthyMileage> = {}): HealthyMileage {
  return {
    meta: { status: 'DISPONIBLE', source: 'MOTORIA', checkedAt: '2026-12-02T12:00:00Z', reason: null },
    classification: 'EXPECTED',
    km: 96000,
    kmSource: 'LISTING_DECLARED',
    modelYear: 2019,
    ageYears: 7.5,
    kmPerYear: 12800,
    low: 56250,
    median: 112500,
    high: 168750,
    basis: 'MODEL_YEAR',
    sampleSize: 34,
    minSample: 30,
    segment: 'CAR',
    comparedBrand: 'Hyundai',
    comparedModel: 'Tucson',
    comparedModelYear: 2019,
    comparedBodyType: null,
    comparedAgeYears: null,
    band: band(),
    ...overrides,
  };
}

const HISTORY: VehicleReport['history']['mileage'] = [
  { at: '2024-12-02T12:00:00Z', km: 148000, source: 'LISTING_DECLARED' },
  { at: '2024-12-07T12:00:00Z', km: 148300, source: 'INSPECTION_MEASURED' },
  { at: '2026-12-02T12:00:00Z', km: 96000, source: 'LISTING_DECLARED' },
];
const INCONSISTENCIES: VehicleReport['history']['mileageInconsistencies'] = [
  { earlier: HISTORY[1], later: HISTORY[2], dropKm: 52300 },
];

function notChecked(source: string, reason: string) {
  return { status: 'NO_CONSULTADO' as const, source, checkedAt: null, reason };
}
const NO_DATUM = { status: 'SIN_DATOS' as const, value: null, source: null, observedAt: null, restricted: false, collisionMention: false };

function report(overrides: Partial<VehicleReport> = {}): VehicleReport {
  return {
    context: 'LISTING',
    audience: 'PUBLIC',
    generatedAt: '2026-12-22T12:00:00Z',
    vehicle: { brand: 'Hyundai', model: 'Tucson', modelYear: 2019, category: 'CAR', plate: null, plateLastDigit: 2, vinMasked: 'KMH**************', vin: null },
    listingId: LISTING_ID,
    listingCode: 'MOT-1034',
    registry: {
      meta: { status: 'DISPONIBLE', source: 'REGISTRO_NACIONAL_CREDID', checkedAt: '2026-12-14T12:00:00Z', reason: null },
      registryStatus: 'REGISTRY_VERIFIED',
      transferBlocked: true,
      attributes: [{ key: 'BRAND', value: 'HYUNDAI' }],
      encumbrances: [{ type: 'PLEDGE', description: null, blocksTransfer: true, collisionMention: false }],
      transferCount: NO_DATUM,
      registrationDate: NO_DATUM,
      collisionAnnotation: NO_DATUM,
      annotations: NO_DATUM,
    },
    vin: { meta: { status: 'SIN_DATOS', source: 'NHTSA', checkedAt: null, reason: 'VIN_NOT_US_MARKET' }, validity: 'CHECK_DIGIT_MISMATCH', decoded: null },
    recalls: { meta: { status: 'SIN_DATOS', source: 'NHTSA', checkedAt: null, reason: 'VIN_NOT_US_MARKET' }, make: null, model: null, modelYear: null, items: [] },
    usHistory: { meta: notChecked('US_TITLE_HISTORY', 'PROVIDER_NOT_CONTRACTED'), brands: [], summary: null },
    road: {
      fines: notChecked('COSEVI', 'NO_PUBLIC_SERVICE'),
      declarations: { status: 'DISPONIBLE', source: 'SELLER_DECLARED', checkedAt: '2026-12-02T12:00:00Z', reason: null },
      marchamoPaid: true,
      rtvCurrent: null,
      declaredAt: '2026-12-02T12:00:00Z',
      technicalReview: null,
    },
    history: {
      meta: { status: 'DISPONIBLE', source: 'MOTORIA', checkedAt: '2026-12-22T12:00:00Z', reason: null },
      listings: [
        { code: 'MOT-1033', current: false, status: 'SOLD', publishedAt: '2024-12-02T12:00:00Z', soldAt: '2025-01-21T12:00:00Z', price: 12900000, currency: 'CRC', previousPrice: null, priceDroppedAt: null, mileage: 148000 },
        { code: 'MOT-1034', current: true, status: 'PUBLISHED', publishedAt: '2026-12-02T12:00:00Z', soldAt: null, price: 11500000, currency: 'CRC', previousPrice: 11900000, priceDroppedAt: '2026-12-16T12:00:00Z', mileage: 96000 },
      ],
      inspections: [],
      mileage: HISTORY,
      mileageInconsistencies: INCONSISTENCIES,
      seal: null,
    },
    healthyMileage: healthy(),
    cost: {
      meta: { status: 'DISPONIBLE', source: 'MOTORIA', checkedAt: '2026-12-22T12:00:00Z', reason: null },
      fairPrice: { status: 'ESTIMATED', currency: 'CRC', price: 11500000, low: 11200000, center: 11600000, high: 11900000, position: 'WITHIN', confidenceLevel: 'HIGH', comparables: 12, computedAt: '2026-12-22T12:00:00Z' },
      runningCost: null,
      withoutSource: ['MARCHAMO_AMOUNT', 'FUEL_PRICE', 'INSURANCE', 'RTV_FEE'],
    },
    ...overrides,
  };
}

function marketPoints(overrides: Partial<MarketPoints> = {}): MarketPoints {
  return {
    status: 'OK',
    currency: 'CRC',
    brand: 'Hyundai',
    model: 'Tucson',
    yearFrom: 2016,
    yearTo: 2022,
    count: 6,
    minSample: 5,
    converted: 1,
    exchangeRate: 507.87,
    subject: { price: 11500000, modelYear: 2019, mileage: 96000, converted: false },
    points: [
      { price: 9300000, modelYear: 2017, mileage: 156000, converted: false },
      { price: 10100000, modelYear: 2018, mileage: 134000, converted: false },
      { price: 10700000, modelYear: 2019, mileage: 131000, converted: false },
      { price: 11600000, modelYear: 2019, mileage: 104000, converted: false },
      { price: 11934945, modelYear: 2019, mileage: 98000, converted: true },
      { price: 13200000, modelYear: 2020, mileage: 84000, converted: false },
    ],
    ...overrides,
  };
}

function jsonResponse(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

function renderWithApi(ui: React.ReactNode, routes: Record<string, () => Response>, path = '/') {
  const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
    const url = typeof input === 'string' ? input : input instanceof URL ? input.href : input.url;
    const match = Object.keys(routes).find((key) => url.endsWith(key));
    return match ? routes[match]() : jsonResponse(404, { code: 'NOT_FOUND', message: 'not found' });
  });
  vi.stubGlobal('fetch', fetchMock);
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <ApiProvider baseUrl="/api" accessToken={undefined}>
        <MemoryRouter initialEntries={[path]}>{ui}</MemoryRouter>
      </ApiProvider>
    </QueryClientProvider>,
  );
  return fetchMock;
}

/** Separador de miles de es-CR en este entorno (punto o espacio duro, según la versión de ICU). */
const S = new Intl.NumberFormat('es-CR').format(1000).charAt(1);

describe('aritmética de las gráficas', () => {
  it('da marcas redondas que cubren el máximo', () => {
    expect(niceTicks(338000, 5)).toEqual([0, 100000, 200000, 300000, 400000]);
    expect(niceTicks(0)).toEqual([0, 1]);
    const ticks = niceRangeTicks(9021000, 13596000, 5);
    expect(ticks[0]).toBeLessThanOrEqual(9021000);
    expect(ticks[ticks.length - 1]).toBeGreaterThanOrEqual(13596000);
  });

  it('calcula la mediana e interpola', () => {
    expect(median([3, 1, 2])).toBe(2);
    expect(median([4, 1, 2, 3])).toBe(2.5);
    expect(median([])).toBeNull();
    expect(interpolate([{ x: 0, y: 0 }, { x: 10, y: 100 }], 2.5)).toBe(25);
  });
});

describe('gráfica del kilometraje saludable', () => {
  it('dibuja la banda, la línea típica y el vehículo, con un texto alternativo que da la conclusión', () => {
    render(<HealthyMileageChart healthy={healthy()} />);
    expect(screen.getByTestId('hm-band')).toBeTruthy();
    expect(screen.getByTestId('hm-median')).toBeTruthy();
    expect(screen.getByTestId('hm-vehicle')).toBeTruthy();
    expect(screen.queryByTestId('hm-drop')).toBeNull();
    const svg = screen.getByRole('img');
    expect(svg.textContent).toContain(`Este vehículo tiene 96${S}000 km a los 8 años: dentro de lo esperado`);
    expect(svg.textContent).toContain(`56${S}250 a 168${S}750 km`);
    // La banda tiene un punto por año arriba y otro abajo.
    expect(screen.getByTestId('hm-band').getAttribute('points')?.split(' ')).toHaveLength(32);
    // Los datos de la gráfica también están en una tabla.
    expect(screen.getByRole('table')).toBeTruthy();
  });

  it('dibuja el historial como trayectoria y resalta la baja de kilometraje', () => {
    render(<HealthyMileageChart healthy={healthy()} history={HISTORY} inconsistencies={INCONSISTENCIES} />);
    expect(screen.getAllByTestId('hm-history')).toHaveLength(2);
    expect(screen.getAllByTestId('hm-drop')).toHaveLength(1);
    expect(screen.getAllByTestId('hm-segment')).toHaveLength(1);
    expect(screen.getByRole('img').textContent).toContain('El historial muestra una baja de kilometraje.');
    expect(screen.getByText('Baja de kilometraje')).toBeTruthy();
  });

  it('cuenta la edad de cada lectura hacia atrás desde hoy', () => {
    const points = trajectory({ ageYears: 7.5 }, HISTORY, INCONSISTENCIES, NOW);
    expect(points.map((point) => point.km)).toEqual([148000, 148300, 96000]);
    expect(points[0].age).toBeCloseTo(5.45, 1);
    expect(points[2].age).toBeCloseTo(7.45, 1);
    expect(points.map((point) => point.drop)).toEqual([false, false, true]);
    expect(trajectory({ ageYears: null }, HISTORY, [], NOW)).toEqual([]);
  });

  it('sin kilometraje dibuja solo el rango y lo dice', () => {
    render(<HealthyMileageChart healthy={healthy({ km: null, classification: null, kmPerYear: null })} />);
    expect(screen.queryByTestId('hm-vehicle')).toBeNull();
    expect(screen.getByRole('img').textContent).toContain('No hay un kilometraje de este vehículo');
  });
});

describe('resumen del kilometraje saludable', () => {
  it('dice con qué se comparó, el kilometraje típico y los km por año', () => {
    render(<HealthyMileageSummary healthy={healthy()} />);
    expect(screen.getByText('Dentro de lo esperado')).toBeTruthy();
    expect(screen.getByText(/Comparado frente a 34 Hyundai Tucson 2019 publicados en Motoria\./)).toBeTruthy();
    expect(screen.getAllByText(/^112.500 km$/).length).toBeGreaterThan(0);
    expect(screen.getByText(/^12.800 km por año$/)).toBeTruthy();
  });

  it('con carrocería y edad, con el segmento y con la estimación general', () => {
    const { rerender } = render(
      <HealthyMileageSummary healthy={healthy({ basis: 'BODY_AGE', sampleSize: 41, comparedBodyType: 'SUV', comparedAgeYears: 7 })} />,
    );
    expect(screen.getByText(/Comparado frente a 41 SUV de 7 años publicados en Motoria\./)).toBeTruthy();
    rerender(<HealthyMileageSummary healthy={healthy({ basis: 'SEGMENT', sampleSize: 47 })} />);
    expect(screen.getByText(/Comparado frente a 47 automóviles publicados en Motoria/)).toBeTruthy();
    rerender(<HealthyMileageSummary healthy={healthy({ basis: 'CONFIGURED_AVERAGE', sampleSize: 12 })} />);
    expect(screen.getByText(/Estimación general: todavía no hay suficientes vehículos comparables en Motoria \(hay 12, se necesitan 30\)/)).toBeTruthy();
    expect(screen.getByText(/no una estadística oficial/)).toBeTruthy();
  });

  it('«sospechosamente bajo» es una advertencia para verificar, no una acusación', () => {
    render(<HealthyMileageSummary healthy={healthy({ classification: 'SUSPICIOUSLY_LOW', km: 15000 })} />);
    expect(screen.getByText('Sospechosamente bajo')).toBeTruthy();
    const text = document.body.textContent ?? '';
    expect(text).toContain('Puede ser legítimo');
    expect(text).toContain('conviene verificarlo');
    expect(text.toLowerCase()).not.toMatch(/alterad|fraude|manipulad/);
  });

  it('el chip del anuncio resume y enlaza a la gráfica; sin conclusión no aparece', async () => {
    renderWithApi(<HealthyMileageChip listingId={LISTING_ID} />, {
      ['/vehicle-reports/listings/' + LISTING_ID + '/healthy-mileage']: () => jsonResponse(200, healthy()),
    });
    await waitFor(() => expect(screen.getByTestId('healthy-mileage-chip')).toBeTruthy());
    expect(screen.getByText('Dentro de lo esperado')).toBeTruthy();
    expect(screen.getByText(/^Típico: 112.500 km · 12.800 km por año$/)).toBeTruthy();
    expect(screen.getByText(/frente a 34 Hyundai Tucson 2019 publicados en Motoria/)).toBeTruthy();
    expect(screen.getByRole('link', { name: 'Ver la gráfica' }).getAttribute('href')).toBe(
      '/informe-motoria/anuncio/' + LISTING_ID + '#kilometraje',
    );
    cleanup();
    renderWithApi(<HealthyMileageChip listingId={LISTING_ID} />, {
      ['/vehicle-reports/listings/' + LISTING_ID + '/healthy-mileage']: () => jsonResponse(200, healthy({ classification: null, km: null })),
    });
    await new Promise((resolve) => setTimeout(resolve, 30));
    expect(screen.queryByTestId('healthy-mileage-chip')).toBeNull();
  });

  it('con una inconsistencia el chip dice «Kilometraje por verificar» en lugar de la clasificación', async () => {
    renderWithApi(<HealthyMileageChip listingId={LISTING_ID} />, {
      ['/vehicle-reports/listings/' + LISTING_ID + '/healthy-mileage']: () =>
        jsonResponse(200, healthy({ verify: 'REVIEW_DECLARED_BELOW', review: review() })),
    });
    await waitFor(() => expect(screen.getByTestId('healthy-mileage-chip')).toBeTruthy());
    expect(screen.getByText('Kilometraje por verificar')).toBeTruthy();
    expect(screen.queryByText('Dentro de lo esperado')).toBeNull();
    expect(screen.getByText('El kilometraje declarado es menor que el registrado en la revisión técnica.')).toBeTruthy();
    expect(screen.getByRole('link', { name: 'Ver el detalle en el Informe Motoria' }).getAttribute('href')).toBe(
      '/informe-motoria/anuncio/' + LISTING_ID + '#kilometraje',
    );
    cleanup();
    // También cuando la inconsistencia viene del historial en Motoria, aunque no haya clasificación.
    renderWithApi(<HealthyMileageChip listingId={LISTING_ID} />, {
      ['/vehicle-reports/listings/' + LISTING_ID + '/healthy-mileage']: () =>
        jsonResponse(200, healthy({ classification: null, verify: 'HISTORY_INCONSISTENCY' })),
    });
    await waitFor(() => expect(screen.getByText('Kilometraje por verificar')).toBeTruthy());
    expect(screen.getByText('Motoria tiene un kilometraje anterior más alto para este vehículo.')).toBeTruthy();
  });

  it('sin kilometraje del vehículo el resumen explica y no dibuja la gráfica', () => {
    render(<HealthyMileageSummary healthy={healthy({ km: null, classification: null, kmPerYear: null })} />);
    expect(screen.getByTestId('hm-no-vehicle').textContent).toContain('No dibujamos la gráfica');
    expect(screen.queryByTestId('hm-band')).toBeNull();
    expect(screen.queryByRole('img')).toBeNull();
  });
});

function review(overrides: Partial<ReviewMileage> = {}): ReviewMileage {
  return {
    meta: { status: 'DISPONIBLE', source: 'TARJETA_REVISION_TECNICA', checkedAt: '2026-10-05T12:00:00Z', reason: null },
    status: 'DECLARED_BELOW_REVIEW',
    confirmed: true,
    readingSource: null,
    inspectionDate: '2026-09-28',
    reviewKm: 131000,
    previousKm: 118000,
    previousHigher: false,
    declaredKm: 96000,
    differenceKm: -35000,
    allowedIncreaseKm: null,
    toleranceKm: 1000,
    maxKmPerYear: 40000,
    ...overrides,
  };
}

describe('kilometraje declarado frente a la tarjeta de revisión técnica', () => {
  it('declarado menor que la tarjeta: inconsistencia con la fecha de la revisión, como dato por verificar', () => {
    render(<ReviewMileageBlock review={review()} />);
    const text = screen.getByTestId('review-mileage').textContent ?? '';
    expect(screen.getByText('Inconsistencia de kilometraje')).toBeTruthy();
    expect(text).toContain(
      `el kilometraje declarado (96${S}000 km) es menor que el registrado en la revisión técnica del 28/09/2026 (131${S}000 km)`,
    );
    expect(text).toContain(`La diferencia es de 35${S}000 km`);
    expect(text).toContain('Confirmada por un analista de Motoria');
    expect(text).toContain('Motoria no consulta a DEKRA ni a COSEVI');
    expect(text).toContain(`Odómetro anterior impreso en la misma tarjeta: 118${S}000 km`);
    expect(text).toContain('Pida al vendedor que lo explique');
    expect(text.toLowerCase()).not.toMatch(/alterad|alteraci|fraude|manipulad|sin accidentes/);
  });

  it('coherente, aumento inusual, odómetro actual menor que el anterior y sin tarjeta', () => {
    const { rerender } = render(<ReviewMileageBlock review={review({ status: 'CONSISTENT', declaredKm: 134000, differenceKm: 3000 })} />);
    expect(screen.getByText('Coherente con la revisión técnica')).toBeTruthy();
    expect(screen.getByTestId('review-mileage').textContent).toContain(`Las diferencias de hasta 1${S}000 km no se marcan`);

    rerender(<ReviewMileageBlock review={review({ status: 'UNUSUAL_INCREASE', declaredKm: 190000, differenceKm: 59000, allowedIncreaseKm: 10400 })} />);
    expect(screen.getByText('Revise el dato')).toBeTruthy();
    const unusual = screen.getByTestId('review-mileage').textContent ?? '';
    expect(unusual).toContain(`supera en 59${S}000 km`);
    expect(unusual).toContain(`máximo de 40${S}000 km por año`);
    expect(unusual).toContain('no una estadística oficial');

    rerender(<ReviewMileageBlock review={review({ status: 'CONSISTENT', reviewKm: 95500, previousKm: 140000, previousHigher: true, differenceKm: 500 })} />);
    expect(screen.getByTestId('review-mileage').textContent).toContain(
      `la tarjeta registra un odómetro actual (95${S}500 km) menor que el anterior (140${S}000 km). Es un dato por verificar.`,
    );

    rerender(
      <ReviewMileageBlock
        review={review({
          meta: { status: 'SIN_DATOS', source: 'TARJETA_REVISION_TECNICA', checkedAt: null, reason: 'NO_REVIEW_CARD' },
          status: 'NO_CARD',
          confirmed: false,
          inspectionDate: null,
          reviewKm: null,
          previousKm: null,
          differenceKm: null,
        })}
      />,
    );
    expect(screen.getByText('Sin datos disponibles de esta fuente')).toBeTruthy();
    expect(screen.queryByText('Coherente con la revisión técnica')).toBeNull();
  });

  it('una tarjeta solo leída se marca «sin confirmar» y al vendedor se le dice qué puede hacer', () => {
    render(<ReviewMileageBlock review={review({ confirmed: false, readingSource: 'AI' })} seller />);
    const text = screen.getByTestId('review-mileage').textContent ?? '';
    expect(screen.getByText('Leída automáticamente, sin confirmar')).toBeTruthy();
    expect(text).toContain('Un analista de Motoria todavía debe confirmar esta tarjeta');
    expect(text).toContain('corríjalo desde Mis anuncios');
    expect(text).toContain('explique la diferencia a Motoria');
  });

  it('el resumen no clasifica un kilometraje por verificar y la gráfica distingue la lectura de la tarjeta', () => {
    const points: VehicleReport['history']['mileage'] = [
      { at: '2025-06-02T12:00:00Z', km: 118500, source: 'LISTING_DECLARED' },
      { at: '2026-09-28T06:00:00Z', km: 131000, source: 'TECHNICAL_REVIEW' },
      { at: '2026-12-02T12:00:00Z', km: 96000, source: 'LISTING_DECLARED' },
    ];
    render(
      <HealthyMileageSummary
        healthy={healthy({ verify: 'REVIEW_DECLARED_BELOW', review: review() })}
        history={points}
        inconsistencies={[{ earlier: points[1], later: points[2], dropKm: 35000 }]}
      />,
    );
    expect(screen.getByTestId('mileage-to-verify').textContent).toContain('Kilometraje por verificar');
    expect(screen.queryByText('Dentro de lo esperado')).toBeNull();
    expect(screen.getAllByTestId('hm-review')).toHaveLength(1);
    expect(screen.getAllByTestId('hm-history')).toHaveLength(1);
    expect(screen.getByText('Tarjeta de revisión técnica (DEKRA)')).toBeTruthy();
    expect(screen.getByTestId('hm-review').textContent).toContain(`Tarjeta de revisión técnica: 131${S}000 km`);
  });
});

describe('comparación de precios', () => {
  it('la barra marca el precio con la misma posición del precio justo y rotula los límites', () => {
    render(
      <PricePositionBar
        data={{ price: 11500000, low: 11200000, high: 11900000, currency: 'CRC', position: 'WITHIN', confidenceLevel: 'HIGH', comparables: 12 }}
      />,
    );
    const marker = screen.getByTestId('price-marker');
    // (11,5 − 10,5) / 2,1 = 47,6 %: dentro del tercio central.
    expect(Number(marker.getAttribute('data-position'))).toBeCloseTo(47.6, 1);
    expect(screen.getByText('Por debajo del mercado')).toBeTruthy();
    expect(screen.getByText('Dentro del rango').className).toBe('is-active');
    expect(screen.getByText('Por encima')).toBeTruthy();
    expect(screen.getByText(/^₡11.200.000$/)).toBeTruthy();
    expect(screen.getByText(/^₡11.900.000$/)).toBeTruthy();
    expect(screen.getByRole('img').getAttribute('aria-label')).toContain('dentro del rango');
    expect(screen.getByText('¿Qué significa esta barra?')).toBeTruthy();
    expect(screen.getByText(/comparó este anuncio con 12 anuncios y referencias de mercado/)).toBeTruthy();
    expect(screen.getByText(/no un avalúo/)).toBeTruthy();
  });

  it('sin rango no hay barra', () => {
    const { container } = render(
      <PricePositionBar data={{ price: 11500000, low: null, high: null, currency: 'CRC', position: null, comparables: 0 }} />,
    );
    expect(container.innerHTML).toBe('');
  });

  it('la dispersión dibuja los comparables y resalta este vehículo, por año y por kilometraje', () => {
    render(<MarketScatter data={marketPoints()} />);
    expect(screen.getAllByTestId('scatter-point')).toHaveLength(6);
    expect(screen.getByTestId('scatter-subject')).toBeTruthy();
    const byYear = screen.getByRole('tab', { name: 'Por año' });
    const byMileage = screen.getByRole('tab', { name: 'Por kilometraje' });
    expect(byYear.getAttribute('aria-selected')).toBe('true');
    expect(screen.getByRole('img').textContent).toContain('precio según el año, con 6 anuncios');
    fireEvent.click(byMileage);
    expect(byMileage.getAttribute('aria-selected')).toBe('true');
    expect(screen.getByRole('img').textContent).toContain('precio según el kilometraje');
    expect(screen.getByRole('img').textContent).toContain(`Este vehículo (96${S}000 km) cuesta ₡11${S}500${S}000`);
    // Dice cuántos anuncios, que hubo conversión de moneda y que los puntos son anónimos.
    const note = document.querySelector('.m-scatter__note')?.textContent ?? '';
    expect(note).toContain('6 anuncios publicados en Motoria de Hyundai Tucson (2016 a 2022).');
    expect(note).toContain('1 anuncio está en dólares');
    expect(note).toContain('₡507,87 por dólar');
    expect(note).toContain('no identifican anuncios ni vendedores');
  });

  it('sin muestra suficiente no dibuja nada y dice por qué', () => {
    render(<MarketScatter data={marketPoints({ status: 'INSUFFICIENT_DATA', count: 2, points: [] })} />);
    expect(screen.queryByRole('img')).toBeNull();
    expect(screen.getByTestId('scatter-insufficient').textContent).toContain(
      'solo hay 2 anuncios comparables publicados en Motoria y se necesitan al menos 5',
    );
  });
});

describe('página del Informe Motoria', () => {
  function renderPage(body: VehicleReport) {
    return renderWithApi(
      <Routes>
        <Route path="/informe-motoria/anuncio/:id" element={<VehicleReportPage door="listing" />} />
      </Routes>,
      {
        ['/vehicle-reports/listings/' + LISTING_ID]: () => jsonResponse(200, body),
        ['/pricing/listings/' + LISTING_ID + '/market-points']: () => jsonResponse(200, marketPoints()),
      },
      '/informe-motoria/anuncio/' + LISTING_ID,
    );
  }

  it('cada sección dice su estado, su fuente y su fecha', async () => {
    renderPage(report());
    await waitFor(() => expect(screen.getByRole('heading', { level: 1 })).toBeTruthy());
    expect(screen.getByRole('heading', { level: 1 }).textContent).toContain('Informe Motoria');
    expect(screen.getByRole('heading', { level: 1 }).textContent).toContain('Hyundai Tucson 2019');
    expect(screen.getByText('Placa terminada en 2')).toBeTruthy();
    const registry = document.getElementById('registro')!;
    expect(registry.textContent).toContain('Disponible');
    expect(registry.textContent).toContain('Fuente: Registro Nacional, consulta por convenio (Credid)');
    expect(registry.textContent).toContain('Consultado el');
    // Traspasos y anotación por colisión: «Sin datos» hasta que Credid los entregue.
    expect(registry.textContent).toContain('Traspasos (dueños anteriores)');
    expect(registry.textContent).toContain('Sin datos disponibles de esta fuente. Motoria aún no ha confirmado');
    // El texto de la prenda no se muestra a un visitante.
    expect(registry.textContent).toContain('El detalle no se muestra aquí porque puede incluir datos personales.');
    const us = document.getElementById('historial-eeuu')!;
    expect(us.textContent).toContain('No consultado');
    expect(us.textContent).toContain('No existe un servicio gratuito');
    const road = document.getElementById('transito')!;
    expect(road.textContent).toContain('COSEVI no ofrece un servicio que Motoria pueda consultar');
    expect(road.textContent).toContain('Al día, según el vendedor');
    const vin = document.getElementById('vin')!;
    expect(vin.textContent).toContain('Sin datos disponibles de esta fuente');
    expect(vin.textContent).toContain('otros mercados');
  });

  it('avisa que los retiros son del mercado de Estados Unidos', async () => {
    renderPage(
      report({
        recalls: {
          meta: { status: 'DISPONIBLE', source: 'DEMO', checkedAt: '2026-12-20T12:00:00Z', reason: null },
          make: 'HONDA',
          model: 'Accord',
          modelYear: 2003,
          items: [
            { campaignNumber: 'DEMO-0001', reportDate: '2019-03-06', component: 'BOLSAS DE AIRE (EJEMPLO)', summary: 'Retiro de ejemplo.', consequence: 'Riesgo de ejemplo.', remedy: 'Solución de ejemplo.', manufacturer: 'DEMO', parkIt: false, parkOutside: false },
          ],
        },
      }),
    );
    await waitFor(() => expect(document.getElementById('retiros')).toBeTruthy());
    const recalls = document.getElementById('retiros')!;
    expect(recalls.textContent).toContain('mercado de Estados Unidos y pueden no aplicar en Costa Rica');
    expect(recalls.textContent).toContain('Fuente: Datos de ejemplo (demo)');
    expect(recalls.textContent).toContain('1 retiro publicado para este modelo y año');
    expect(recalls.textContent).toContain('Campaña DEMO-0001');
  });

  it('muestra la inconsistencia de kilometraje con sus dos lecturas', async () => {
    renderPage(report());
    await waitFor(() => expect(document.getElementById('historial')).toBeTruthy());
    const history = document.getElementById('historial')!;
    expect(history.textContent).toContain('Inconsistencia de kilometraje');
    expect(history.textContent).toContain(`se registraron 96${S}000 km`);
    expect(history.textContent).toContain(`52${S}300 km menos que los 148${S}300 km`);
    expect(history.textContent).toContain(`Bajó de ₡11${S}900${S}000`);
    expect(history.textContent).toContain('Vendido el');
    expect(document.getElementById('kilometraje')!.querySelector('[data-testid="hm-drop"]')).toBeTruthy();
    await waitFor(() => expect(document.getElementById('precio')!.querySelector('[data-testid="scatter-subject"]')).toBeTruthy());
    expect(document.getElementById('precio')!.textContent).toContain('El monto del marchamo');
  });

  it('un informe que no existe o no es suyo se dice sin detalles', async () => {
    renderWithApi(
      <Routes>
        <Route path="/informe-motoria/anuncio/:id" element={<VehicleReportPage door="listing" />} />
      </Routes>,
      {},
      '/informe-motoria/anuncio/' + LISTING_ID,
    );
    await waitFor(() => expect(screen.getByText(/No encontramos este informe/)).toBeTruthy());
  });

  it('nunca afirma que el vehículo no tuvo accidentes', async () => {
    renderPage(report());
    await waitFor(() => expect(document.getElementById('precio')).toBeTruthy());
    const rendered = (document.body.textContent ?? '').toLowerCase();
    const forbidden = [/sin accidentes/, /libre de choques/, /libre de accidentes/, /nunca chocado/, /no accidents/, /accident[- ]free/, /clean title/];
    for (const pattern of forbidden) expect(rendered).not.toMatch(pattern);
    // Ni en español ni en inglés, en ningún texto del módulo.
    const texts = JSON.stringify(es.vehicleReport).toLowerCase() + JSON.stringify(en.vehicleReport).toLowerCase();
    for (const pattern of forbidden) expect(texts).not.toMatch(pattern);
    // Y el estado vacío siempre usa la frase acordada.
    expect(es.vehicleReport.noData).toBe('Sin datos disponibles de esta fuente');
  });

  it('los textos en español e inglés tienen las mismas claves', () => {
    const keys = (value: unknown, prefix = ''): string[] =>
      value && typeof value === 'object'
        ? Object.entries(value as Record<string, unknown>).flatMap(([key, child]) => keys(child, prefix + key + '.'))
        : [prefix];
    expect(keys(en.vehicleReport).sort()).toEqual(keys(es.vehicleReport).sort());
  });
});
