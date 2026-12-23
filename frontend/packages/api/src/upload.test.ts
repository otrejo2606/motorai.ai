import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { ApiClient } from './client';
import { DEFAULT_UPLOAD_LIMITS, uploadFile } from './upload';

/** XMLHttpRequest mínimo: la prueba decide cuándo avanza, termina o se queda colgada la subida. */
class FakeXhr {
  static last: FakeXhr | null = null;
  method = '';
  url = '';
  status = 0;
  withCredentials = true;
  headers: Record<string, string> = {};
  body: unknown = null;
  aborted = false;
  upload: { onprogress: ((event: { loaded: number; total: number; lengthComputable: boolean }) => void) | null } = { onprogress: null };
  onload: (() => void) | null = null;
  onerror: (() => void) | null = null;
  onabort: (() => void) | null = null;

  constructor() {
    FakeXhr.last = this;
  }
  open(method: string, url: string) {
    this.method = method;
    this.url = url;
  }
  setRequestHeader(name: string, value: string) {
    this.headers[name] = value;
  }
  send(body: unknown) {
    this.body = body;
  }
  abort() {
    this.aborted = true;
    this.onabort?.();
  }
  progress(loaded: number, total: number) {
    this.upload.onprogress?.({ loaded, total, lengthComputable: true });
  }
  finish(status: number) {
    this.status = status;
    this.onload?.();
  }
}

const JPEG = new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0]);
const photo = () => new File([JPEG], 'frente.jpg', { type: 'image/jpeg' });
const ticket = { mediaId: 'm-1', uploadUrl: 'https://s3.example.test/bucket/m-1?X-Amz-Signature=abc', uploadHeaders: {} };

function fakeClient() {
  const post = vi.fn(async (path: string) => (path === '/media/uploads' ? ticket : { id: 'm-1' }));
  return { client: { post } as unknown as ApiClient, post };
}

/** Espera a que la subida llegue al PUT (la validación del archivo y el boleto son asíncronos). */
async function untilPut(): Promise<FakeXhr> {
  await vi.waitFor(() => {
    if (!FakeXhr.last || FakeXhr.last.body === null) throw new Error('el PUT todavía no empieza');
  });
  return FakeXhr.last as FakeXhr;
}

beforeEach(() => {
  FakeXhr.last = null;
  vi.stubGlobal('XMLHttpRequest', FakeXhr);
});

afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

describe('uploadFile: subida directa con límites, progreso y cancelación (F05)', () => {
  it('sube con PUT sin credenciales, informa el avance y confirma', async () => {
    const { client, post } = fakeClient();
    const onProgress = vi.fn();
    const result = uploadFile(client, { file: photo(), kind: 'LISTING_PHOTO', photoSlot: 'FRONT', onProgress }, DEFAULT_UPLOAD_LIMITS);
    const xhr = await untilPut();
    expect(xhr.method).toBe('PUT');
    expect(xhr.url).toBe(ticket.uploadUrl);
    expect(xhr.withCredentials).toBe(false);
    expect(xhr.headers['Content-Type']).toBe('image/jpeg');
    xhr.progress(8, 16);
    expect(onProgress).toHaveBeenLastCalledWith({ loaded: 8, total: 16 });
    xhr.finish(200);
    await expect(result).resolves.toEqual({ id: 'm-1' });
    expect(onProgress).toHaveBeenLastCalledWith({ loaded: 16, total: 16 });
    expect(post).toHaveBeenLastCalledWith('/media/m-1/confirm');
  });

  it('una subida sin avance se corta con UPLOAD_TIMEOUT y no se confirma', async () => {
    const { client, post } = fakeClient();
    const result = uploadFile(client, { file: photo(), kind: 'LISTING_PHOTO' }, DEFAULT_UPLOAD_LIMITS, { stallTimeoutMs: 40 });
    const outcome = expect(result).rejects.toMatchObject({ status: 0, code: 'UPLOAD_TIMEOUT' });
    const xhr = await untilPut();
    await outcome;
    expect(xhr.aborted).toBe(true);
    expect(post).toHaveBeenCalledTimes(1);
  });

  it('mientras hay avance no se corta por inactividad, pero sí por el límite total', async () => {
    vi.useFakeTimers();
    const { client } = fakeClient();
    const result = uploadFile(client, { file: photo(), kind: 'LISTING_PHOTO' }, DEFAULT_UPLOAD_LIMITS, {
      stallTimeoutMs: 1000,
      timeoutMs: 5000,
    });
    const outcome = expect(result).rejects.toMatchObject({ code: 'UPLOAD_TIMEOUT' });
    await vi.advanceTimersByTimeAsync(0);
    const xhr = FakeXhr.last as FakeXhr;
    expect(xhr.body).not.toBeNull();
    for (let step = 1; step <= 5; step += 1) {
      await vi.advanceTimersByTimeAsync(900);
      expect(xhr.aborted).toBe(false);
      xhr.progress(step, 16);
    }
    await vi.advanceTimersByTimeAsync(600);
    await outcome;
    expect(xhr.aborted).toBe(true);
  });

  it('cancelar a mitad de la subida la aborta con UPLOAD_CANCELLED y no confirma', async () => {
    const { client, post } = fakeClient();
    const controller = new AbortController();
    const result = uploadFile(client, { file: photo(), kind: 'LISTING_PHOTO', signal: controller.signal }, DEFAULT_UPLOAD_LIMITS);
    const xhr = await untilPut();
    controller.abort();
    await expect(result).rejects.toMatchObject({ status: 0, code: 'UPLOAD_CANCELLED' });
    expect(xhr.aborted).toBe(true);
    expect(post).toHaveBeenCalledTimes(1);
  });

  it('cancelada antes de empezar no pide el boleto de subida', async () => {
    const { client, post } = fakeClient();
    const controller = new AbortController();
    controller.abort();
    await expect(
      uploadFile(client, { file: photo(), kind: 'LISTING_PHOTO', signal: controller.signal }, DEFAULT_UPLOAD_LIMITS),
    ).rejects.toMatchObject({ code: 'UPLOAD_CANCELLED' });
    expect(post).not.toHaveBeenCalled();
    expect(FakeXhr.last).toBeNull();
  });

  it('un rechazo del almacenamiento es UPLOAD_FAILED con su estado', async () => {
    const { client } = fakeClient();
    const result = uploadFile(client, { file: photo(), kind: 'LISTING_PHOTO' }, DEFAULT_UPLOAD_LIMITS);
    const xhr = await untilPut();
    xhr.finish(403);
    await expect(result).rejects.toMatchObject({ status: 403, code: 'UPLOAD_FAILED' });
  });

  it('un fallo de red es UPLOAD_FAILED', async () => {
    const { client } = fakeClient();
    const result = uploadFile(client, { file: photo(), kind: 'LISTING_PHOTO' }, DEFAULT_UPLOAD_LIMITS);
    const xhr = await untilPut();
    xhr.onerror?.();
    await expect(result).rejects.toMatchObject({ status: 0, code: 'UPLOAD_FAILED' });
  });
});
