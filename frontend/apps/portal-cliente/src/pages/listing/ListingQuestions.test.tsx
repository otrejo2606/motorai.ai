// @vitest-environment jsdom
import { afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ApiProvider } from '@motoria/api';
import { initI18n } from '@motoria/i18n';
import { es } from '../../../../../packages/i18n/src/locales/es';
import { ListingQuestions } from './ListingQuestions';
import { SafetyTipsNote, SAFETY_TIPS_PATH } from '../../components/SafetyTips';

const auth = vi.hoisted(() => ({
  isAuthenticated: true,
  isLoading: false,
  user: { profile: { sub: 'buyer-1' } } as { profile: { sub: string } } | null,
  signinRedirect: vi.fn(),
}));
vi.mock('react-oidc-context', () => ({ useAuth: () => auth }));

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  auth.isAuthenticated = true;
  auth.user = { profile: { sub: 'buyer-1' } };
});

const LISTING = '11111111-1111-4111-8111-000000000001';

function json(status: number, body: unknown): Response {
  return new Response(body === undefined ? null : JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

function question(overrides: Record<string, unknown>) {
  return {
    id: 'q-1',
    question: '¿Tiene la RTV al día?',
    askedAt: '2026-12-20T15:00:00Z',
    answer: null,
    answeredAt: null,
    status: null,
    holdReasons: [],
    answerHeld: false,
    answerHoldReasons: [],
    mine: false,
    canAnswer: false,
    canHide: false,
    ...overrides,
  };
}

function show(items: unknown[], onPost?: (url: string, body: unknown) => Response) {
  const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
    const url = String(input);
    if ((init?.method ?? 'GET') === 'GET') return json(200, { items, page: 0, size: 20, total: items.length, dailyLimit: 10 });
    return onPost ? onPost(url, init?.body ? JSON.parse(String(init.body)) : null) : json(204, undefined);
  });
  vi.stubGlobal('fetch', fetchMock);
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <ApiProvider baseUrl="/api" accessToken="token">
      <QueryClientProvider client={client}>
        <MemoryRouter future={{ v7_startTransition: true, v7_relativeSplatPath: true }}>
          <ListingQuestions listingId={LISTING} published />
        </MemoryRouter>
      </QueryClientProvider>
    </ApiProvider>,
  );
  return fetchMock;
}

describe('Preguntas públicas de la ficha', () => {
  it('muestra las preguntas con la respuesta del vendedor y deja preguntar', async () => {
    const fetchMock = show(
      [question({ answer: 'Sí, vence en agosto.', answeredAt: '2026-12-21T15:00:00Z' })],
      (url, body) => {
        expect(url).toContain('/listings/' + LISTING + '/questions');
        expect(body).toEqual({ text: '¿Acepta cambio?' });
        return json(200, question({ id: 'q-2', question: '¿Acepta cambio?', status: 'PUBLISHED', mine: true }));
      },
    );
    expect(await screen.findByText('¿Tiene la RTV al día?')).toBeTruthy();
    expect(screen.getByText('Sí, vence en agosto.')).toBeTruthy();
    fireEvent.change(screen.getByLabelText(es.listingQuestions.label, { exact: false }), {
      target: { value: '¿Acepta cambio?' },
    });
    fireEvent.click(screen.getByRole('button', { name: es.listingQuestions.send }));
    expect(await screen.findByText(es.listingQuestions.sent)).toBeTruthy();
    expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'POST')).toBe(true);
  });

  it('avisa cuando la pregunta queda en revisión y por qué', async () => {
    show([], () =>
      json(200, question({ question: 'Llámeme al 8888-0000', status: 'HELD', holdReasons: ['PHONE'], mine: true })),
    );
    fireEvent.change(await screen.findByLabelText(es.listingQuestions.label, { exact: false }), {
      target: { value: 'Llámeme al 8888-0000' },
    });
    fireEvent.click(screen.getByRole('button', { name: es.listingQuestions.send }));
    expect(await screen.findByText(/parece incluir un teléfono/)).toBeTruthy();
  });

  it('al vendedor le deja responder y ocultar; no le muestra el formulario de preguntar', async () => {
    show([question({ status: 'PUBLISHED', canAnswer: true, canHide: true })]);
    expect(await screen.findByText(es.listingQuestions.sellerIntro)).toBeTruthy();
    expect(screen.queryByRole('button', { name: es.listingQuestions.send })).toBeNull();
    expect(screen.getByRole('button', { name: es.listingQuestions.answer })).toBeTruthy();
    expect(screen.getByRole('button', { name: es.listingQuestions.hide })).toBeTruthy();
    expect(screen.queryByRole('button', { name: /Reportar/ })).toBeNull();
  });

  it('sin sesión invita a iniciar sesión y no deja reportar', async () => {
    auth.isAuthenticated = false;
    auth.user = null;
    show([question({})]);
    expect(await screen.findByRole('button', { name: es.listingQuestions.signIn })).toBeTruthy();
    expect(screen.queryByRole('button', { name: /Reportar/ })).toBeNull();
  });

  it('con sesión deja reportar una pregunta ajena', async () => {
    const fetchMock = show([question({})], () => json(204, undefined));
    fireEvent.click(await screen.findByRole('button', { name: /Reportar la pregunta/ }));
    await waitFor(() => expect(screen.getByText(es.listingQuestions.reported)).toBeTruthy());
    expect(fetchMock.mock.calls.some(([url]) => String(url).endsWith('/questions/q-1/report'))).toBe(true);
  });
});

describe('Consejos de seguridad', () => {
  it('el aviso corto enlaza a la página de consejos', () => {
    render(
      <MemoryRouter future={{ v7_startTransition: true, v7_relativeSplatPath: true }}>
        <SafetyTipsNote />
      </MemoryRouter>,
    );
    const link = screen.getByRole('link', { name: es.safety.link });
    expect(link.getAttribute('href')).toBe(SAFETY_TIPS_PATH);
    expect(screen.getByText(es.safety.short, { exact: false })).toBeTruthy();
  });
});
