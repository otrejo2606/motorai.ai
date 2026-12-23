import { afterEach, describe, expect, it, vi } from 'vitest';
import { ApiClient, ApiError } from './client';

function respond(status: number, body: unknown = {}) {
  return new Response(status === 204 ? null : JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

afterEach(() => vi.unstubAllGlobals());

describe('ApiClient con una sesión guardada que ya no vale', () => {
  it('una lectura con token rechazado avisa y se repite sin token', async () => {
    const fetchMock = vi.fn().mockResolvedValueOnce(respond(401, { code: 'UNAUTHORIZED' })).mockResolvedValueOnce(respond(200, { ok: true }));
    vi.stubGlobal('fetch', fetchMock);
    const onUnauthorized = vi.fn();
    const client = new ApiClient({ baseUrl: '/api', getAccessToken: () => 'viejo', onUnauthorized });

    await expect(client.get('/listings')).resolves.toEqual({ ok: true });

    expect(onUnauthorized).toHaveBeenCalledTimes(1);
    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect(fetchMock.mock.calls[0][1].headers.Authorization).toBe('Bearer viejo');
    expect(fetchMock.mock.calls[1][1].headers.Authorization).toBeUndefined();
  });

  it('una escritura con token rechazado no se repite: falla con 401', async () => {
    const fetchMock = vi.fn().mockResolvedValue(respond(401, { code: 'UNAUTHORIZED' }));
    vi.stubGlobal('fetch', fetchMock);
    const onUnauthorized = vi.fn();
    const client = new ApiClient({ baseUrl: '/api', getAccessToken: () => 'viejo', onUnauthorized });

    await expect(client.post('/me/favorites', { id: 'x' })).rejects.toBeInstanceOf(ApiError);

    expect(onUnauthorized).toHaveBeenCalledTimes(1);
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it('sin token, un 401 no descarta nada ni se repite', async () => {
    const fetchMock = vi.fn().mockResolvedValue(respond(401, { code: 'UNAUTHORIZED' }));
    vi.stubGlobal('fetch', fetchMock);
    const onUnauthorized = vi.fn();
    const client = new ApiClient({ baseUrl: '/api', getAccessToken: () => undefined, onUnauthorized });

    await expect(client.get('/me/garage')).rejects.toMatchObject({ status: 401 });

    expect(onUnauthorized).not.toHaveBeenCalled();
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it('ante un 401 intenta renovar la sesión una vez y repite con el token nuevo, sin descartar la sesión', async () => {
    const fetchMock = vi.fn().mockResolvedValueOnce(respond(401, { code: 'UNAUTHORIZED' })).mockResolvedValueOnce(respond(200, { ok: true }));
    vi.stubGlobal('fetch', fetchMock);
    const onUnauthorized = vi.fn();
    const refreshAccessToken = vi.fn().mockResolvedValue('nuevo');
    const client = new ApiClient({ baseUrl: '/api', getAccessToken: () => 'viejo', onUnauthorized, refreshAccessToken });

    await expect(client.post('/me/favorites', { id: 1 })).resolves.toEqual({ ok: true });
    expect(refreshAccessToken).toHaveBeenCalledTimes(1);
    expect(onUnauthorized).not.toHaveBeenCalled();
    expect(fetchMock.mock.calls[1][1].headers.Authorization).toBe('Bearer nuevo');
    expect(fetchMock.mock.calls[1][1].method).toBe('POST');
  });

  it('si la renovación falla, descarta la sesión y una lectura se repite sin token', async () => {
    const fetchMock = vi.fn().mockResolvedValueOnce(respond(401, { code: 'UNAUTHORIZED' })).mockResolvedValueOnce(respond(200, { ok: true }));
    vi.stubGlobal('fetch', fetchMock);
    const onUnauthorized = vi.fn();
    const refreshAccessToken = vi.fn().mockRejectedValue(new Error('login_required'));
    const client = new ApiClient({ baseUrl: '/api', getAccessToken: () => 'viejo', onUnauthorized, refreshAccessToken });

    await expect(client.get('/listings')).resolves.toEqual({ ok: true });
    expect(onUnauthorized).toHaveBeenCalledTimes(1);
    expect(fetchMock.mock.calls[1][1].headers.Authorization).toBeUndefined();
  });

  it('si el token renovado también se rechaza, descarta la sesión y no renueva otra vez', async () => {
    const fetchMock = vi.fn().mockResolvedValue(respond(401, { code: 'UNAUTHORIZED' }));
    vi.stubGlobal('fetch', fetchMock);
    const onUnauthorized = vi.fn();
    const refreshAccessToken = vi.fn().mockResolvedValue('nuevo');
    const client = new ApiClient({ baseUrl: '/api', getAccessToken: () => 'viejo', onUnauthorized, refreshAccessToken });

    await expect(client.post('/me/favorites', {})).rejects.toMatchObject({ status: 401 });
    expect(refreshAccessToken).toHaveBeenCalledTimes(1);
    expect(onUnauthorized).toHaveBeenCalledTimes(1);
    expect(fetchMock).toHaveBeenCalledTimes(2);
  });

  it('varias peticiones rechazadas a la vez comparten una sola renovación', async () => {
    const fetchMock = vi.fn((_url: string, init: { headers: Record<string, string> }) =>
      Promise.resolve(init.headers.Authorization === 'Bearer nuevo' ? respond(200, { ok: true }) : respond(401, { code: 'UNAUTHORIZED' })),
    );
    vi.stubGlobal('fetch', fetchMock);
    const refreshAccessToken = vi.fn().mockResolvedValue('nuevo');
    const client = new ApiClient({ baseUrl: '/api', getAccessToken: () => 'viejo', refreshAccessToken });

    await Promise.all([client.get('/a'), client.get('/b'), client.get('/c')]);
    expect(refreshAccessToken).toHaveBeenCalledTimes(1);
  });

  it('una petición que no responde se aborta con TIMEOUT', async () => {
    vi.useFakeTimers();
    const fetchMock = vi.fn(
      (_url: string, init: { signal: AbortSignal }) =>
        new Promise((_resolve, reject) => {
          init.signal.addEventListener('abort', () => reject(new DOMException('Aborted', 'AbortError')));
        }),
    );
    vi.stubGlobal('fetch', fetchMock);
    const client = new ApiClient({ baseUrl: '/api', getAccessToken: () => undefined, timeoutMs: 1000 });

    const pending = expect(client.get('/lento')).rejects.toMatchObject({ status: 0, code: 'TIMEOUT' });
    await vi.advanceTimersByTimeAsync(1001);
    await pending;
    vi.useRealTimers();
  });

  it('el cuerpo binario usa el límite largo de subida, no el de las peticiones JSON', async () => {
    vi.useFakeTimers();
    let aborted = false;
    const fetchMock = vi.fn(
      (_url: string, init: { signal: AbortSignal }) =>
        new Promise((resolve) => {
          init.signal.addEventListener('abort', () => {
            aborted = true;
          });
          setTimeout(() => resolve(respond(200, { ok: true })), 5000);
        }),
    );
    vi.stubGlobal('fetch', fetchMock);
    const client = new ApiClient({ baseUrl: '/api', getAccessToken: () => undefined, timeoutMs: 1000, uploadTimeoutMs: 60000 });

    const pending = client.sendBlob('PUT', '/audio', new Blob(['x']), 'audio/webm');
    await vi.advanceTimersByTimeAsync(5001);
    await expect(pending).resolves.toEqual({ ok: true });
    expect(aborted).toBe(false);
    vi.useRealTimers();
  });

  // F05: fetch resuelve al llegar las cabeceras; el límite debe seguir corriendo mientras se lee el cuerpo.
  function slowBody(status: number) {
    return (_url: string, init: { signal: AbortSignal }) =>
      Promise.resolve({
        ok: status >= 200 && status < 300,
        status,
        body: null,
        text: () => stalled(init.signal),
        json: () => stalled(init.signal),
        blob: () => stalled(init.signal),
      });
  }
  function stalled(signal: AbortSignal) {
    return new Promise((_resolve, reject) => {
      signal.addEventListener('abort', () => reject(new DOMException('Aborted', 'AbortError')));
    });
  }

  it('el límite cubre también la lectura del cuerpo: cabeceras a tiempo y cuerpo colgado terminan en TIMEOUT', async () => {
    vi.useFakeTimers();
    vi.stubGlobal('fetch', vi.fn(slowBody(200)));
    const client = new ApiClient({ baseUrl: '/api', getAccessToken: () => undefined, timeoutMs: 1000 });

    const pending = expect(client.get('/cuerpo-lento')).rejects.toMatchObject({ status: 0, code: 'TIMEOUT' });
    await vi.advanceTimersByTimeAsync(1001);
    await pending;
    vi.useRealTimers();
  });

  it('una descarga binaria con el cuerpo colgado también termina en TIMEOUT', async () => {
    vi.useFakeTimers();
    vi.stubGlobal('fetch', vi.fn(slowBody(200)));
    const client = new ApiClient({ baseUrl: '/api', getAccessToken: () => undefined, timeoutMs: 1000 });

    const pending = expect(client.blob('/informe.pdf')).rejects.toMatchObject({ status: 0, code: 'TIMEOUT' });
    await vi.advanceTimersByTimeAsync(1001);
    await pending;
    vi.useRealTimers();
  });

  it('el cuerpo de un error que no termina de llegar también termina en TIMEOUT', async () => {
    vi.useFakeTimers();
    vi.stubGlobal('fetch', vi.fn(slowBody(500)));
    const client = new ApiClient({ baseUrl: '/api', getAccessToken: () => undefined, timeoutMs: 1000 });

    const pending = expect(client.get('/error-lento')).rejects.toMatchObject({ status: 0, code: 'TIMEOUT' });
    await vi.advanceTimersByTimeAsync(1001);
    await pending;
    vi.useRealTimers();
  });

  it('una respuesta leída a tiempo no deja el temporizador corriendo', async () => {
    vi.useFakeTimers();
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(respond(200, { ok: true })));
    const client = new ApiClient({ baseUrl: '/api', getAccessToken: () => undefined, timeoutMs: 1000 });
    await expect(client.get('/rapido')).resolves.toEqual({ ok: true });
    expect(vi.getTimerCount()).toBe(0);
    vi.useRealTimers();
  });

  it('si la conexión se corta a mitad del cuerpo es NETWORK_ERROR', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue({ ok: true, status: 200, body: null, text: () => Promise.reject(new TypeError('terminated')) }),
    );
    const client = new ApiClient({ baseUrl: '/api', getAccessToken: () => undefined, timeoutMs: 1000 });
    await expect(client.get('/cortado')).rejects.toMatchObject({ status: 0, code: 'NETWORK_ERROR' });
  });
});
