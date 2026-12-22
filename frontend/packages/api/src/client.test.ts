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
});
