// @vitest-environment jsdom
import { StrictMode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { act, cleanup, renderHook, waitFor } from '@testing-library/react';
import { PHOTO_UPLOAD_CONCURRENCY, PhotoQueue, useObjectUrls, usePhotoQueue, type PhotoQueueJob } from './photoQueue';

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

const file = (name: string) => new File(['x'], name, { type: 'image/jpeg' });

/** Trabajo controlado por la prueba: cada subida queda pendiente hasta que la prueba la resuelve o la rechaza. */
function controlledJobs() {
  const jobs: Array<{ slot: string; context: Parameters<PhotoQueueJob>[1]; resolve: () => void; reject: (error: unknown) => void }> = [];
  const run: PhotoQueueJob = (item, context) =>
    new Promise<void>((resolve, reject) => {
      jobs.push({ slot: item.slot, context, resolve, reject });
      context.signal.addEventListener('abort', () => reject(new Error('abortada')));
    });
  return { jobs, run };
}

const statuses = (queue: PhotoQueue) => queue.getSnapshot().map((item) => item.slot + ':' + item.status);
const flush = () => new Promise((done) => setTimeout(done, 0));

describe('cola de subida de fotos (F05)', () => {
  it('sube varias a la vez, pero nunca más del límite', async () => {
    const { jobs, run } = controlledJobs();
    const queue = new PhotoQueue(run);
    expect(PHOTO_UPLOAD_CONCURRENCY).toBeGreaterThanOrEqual(2);
    expect(PHOTO_UPLOAD_CONCURRENCY).toBeLessThanOrEqual(3);
    (['FRONT', 'REAR', 'LEFT', 'RIGHT', 'ENGINE'] as const).forEach((slot) => queue.enqueue(slot, file(slot)));
    expect(jobs).toHaveLength(PHOTO_UPLOAD_CONCURRENCY);
    expect(queue.getSnapshot().filter((item) => item.status === 'uploading')).toHaveLength(PHOTO_UPLOAD_CONCURRENCY);
    expect(queue.getSnapshot().filter((item) => item.status === 'queued')).toHaveLength(5 - PHOTO_UPLOAD_CONCURRENCY);
    jobs[0]?.resolve();
    await flush();
    expect(jobs).toHaveLength(PHOTO_UPLOAD_CONCURRENCY + 1);
  });

  it('una subida atascada no detiene a las demás', async () => {
    const { jobs, run } = controlledJobs();
    const queue = new PhotoQueue(run, 2);
    (['FRONT', 'REAR', 'LEFT', 'RIGHT'] as const).forEach((slot) => queue.enqueue(slot, file(slot)));
    // FRONT nunca termina; las otras tres pasan por el segundo carril.
    jobs[1]?.resolve();
    await flush();
    jobs[2]?.resolve();
    await flush();
    jobs[3]?.resolve();
    await flush();
    expect(statuses(queue)).toEqual(['FRONT:uploading']);
  });

  it('un fallo queda anotado con su error, deja pasar a la siguiente y se puede reintentar', async () => {
    const { jobs, run } = controlledJobs();
    const queue = new PhotoQueue(run, 1);
    queue.enqueue('FRONT', file('a.jpg'));
    queue.enqueue('REAR', file('b.jpg'));
    const boom = new Error('UPLOAD_TIMEOUT');
    jobs[0]?.reject(boom);
    await flush();
    expect(statuses(queue)).toEqual(['FRONT:failed', 'REAR:uploading']);
    expect(queue.getSnapshot()[0]?.error).toBe(boom);
    const failed = queue.getSnapshot()[0];
    queue.retry(failed?.id ?? '');
    expect(statuses(queue)).toEqual(['FRONT:queued', 'REAR:uploading']);
    jobs[1]?.resolve();
    await flush();
    expect(statuses(queue)).toEqual(['FRONT:uploading']);
    jobs[2]?.resolve();
    await flush();
    expect(statuses(queue)).toEqual([]);
  });

  it('cancelar aborta esa subida, libera el carril y permite reintentarla o quitarla', async () => {
    const { jobs, run } = controlledJobs();
    const queue = new PhotoQueue(run, 1);
    queue.enqueue('FRONT', file('a.jpg'));
    queue.enqueue('REAR', file('b.jpg'));
    const first = queue.getSnapshot()[0];
    queue.cancel(first?.id ?? '');
    expect(jobs[0]?.context.signal.aborted).toBe(true);
    await flush();
    expect(statuses(queue)).toEqual(['FRONT:cancelled', 'REAR:uploading']);
    queue.dismiss(first?.id ?? '');
    expect(statuses(queue)).toEqual(['REAR:uploading']);
  });

  it('cancelar una foto que aún espera no la sube', async () => {
    const { jobs, run } = controlledJobs();
    const queue = new PhotoQueue(run, 1);
    queue.enqueue('FRONT', file('a.jpg'));
    queue.enqueue('REAR', file('b.jpg'));
    queue.cancel(queue.getSnapshot()[1]?.id ?? '');
    jobs[0]?.resolve();
    await flush();
    expect(jobs).toHaveLength(1);
    expect(statuses(queue)).toEqual(['REAR:cancelled']);
  });

  it('informa el avance y la etapa de revisión de cada foto', () => {
    const { jobs, run } = controlledJobs();
    const queue = new PhotoQueue(run);
    queue.enqueue('FRONT', file('a.jpg'));
    jobs[0]?.context.onProgress(0.4);
    expect(queue.getSnapshot()[0]).toMatchObject({ status: 'uploading', progress: 0.4 });
    jobs[0]?.context.onChecking();
    expect(queue.getSnapshot()[0]).toMatchObject({ status: 'checking', progress: 1 });
  });

  it('una foto nueva para el mismo ángulo reemplaza a la anterior (la cancela)', async () => {
    const { jobs, run } = controlledJobs();
    const queue = new PhotoQueue(run);
    queue.enqueue('FRONT', file('vieja.jpg'));
    queue.enqueue('FRONT', file('nueva.jpg'));
    expect(jobs[0]?.context.signal.aborted).toBe(true);
    await flush();
    expect(queue.getSnapshot().map((item) => item.file.name)).toEqual(['nueva.jpg']);
  });
});

describe('usePhotoQueue con StrictMode (F11)', () => {
  it('tras el montaje doble de desarrollo, la cola sigue actualizando su estado al terminar', async () => {
    const { jobs, run } = controlledJobs();
    const { result } = renderHook(() => usePhotoQueue(run), { wrapper: StrictMode });
    act(() => result.current.enqueue('FRONT', file('a.jpg')));
    expect(result.current.items.map((item) => item.status)).toEqual(['uploading']);
    expect(result.current.active).toEqual(['FRONT']);
    await act(async () => {
      jobs[0]?.reject(new Error('falló'));
      await flush();
    });
    expect(result.current.items.map((item) => item.status)).toEqual(['failed']);
    act(() => result.current.retry(result.current.items[0]?.id ?? ''));
    await act(async () => {
      jobs[1]?.resolve();
      await flush();
    });
    await waitFor(() => expect(result.current.items).toEqual([]));
    expect(result.current.active).toEqual([]);
  });
});

describe('useObjectUrls: URLs de objeto de las vistas previas (F09)', () => {
  function stubUrls() {
    let next = 0;
    const create = vi.fn(() => 'blob:prueba/' + String((next += 1)));
    const revoke = vi.fn();
    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: create, revokeObjectURL: revoke }));
    return { create, revoke };
  }

  it('revoca una URL en cuanto deja de usarse, sin esperar a salir de la pantalla', () => {
    const { revoke } = stubUrls();
    const { result } = renderHook(() => useObjectUrls());
    const first = result.current.create(file('a.jpg'));
    const second = result.current.create(file('b.jpg'));
    result.current.revoke(first);
    expect(revoke).toHaveBeenCalledTimes(1);
    expect(revoke).toHaveBeenCalledWith(first);
    result.current.revoke(first);
    expect(revoke).toHaveBeenCalledTimes(1);
    expect(second).not.toBe(first);
  });

  it('al salir de la pantalla revoca las que queden y ya no crea más', () => {
    const { create, revoke } = stubUrls();
    const { result, unmount } = renderHook(() => useObjectUrls());
    const kept = result.current.create(file('a.jpg'));
    unmount();
    expect(revoke).toHaveBeenCalledWith(kept);
    create.mockClear();
    expect(result.current.create(file('tarde.jpg'))).toBeNull();
    expect(create).not.toHaveBeenCalled();
  });

  it('con StrictMode sigue creando URLs después del montaje doble', () => {
    stubUrls();
    const { result } = renderHook(() => useObjectUrls(), { wrapper: StrictMode });
    expect(result.current.create(file('a.jpg'))).toMatch(/^blob:/);
  });
});
