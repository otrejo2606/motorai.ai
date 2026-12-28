// @vitest-environment jsdom
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { initI18n } from '@motoria/i18n';

const authState = {
  isAuthenticated: false,
  isLoading: false,
  activeNavigator: undefined as string | undefined,
  error: undefined as Error | undefined,
  signinRedirect: vi.fn(async (_args?: unknown) => undefined),
  settings: {},
};

vi.mock('react-oidc-context', () => ({
  useAuth: () => authState,
  AuthProvider: ({ children }: { children: unknown }) => children,
}));

import { SignInCallback, registrationEndpoint, setPendingAction, takePendingAction, useSignIn } from './auth';

beforeAll(async () => {
  localStorage.clear();
  await initI18n('es').changeLanguage('es');
});

beforeEach(() => {
  authState.isAuthenticated = false;
  authState.isLoading = false;
  authState.error = undefined;
  authState.signinRedirect.mockClear();
  sessionStorage.clear();
});

afterEach(() => cleanup());

function renderCallback(entry: string) {
  return render(
    <MemoryRouter initialEntries={[entry]}>
      <Routes>
        <Route path="/callback" element={<SignInCallback fallback="/" />} />
        <Route path="/" element={<p>inicio</p>} />
      </Routes>
    </MemoryRouter>,
  );
}

describe('SignInCallback (/callback)', () => {
  it('con la respuesta de Keycloak en la URL y la sesión ya lista NO navega al inicio: espera el returnTo', () => {
    authState.isAuthenticated = true;
    renderCallback('/callback?code=abc&state=xyz');
    expect(screen.queryByText('inicio')).toBeNull();
  });

  it('sin respuesta en la URL (abierta a mano) lleva al destino por defecto', () => {
    authState.isAuthenticated = true;
    renderCallback('/callback');
    expect(screen.getByText('inicio')).toBeTruthy();
  });

  it('con error de inicio de sesión muestra el aviso con «Iniciar sesión»', () => {
    authState.error = new Error('invalid_grant');
    renderCallback('/callback?error=invalid_grant&state=xyz');
    expect(screen.getByRole('button', { name: 'Iniciar sesión' })).toBeTruthy();
    expect(screen.queryByText('inicio')).toBeNull();
  });
});

function SignInProbe({ to }: { to?: string }) {
  const signIn = useSignIn();
  return (
    <>
      <button onClick={signIn}>directo</button>
      <button onClick={() => signIn(to)}>con-ruta</button>
    </>
  );
}

describe('useSignIn', () => {
  it('usado como onClick guarda la página actual como retorno (no el evento)', () => {
    window.history.replaceState({}, '', '/servicios/servicio/42?fecha=2026-01-10');
    render(<SignInProbe />);
    screen.getByText('directo').click();
    expect(authState.signinRedirect).toHaveBeenCalledWith({
      state: { returnTo: '/servicios/servicio/42?fecha=2026-01-10' },
      ui_locales: 'es',
    });
  });

  it('acepta una ruta de retorno explícita', () => {
    render(<SignInProbe to="/mis-servicios" />);
    screen.getByText('con-ruta').click();
    expect(authState.signinRedirect).toHaveBeenCalledWith({ state: { returnTo: '/mis-servicios' }, ui_locales: 'es' });
  });
});

describe('acción pendiente tras iniciar sesión', () => {
  it('se toma una sola vez y solo para el mismo recurso', () => {
    setPendingAction('favorite', 'a1');
    expect(takePendingAction('favorite', 'otro')).toBe(false);
    expect(takePendingAction('favorite', 'a1')).toBe(true);
    expect(takePendingAction('favorite', 'a1')).toBe(false);
  });

  it('caduca a los 15 minutos', () => {
    setPendingAction('favorite', 'a1');
    const now = Date.now();
    vi.spyOn(Date, 'now').mockReturnValue(now + 16 * 60 * 1000);
    expect(takePendingAction('favorite', 'a1')).toBe(false);
    vi.restoreAllMocks();
  });
});

describe('registrationEndpoint', () => {
  it('deriva el endpoint de registro de Keycloak del de autorización', () => {
    expect(registrationEndpoint('https://id.example/realms/motoria/protocol/openid-connect/auth')).toBe(
      'https://id.example/realms/motoria/protocol/openid-connect/registrations',
    );
  });
});
