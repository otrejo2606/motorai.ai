// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider, bluebookPath, parseBluebookPath, type BluebookGuide, type BluebookModelEntry } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { BluebookPage, rangePosition } from './BluebookPage';
import { BluebookListingLink } from './BluebookListingLink';

// add-bluebook: «¿Cuánto vale su carro?».

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(async () => {
  cleanup();
  vi.unstubAllGlobals();
  await initI18n('es').changeLanguage('es');
});

/** Separador de miles de es-CR en este entorno (punto o espacio duro, según la versión de ICU). */
const S = new Intl.NumberFormat('es-CR').format(1000).charAt(1);
/** getByText junta los espacios (también el duro de los miles): con este normalizador se compara el texto tal cual. */
const RAW = { normalizer: (text: string) => text.trim() };
const crc = (millions: string) => '₡' + millions.split(' ').join(S);

function guide(overrides: Partial<BluebookGuide> = {}): BluebookGuide {
  const points = [10_400_000, 10_700_000, 10_900_000, 11_200_000, 11_400_000, 11_500_000, 11_600_000, 11_700_000, 11_935_000, 12_100_000];
  return {
    status: 'OK',
    make: 'HYUNDAI',
    model: 'HYUNDAI.TUCSON',
    brand: 'Hyundai',
    modelName: 'Tucson',
    year: 2019,
    category: 'CAR',
    currency: 'CRC',
    asOf: '2026-12-22',
    listings: 10,
    minSample: 5,
    sampleLevel: 'LOW',
    source: 'MOTORIA_LISTINGS',
    figures: { average: 11_343_000, median: 11_450_000, low: 10_670_000, high: 11_951_000, listings: 10, excluded: 1, converted: 1, exchangeRate: 507.87 },
    mileage: { median: 110_000, low: 100_000, high: 123_000 },
    trend: {
      series: [
        { date: '2026-09-20', median: 11_750_000, listings: 9 },
        { date: '2026-11-21', median: 11_540_000, listings: 11 },
        { date: '2026-12-22', median: 11_450_000, listings: 10 },
      ],
      change30: -0.8,
      change90: -2.5,
      since: '2026-09-20',
      demo: false,
    },
    sales: { periodDays: 90, sold: 4, closingPriceMedian: 11_200_000, daysListedMedian: 37, asOf: '2026-12-22' },
    reference: null,
    years: [
      { year: 2020, listings: 1, enough: false },
      { year: 2019, listings: 10, enough: true },
      { year: 2018, listings: 6, enough: true },
    ],
    points: {
      status: 'OK',
      currency: 'CRC',
      brand: 'Hyundai',
      model: 'Tucson',
      yearFrom: 2016,
      yearTo: 2022,
      count: points.length,
      minSample: 5,
      converted: 1,
      exchangeRate: 507.87,
      subject: null,
      points: points.map((price, index) => ({ price, modelYear: 2019, mileage: 90_000 + index * 5_000, converted: index === 8 })),
    },
    ...overrides,
  };
}

const MODELS: BluebookModelEntry[] = [
  { make: 'HYUNDAI', model: 'HYUNDAI.TUCSON', brand: 'Hyundai', modelName: 'Tucson', category: 'CAR', sampleLevel: 'MEDIUM', years: [2019] },
];

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

function Where() {
  const location = useLocation();
  return <output data-testid="where">{location.pathname + location.search}</output>;
}

function renderGuide(path: string, answer: (url: URL) => Response) {
  const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
    const url = new URL(String(input), 'http://localhost');
    if (url.pathname === '/api/catalog/makes') {
      return json(200, [
        { code: 'HYUNDAI', name: 'Hyundai', manufacturerCode: null, vehicleTypes: ['AUTOMOVIL'], source: 'MOTORIA', active: true },
        { code: 'TOYOTA', name: 'Toyota', manufacturerCode: null, vehicleTypes: ['AUTOMOVIL'], source: 'MOTORIA', active: true },
      ]);
    }
    if (url.pathname.startsWith('/api/catalog/makes/')) {
      const make = url.pathname.split('/')[4];
      return json(200, [{ code: make + (make === 'TOYOTA' ? '.HILUX' : '.TUCSON'), makeCode: make, name: make === 'TOYOTA' ? 'Hilux' : 'Tucson', vehicleType: 'AUTOMOVIL', source: 'MOTORIA', active: true }]);
    }
    if (url.pathname === '/api/bluebook/models') return json(200, MODELS);
    if (url.pathname === '/api/bluebook') return answer(url);
    return json(404, { code: 'NOT_FOUND' });
  });
  vi.stubGlobal('fetch', fetchMock);
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const page = (
    <>
      <BluebookPage />
      <Where />
    </>
  );
  render(
    <QueryClientProvider client={client}>
      <ApiProvider baseUrl="/api" accessToken={undefined}>
        <MemoryRouter initialEntries={[path]}>
          <Routes>
            <Route path="/guia-de-precios" element={page} />
            <Route path="/guia-de-precios/:marca/:modelo" element={page} />
            <Route path="/guia-de-precios/:marca/:modelo/:anio" element={page} />
            <Route path="*" element={<Where />} />
          </Routes>
        </MemoryRouter>
      </ApiProvider>
    </QueryClientProvider>,
  );
  return fetchMock;
}

const byYear = (url: URL) => json(200, url.searchParams.get('year') ? guide() : guide({ year: null }));

describe('rutas de la guía', () => {
  it('arma y lee /guia-de-precios/marca/modelo/año', () => {
    expect(bluebookPath('TOYOTA', 'TOYOTA.HILUX', 2018)).toBe('/guia-de-precios/toyota/hilux/2018');
    expect(bluebookPath('LAND-ROVER', 'LAND-ROVER.RANGE-ROVER-SPORT')).toBe('/guia-de-precios/land-rover/range-rover-sport');
    expect(bluebookPath('TOYOTA', 'TOYOTA.GR 86')).toBeNull();
    expect(bluebookPath(null, null)).toBeNull();
    expect(parseBluebookPath('toyota', 'hilux', '2018')).toEqual({ makeCode: 'TOYOTA', modelCode: 'TOYOTA.HILUX', year: 2018 });
    expect(parseBluebookPath('toyota', 'hilux', undefined)).toEqual({ makeCode: 'TOYOTA', modelCode: 'TOYOTA.HILUX', year: null });
    expect(parseBluebookPath('toyota', 'hilux', '18')).toBeNull();
    expect(parseBluebookPath('toy ota', 'hilux', undefined)).toBeNull();
  });

  it('coloca la mediana dentro del rango p10–p90', () => {
    expect(rangePosition(10, 10, 20)).toBe(10);
    expect(rangePosition(20, 10, 20)).toBe(90);
    expect(rangePosition(15, 10, 20)).toBe(50);
    expect(rangePosition(15, 15, 15)).toBe(50);
  });
});

describe('BluebookPage', () => {
  it('muestra las cifras, la barra, la tendencia, la dispersión y el origen de los datos', async () => {
    const fetchMock = renderGuide('/guia-de-precios/hyundai/tucson/2019', byYear);

    expect(await screen.findByTestId('bluebook-result')).toBeTruthy();
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('¿Cuánto vale un Hyundai Tucson 2019 usado?');
    expect(screen.getByTestId('bluebook-median').textContent).toBe(crc('11 450 000'));
    expect(screen.getByText(crc('11 343 000'), RAW)).toBeTruthy();
    expect(screen.getByText(crc('10 670 000') + ' – ' + crc('11 951 000'), RAW)).toBeTruthy();
    expect(screen.getByText('Muestra pequeña')).toBeTruthy();
    expect(screen.getByText(/Calculado con 10 anuncios/)).toBeTruthy();
    expect(screen.getAllByText('Referencia de precios pedidos en el mercado. No es un avalúo.').length).toBeGreaterThan(0);
    // La barra es una sola imagen con su descripción; la mediana cae dentro de la banda.
    expect(screen.getByRole('img', { name: /Barra del rango de precios: de/ })).toBeTruthy();
    const position = Number(screen.getByTestId('range-median').getAttribute('data-position'));
    expect(position).toBeGreaterThan(10);
    expect(position).toBeLessThan(90);
    // Kilometraje, vendidos y tendencia.
    expect(screen.getByText('110' + S + '000 km', { ...RAW, selector: '.m-bb-big' })).toBeTruthy();
    expect(screen.getByText('4 anuncios marcados como vendidos en los últimos 90 días.')).toBeTruthy();
    expect(screen.getByText('Bajó 0,8 %')).toBeTruthy();
    expect(screen.getByText('Bajó 2,5 %')).toBeTruthy();
    expect(screen.getByTestId('trend-line').getAttribute('d')).toMatch(/^M[\d.]+ [\d.]+ L/);
    // Dispersión reutilizada del informe, sin «este vehículo».
    expect(screen.getAllByTestId('scatter-point').length).toBe(10);
    expect(screen.queryByTestId('scatter-subject')).toBeNull();
    expect(screen.getByRole('heading', { name: 'Anuncios de Hyundai Tucson publicados en Motoria' })).toBeTruthy();
    expect(document.body.textContent).not.toContain('Este vehículo');
    // Origen: conversión de dólares y precios descartados.
    expect(screen.getByText(/1 anuncio está en dólares y se convirtió a colones/)).toBeTruthy();
    expect(screen.getByText(/1 anuncio no se tomó en cuenta/)).toBeTruthy();
    // Acciones: búsqueda filtrada por modelo y año, y publicar.
    const listings = screen.getByRole('link', { name: 'Ver anuncios de Hyundai Tucson 2019' }).getAttribute('href') ?? '';
    expect(listings).toContain('/search?');
    expect(decodeURIComponent(listings)).toContain('modelCode=HYUNDAI.TUCSON');
    expect(listings).toContain('2019');
    expect(screen.getByRole('link', { name: 'Publique el suyo' }).getAttribute('href')).toBe('/sell');
    // Otros años enlazados; metadatos indexables.
    expect(screen.getByRole('link', { name: /2018 · 6 anuncios/ }).getAttribute('href')).toBe('/guia-de-precios/hyundai/tucson/2018');
    await waitFor(() => expect(document.title).toBe('Precio del Hyundai Tucson 2019 usado en Costa Rica | Guía de precios Motoria'));
    expect(document.head.querySelector('meta[name="robots"]')).toBeNull();
    expect(document.head.querySelector('link[rel="canonical"]')?.getAttribute('href')).toContain('/guia-de-precios/hyundai/tucson/2019');
    const asked = fetchMock.mock.calls.map((call) => String(call[0])).filter((url) => url.includes('/api/bluebook?'));
    expect(asked.some((url) => url.includes('make=HYUNDAI') && url.includes('model=HYUNDAI.TUCSON') && url.includes('year=2019'))).toBe(true);
  });

  it('sin muestra suficiente no da cifras, dice lo que sí se sabe y no se indexa', async () => {
    renderGuide('/guia-de-precios/hyundai/tucson/2020', () =>
      json(200, guide({ status: 'INSUFFICIENT_DATA', year: 2020, listings: 1, sampleLevel: null, source: null, figures: null, mileage: null, trend: null, sales: null, points: { ...guide().points, status: 'INSUFFICIENT_DATA', count: 0, points: [] } })),
    );

    expect(await screen.findByTestId('bluebook-insufficient')).toBeTruthy();
    expect(screen.getByText('Datos insuficientes')).toBeTruthy();
    expect(screen.getByText(/Solo hay 1 anuncio de Hyundai Tucson 2020 publicado en Motoria\. Damos una cifra a partir de 5 anuncios/)).toBeTruthy();
    expect(screen.queryByTestId('bluebook-median')).toBeNull();
    expect(screen.queryByTestId('trend-line')).toBeNull();
    expect(document.body.textContent).not.toContain('₡');
    expect(screen.getByRole('link', { name: /2019 · 10 anuncios/ })).toBeTruthy();
    expect(screen.getByRole('link', { name: 'Publique el suyo' })).toBeTruthy();
    await waitFor(() => expect(document.head.querySelector('meta[name="robots"]')?.getAttribute('content')).toBe('noindex'));
  });

  it('con solo referencias de mercado muestra el «Precio de referencia Motoria» sin nombrar la fuente ni contar anuncios', async () => {
    renderGuide('/guia-de-precios/hyundai/tucson/2019', () =>
      json(200, guide({
        status: 'REFERENCE_ONLY', listings: 2, sampleLevel: null, source: 'REFERENCE_PRICES', figures: null, mileage: null, trend: null, sales: null,
        reference: { asOf: '2026-11-01', prices: 2, average: 11_700_000, low: 11_400_000, high: 12_000_000 },
      })),
    );

    const block = await screen.findByTestId('bluebook-reference');
    expect(screen.getByText('Precio de referencia Motoria')).toBeTruthy();
    expect(screen.getByText(crc('11 400 000') + ' a ' + crc('12 000 000'), RAW)).toBeTruthy();
    const text = block.textContent ?? '';
    expect(text).toContain('basada en referencias de mercado');
    expect(text).toContain('Calculado por Motoria con anuncios publicados en Motoria y referencias de mercado de anuncios públicos de terceros.');
    expect(text).toContain('Es un precio pedido, no de venta. No es un avalúo.');
    // Ni el nombre de una fuente ni un «N anuncios publicados en Motoria» para lo que son referencias.
    expect(text).not.toMatch(/Fuente|crautos|\d+ anuncios/i);
    expect(screen.queryByTestId('bluebook-median')).toBeNull();
  });

  it('con una sola instantánea explica que la tendencia se está formando', async () => {
    renderGuide('/guia-de-precios/hyundai/tucson/2019', () =>
      json(200, guide({ trend: { series: [{ date: '2026-12-22', median: 11_450_000, listings: 10 }], change30: null, change90: null, since: '2026-12-22', demo: true } })),
    );

    expect(await screen.findByTestId('trend-building')).toBeTruthy();
    expect(screen.getAllByText('Aún sin historia suficiente').length).toBe(2);
    expect(screen.getByText('Datos de demostración: parte de la historia de precios es ficticia.')).toBeTruthy();
    expect(screen.queryByTestId('trend-line')).toBeNull();
  });

  it('los selectores van de marca a modelo y a año, y llevan a la página del año', async () => {
    renderGuide('/guia-de-precios', byYear);

    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('¿Cuánto vale su carro?');
    expect(await screen.findByRole('link', { name: 'Precio del Hyundai Tucson' })).toBeTruthy();
    // Marca, modelo y año son listas con autocompletar: se escribe y se elige de la lista.
    const make = screen.getByRole('combobox', { name: /Marca/ }) as HTMLInputElement;
    const model = screen.getByRole('combobox', { name: /Modelo/ }) as HTMLInputElement;
    const year = screen.getByRole('combobox', { name: /Año/ }) as HTMLInputElement;
    // Los hijos quedan deshabilitados, con una ayuda, hasta elegir el padre.
    expect(model.disabled).toBe(true);
    expect(model.placeholder).toBe('Primero elija la marca');
    expect(year.disabled).toBe(true);
    expect(year.placeholder).toBe('Elija primero el modelo');
    fireEvent.change(make, { target: { value: 'hyun' } });
    fireEvent.click(await screen.findByRole('option', { name: 'Hyundai' }));
    expect(make.value).toBe('Hyundai');
    expect(model.disabled).toBe(false);
    fireEvent.change(model, { target: { value: 'tuc' } });
    fireEvent.click(await screen.findByRole('option', { name: 'Tucson' }));
    expect(year.disabled).toBe(false);
    fireEvent.click(year);
    fireEvent.click(await screen.findByRole('option', { name: '2019 (10 anuncios)' }));
    fireEvent.click(screen.getByRole('button', { name: 'Consultar precio' }));

    await waitFor(() => expect(screen.getByTestId('where').textContent).toBe('/guia-de-precios/hyundai/tucson/2019'));
    expect(await screen.findByTestId('bluebook-result')).toBeTruthy();
  });

  it('una ruta mal formada o una cuota agotada se explican sin romper la página', async () => {
    renderGuide('/guia-de-precios/hyundai/tucson/19', byYear);
    expect(await screen.findByText('No reconocemos esa marca, ese modelo o ese año. Elíjalos de las listas.')).toBeTruthy();
    cleanup();
    renderGuide('/guia-de-precios/hyundai/tucson', () => json(429, { code: 'DAILY_QUOTA_EXCEEDED' }));
    expect(await screen.findByText('Hizo muchas consultas hoy. Vuelva a intentarlo mañana.')).toBeTruthy();
  });

  it('se lee en inglés', async () => {
    await initI18n('es').changeLanguage('en');
    renderGuide('/guia-de-precios/hyundai/tucson/2019', byYear);
    expect(await screen.findByText('Reference of asking prices in the market. It is not an appraisal.', { selector: '.m-bb-disclaimer' })).toBeTruthy();
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('What is a used Hyundai Tucson 2019 worth?');
    expect(screen.getByRole('heading', { name: 'Hyundai Tucson listings published on Motoria' })).toBeTruthy();
    expect(screen.getByRole('link', { name: 'List yours' })).toBeTruthy();
  });
});

describe('BluebookListingLink', () => {
  function renderLink(brand: string | null, model: string | null, year: number | null) {
    render(
      <MemoryRouter>
        <BluebookListingLink brand={brand} model={model} modelYear={year} />
      </MemoryRouter>,
    );
  }

  it('enlaza la ficha con la guía de su modelo y año', () => {
    renderLink('Land Rover', 'Range Rover Sport', 2018);
    expect(screen.getByRole('link', { name: 'Guía de precios de este modelo' }).getAttribute('href')).toBe('/guia-de-precios/land-rover/range-rover-sport/2018');
  });

  it('sin marca o modelo no hay enlace', () => {
    renderLink('Toyota', null, 2018);
    expect(screen.queryByRole('link')).toBeNull();
  });
});
