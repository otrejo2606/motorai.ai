// @vitest-environment jsdom
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, renderHook, screen } from '@testing-library/react';
import { i18n, initI18n } from '@motoria/i18n';

const authState = {
  isAuthenticated: false,
  isLoading: false,
  activeNavigator: undefined as string | undefined,
  error: undefined as Error | undefined,
  signinRedirect: vi.fn(async (_args?: unknown) => undefined),
  signoutRedirect: vi.fn(async (_args?: unknown) => undefined),
  settings: { authority: 'https://id.example.test/realms/motoria', client_id: 'portal', redirect_uri: 'https://motoria.test/callback' },
};

vi.mock('react-oidc-context', () => ({
  useAuth: () => authState,
  AuthProvider: ({ children }: { children: unknown }) => children,
}));

// UserManager de prueba: anota cada redirección y entrega los metadatos que la prueba indique.
const redirects: Array<{ endpoint: string | undefined; args: Record<string, unknown> }> = [];
let metadata: Record<string, unknown> = {};

vi.mock('oidc-client-ts', async (importOriginal) => {
  const actual = await importOriginal<typeof import('oidc-client-ts')>();
  class FakeUserManager {
    readonly settings: { metadata?: { authorization_endpoint?: string } };
    readonly metadataService = { getMetadata: async () => metadata };
    constructor(settings: { metadata?: { authorization_endpoint?: string } }) {
      this.settings = settings;
    }
    async signinRedirect(args: Record<string, unknown>) {
      redirects.push({ endpoint: this.settings.metadata?.authorization_endpoint, args });
    }
  }
  return { ...actual, UserManager: FakeUserManager };
});

import { AuthButtons, SignOutButton, authLocale, startSignUp, useSignIn, useSignUp } from './auth';

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

beforeEach(async () => {
  authState.isAuthenticated = false;
  authState.signinRedirect.mockClear();
  authState.signoutRedirect.mockClear();
  redirects.length = 0;
  metadata = {};
  await i18n.changeLanguage('es');
});

afterEach(() => cleanup());

describe('idioma del portal en las pantallas de Keycloak (F19)', () => {
  it('authLocale reduce el idioma activo a uno de los que el realm admite', () => {
    expect(authLocale('es')).toBe('es');
    expect(authLocale('en-US')).toBe('en');
    expect(authLocale('es-CR')).toBe('es');
    expect(authLocale('fr')).toBe('es');
    expect(authLocale(undefined)).toBe('es');
    expect(authLocale('en"><script>')).toBe('es');
  });

  it('iniciar sesión envía ui_locales con el idioma activo', async () => {
    const { result } = renderHook(() => useSignIn());
    result.current('/garage');
    expect(authState.signinRedirect).toHaveBeenLastCalledWith({ state: { returnTo: '/garage' }, ui_locales: 'es' });

    await i18n.changeLanguage('en');
    const english = renderHook(() => useSignIn());
    english.result.current('/garage');
    expect(authState.signinRedirect).toHaveBeenLastCalledWith({ state: { returnTo: '/garage' }, ui_locales: 'en' });
  });

  it('registrarse envía ui_locales con prompt=create (Keycloak 26.1 o posterior)', async () => {
    metadata = { prompt_values_supported: ['none', 'create'], authorization_endpoint: 'https://id.example.test/auth' };
    await startSignUp(authState.settings as never, { returnTo: '/' }, 'en');
    expect(redirects).toEqual([{ endpoint: undefined, args: { state: { returnTo: '/' }, prompt: 'create', ui_locales: 'en' } }]);
  });

  it('registrarse envía ui_locales al endpoint de registro (Keycloak 26.0)', async () => {
    metadata = { authorization_endpoint: 'https://id.example.test/realms/motoria/protocol/openid-connect/auth' };
    await startSignUp(authState.settings as never, { returnTo: '/' }, 'en');
    expect(redirects).toEqual([
      {
        endpoint: 'https://id.example.test/realms/motoria/protocol/openid-connect/registrations',
        args: { state: { returnTo: '/' }, ui_locales: 'en' },
      },
    ]);
  });

  it('useSignUp usa el idioma activo y, si falla la configuración del servidor, cae al inicio de sesión con el mismo idioma', async () => {
    await i18n.changeLanguage('en');
    metadata = { authorization_endpoint: 'https://id.example.test/realms/motoria/protocol/openid-connect/auth' };
    const { result } = renderHook(() => useSignUp());
    result.current();
    await vi.waitFor(() => expect(redirects).toHaveLength(1));
    expect(redirects[0]?.args.ui_locales).toBe('en');
  });

  it('cerrar sesión también lleva el idioma (pantalla de confirmación de Keycloak)', async () => {
    await i18n.changeLanguage('en');
    authState.isAuthenticated = true;
    render(
      <>
        <AuthButtons />
        <SignOutButton />
      </>,
    );
    for (const button of screen.getAllByRole('button', { name: 'Sign out' })) fireEvent.click(button);
    expect(authState.signoutRedirect).toHaveBeenCalledTimes(2);
    expect(authState.signoutRedirect).toHaveBeenCalledWith({ extraQueryParams: { ui_locales: 'en' } });
  });
});
