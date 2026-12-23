// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest';
import { cleanup, render, screen, waitFor } from '@testing-library/react';
import { QueryClient, useQuery } from '@tanstack/react-query';
import { ApiClient, ApiError } from './client';
import { SessionQueryProvider, purgeSessionCache } from './sessionCache';

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

function newClient() {
  return new QueryClient({ defaultOptions: { queries: { retry: false } } });
}

function deferred<T>() {
  let resolve!: (value: T) => void;
  const promise = new Promise<T>((done) => {
    resolve = done;
  });
  return { promise, resolve };
}

function Listing({ fetcher }: { fetcher: () => Promise<{ owner: string }> }) {
  // placeholderData como en las listas del portal: el observador recuerda el último dato y lo mostraría al recargar.
  const query = useQuery({ queryKey: ['listing', '1'], queryFn: fetcher, placeholderData: (previous) => previous });
  return <p data-testid="owner">{query.data ? query.data.owner : 'sin datos'}</p>;
}

function Harness({ queryClient, sessionKey, fetcher }: { queryClient: QueryClient; sessionKey: string | null; fetcher: () => Promise<{ owner: string }> }) {
  return (
    <SessionQueryProvider client={queryClient} sessionKey={sessionKey}>
      <Listing fetcher={fetcher} />
    </SessionQueryProvider>
  );
}

describe('caché de consultas al descartar la sesión (F01)', () => {
  it('al pasar a anónimo borra los datos de la sesión anterior y vuelve a pedir lo que está en pantalla', async () => {
    const queryClient = newClient();
    // Consulta que no está en pantalla (perfil) y otra que sí (la ficha, con los datos que recibió su dueño).
    queryClient.setQueryData(['me', 'profile'], { email: 'duena@example.com' });
    let session: string | null = 'sub-a';
    const fetcher = vi.fn(async () => ({ owner: session ? 'datos privados de ' + session : 'vista pública' }));
    const view = render(<Harness queryClient={queryClient} sessionKey="sub-a" fetcher={fetcher} />);
    await waitFor(() => expect(screen.getByTestId('owner').textContent).toBe('datos privados de sub-a'));

    session = null;
    view.rerender(<Harness queryClient={queryClient} sessionKey={null} fetcher={fetcher} />);

    // Ya en el mismo pintado no queda el dato privilegiado en pantalla ni en la caché.
    expect(screen.getByTestId('owner').textContent).not.toContain('sub-a');
    expect(queryClient.getQueryData(['me', 'profile'])).toBeUndefined();
    await waitFor(() => expect(screen.getByTestId('owner').textContent).toBe('vista pública'));
    expect(JSON.stringify(queryClient.getQueryCache().getAll().map((query) => query.state.data))).not.toContain('sub-a');
  });

  it('al cambiar de persona (otro sub) también se limpia', async () => {
    const queryClient = newClient();
    queryClient.setQueryData(['me', 'consents'], ['de la persona A']);
    const fetcher = vi.fn(async () => ({ owner: 'x' }));
    const view = render(<Harness queryClient={queryClient} sessionKey="sub-a" fetcher={fetcher} />);
    view.rerender(<Harness queryClient={queryClient} sessionKey="sub-b" fetcher={fetcher} />);
    expect(queryClient.getQueryData(['me', 'consents'])).toBeUndefined();
  });

  it('iniciar sesión desde anónimo no borra el catálogo público ya cargado', () => {
    const queryClient = newClient();
    queryClient.setQueryData(['catalog', 'brands'], ['Toyota']);
    const fetcher = vi.fn(async () => ({ owner: 'x' }));
    const view = render(<Harness queryClient={queryClient} sessionKey={null} fetcher={fetcher} />);
    view.rerender(<Harness queryClient={queryClient} sessionKey="sub-a" fetcher={fetcher} />);
    expect(queryClient.getQueryData(['catalog', 'brands'])).toEqual(['Toyota']);
  });

  it('una respuesta pendiente de la sesión anterior no vuelve a poblar la caché', async () => {
    const queryClient = newClient();
    const pending = deferred<{ owner: string }>();
    const fetcher = vi
      .fn<() => Promise<{ owner: string }>>()
      .mockImplementationOnce(() => pending.promise)
      .mockImplementation(async () => ({ owner: 'vista pública' }));
    const view = render(<Harness queryClient={queryClient} sessionKey="sub-a" fetcher={fetcher} />);
    await waitFor(() => expect(fetcher).toHaveBeenCalledTimes(1));

    view.rerender(<Harness queryClient={queryClient} sessionKey={null} fetcher={fetcher} />);
    await waitFor(() => expect(screen.getByTestId('owner').textContent).toBe('vista pública'));
    // La respuesta de la sesión anterior llega tarde: se descarta.
    pending.resolve({ owner: 'datos privados de sub-a' });
    await new Promise((done) => setTimeout(done, 0));
    expect(screen.getByTestId('owner').textContent).toBe('vista pública');
    expect(queryClient.getQueryData(['listing', '1'])).toEqual({ owner: 'vista pública' });
  });

  it('purgeSessionCache también descarta las mutaciones guardadas', () => {
    const queryClient = newClient();
    queryClient.getMutationCache().build(queryClient, { mutationKey: ['x'] });
    expect(queryClient.getMutationCache().getAll()).toHaveLength(1);
    purgeSessionCache(queryClient);
    expect(queryClient.getMutationCache().getAll()).toHaveLength(0);
  });
});

describe('ApiClient: respuesta con token de una sesión que ya cambió (F01)', () => {
  it('se rechaza con SESSION_CHANGED y no entrega el cuerpo', async () => {
    let epoch = 1;
    const body = deferred<Response>();
    vi.stubGlobal('fetch', vi.fn(() => body.promise));
    const client = new ApiClient({ baseUrl: '/api', getAccessToken: () => 'token-a', getSessionEpoch: () => epoch });
    const request = client.get('/me/profile');
    epoch = 2;
    body.resolve(new Response(JSON.stringify({ email: 'duena@example.com' }), { status: 200 }));
    await expect(request).rejects.toMatchObject({ code: 'SESSION_CHANGED' });
    await expect(request).rejects.toBeInstanceOf(ApiError);
  });

  it('una respuesta anónima se entrega aunque la sesión haya cambiado', async () => {
    let epoch = 1;
    const body = deferred<Response>();
    vi.stubGlobal('fetch', vi.fn(() => body.promise));
    const client = new ApiClient({ baseUrl: '/api', getAccessToken: () => undefined, getSessionEpoch: () => epoch });
    const request = client.get('/catalog/brands');
    epoch = 2;
    body.resolve(new Response(JSON.stringify(['Toyota']), { status: 200 }));
    await expect(request).resolves.toEqual(['Toyota']);
  });
});
