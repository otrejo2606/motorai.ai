// @vitest-environment jsdom
import { afterEach, describe, expect, it, vi } from 'vitest';
import { createSessionUserStore } from './auth';

describe('createSessionUserStore', () => {
  afterEach(() => {
    vi.restoreAllMocks();
    window.sessionStorage.clear();
    window.localStorage.clear();
  });

  it('keeps the session in sessionStorage so a reload does not sign the user out', async () => {
    const store = createSessionUserStore();
    await store.set('user:demo', '{"access_token":"x"}');
    expect(window.sessionStorage.getItem('motoria.oidc.user:demo')).toBe('{"access_token":"x"}');
    expect(window.localStorage.length).toBe(0);
    expect(await store.get('user:demo')).toBe('{"access_token":"x"}');
    await store.remove('user:demo');
    expect(window.sessionStorage.getItem('motoria.oidc.user:demo')).toBeNull();
  });

  it('falls back to memory when sessionStorage is not available', async () => {
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('blocked');
    });
    const store = createSessionUserStore();
    vi.restoreAllMocks();
    await store.set('user:demo', 'y');
    expect(await store.get('user:demo')).toBe('y');
    expect(window.sessionStorage.length).toBe(0);
  });
});
