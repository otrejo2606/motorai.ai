// @vitest-environment jsdom
import { describe, expect, it, vi } from 'vitest';
import type { ApiClient } from '@motoria/api';
import { findOpenListingOfVehicle } from './PlateStep';

const listing = (id: string, vehicleId: string | null, status: string) => ({ id, vehicleId, status });

/** Cliente de mentira: cada llamada a /me/listings devuelve la página pedida. */
function clientWith(pages: ReturnType<typeof listing>[][]) {
  const get = vi.fn(async (_path: string, query?: { page?: number }) => ({ items: pages[query?.page ?? 0] ?? [] }));
  return { client: { get } as unknown as ApiClient, get };
}

describe('placa de un vehículo que el vendedor ya tiene en un anuncio', () => {
  it('encuentra el borrador de ese vehículo para retomarlo', async () => {
    const { client, get } = clientWith([[listing('l-1', 'v-9', 'PUBLISHED'), listing('l-2', 'v-1', 'DRAFT')]]);
    await expect(findOpenListingOfVehicle(client, 'v-1')).resolves.toMatchObject({ id: 'l-2', status: 'DRAFT' });
    expect(get).toHaveBeenCalledWith('/me/listings', { page: 0, size: 50 });
  });

  it('un anuncio vendido, vencido o rechazado no impide crear otro', async () => {
    const { client } = clientWith([
      [listing('l-1', 'v-1', 'SOLD'), listing('l-2', 'v-1', 'EXPIRED'), listing('l-3', 'v-1', 'REJECTED')],
    ]);
    await expect(findOpenListingOfVehicle(client, 'v-1')).resolves.toBeNull();
  });

  it('en revisión, publicado o pausado también cuenta como abierto', async () => {
    for (const status of ['PENDING_REVIEW', 'PUBLISHED', 'PAUSED']) {
      const { client } = clientWith([[listing('l-1', 'v-1', status)]]);
      await expect(findOpenListingOfVehicle(client, 'v-1')).resolves.toMatchObject({ status });
    }
  });

  it('sigue a la página siguiente solo cuando la anterior vino llena', async () => {
    const full = Array.from({ length: 50 }, (_, index) => listing('x-' + index, 'otro', 'PUBLISHED'));
    const paged = clientWith([full, [listing('l-51', 'v-1', 'DRAFT')]]);
    await expect(findOpenListingOfVehicle(paged.client, 'v-1')).resolves.toMatchObject({ id: 'l-51' });
    expect(paged.get).toHaveBeenCalledTimes(2);

    const short = clientWith([[listing('l-1', 'otro', 'DRAFT')]]);
    await expect(findOpenListingOfVehicle(short.client, 'v-1')).resolves.toBeNull();
    expect(short.get).toHaveBeenCalledTimes(1);
  });
});
