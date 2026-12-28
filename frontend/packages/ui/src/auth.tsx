import { useEffect, useMemo, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Navigate, useLocation, useNavigate } from 'react-router-dom';
import { AuthProvider, useAuth } from 'react-oidc-context';
import { SUPPORTED_LANGUAGES } from '@motoria/i18n';
import { InMemoryWebStorage, UserManager, WebStorageStateStore, type User, type UserManagerSettings } from 'oidc-client-ts';

/**
 * Almacén de la sesión: sessionStorage de la pestaña, para que recargar la página (F5) no cierre la sesión.
 * Se borra al cerrar la pestaña y nunca va a localStorage. Si el navegador no da sessionStorage
 * (modo privado estricto o pruebas), se usa la memoria como antes.
 */
export function createSessionUserStore(): WebStorageStateStore {
  try {
    const probe = '__motoria_probe__';
    window.sessionStorage.setItem(probe, '1');
    window.sessionStorage.removeItem(probe);
    return new WebStorageStateStore({ store: window.sessionStorage, prefix: 'motoria.oidc.' });
  } catch {
    return new WebStorageStateStore({ store: new InMemoryWebStorage() });
  }
}
import { Alert, Card, Loading } from './components/feedback';
import { Button } from './components/forms';

/**
 * Configuracion OIDC de Keycloak (realm motoria), leida de variables VITE_ por cada app.
 * Cliente publico con authorization code y PKCE (oidc-client-ts usa PKCE por defecto).
 */
export interface OidcSettings {
  authority: string;
  clientId: string;
  redirectUri: string;
  postLogoutRedirectUri: string;
  scope: string;
  /** Ruta con puntos del claim de roles en el token; en Keycloak, realm_access.roles. */
  rolesClaim: string;
}

export const DEFAULT_ROLES_CLAIM = 'realm_access.roles';

interface ReturnState {
  returnTo?: string;
}

/**
 * Solo rutas internas, para no abrir una redireccion a otro sitio. Se rechazan la barra invertida (los navegadores
 * la tratan como «/», asi «/\\evil.example» seria «//evil.example») y los caracteres de control (tabulador, saltos de
 * linea), que el analizador de URL descarta y permiten el mismo truco.
 */
export function safeReturnTo(state: unknown): string {
  const value = (state as ReturnState | undefined)?.returnTo;
  if (
    typeof value === 'string' &&
    value.startsWith('/') &&
    !value.startsWith('//') &&
    !value.includes('\\') &&
    !/[\u0000-\u001f\u007f]/.test(value)
  ) {
    return value;
  }
  return '/';
}

/**
 * Proveedor OIDC. El usuario y su token viven en el sessionStorage de la pestaña (sobreviven a F5 y se
 * borran al cerrarla); nada se escribe en localStorage. Debe ir dentro del BrowserRouter.
 */
export function MotoriaAuthProvider({ settings, children }: { settings: OidcSettings; children: ReactNode }) {
  const navigate = useNavigate();
  const userStore = useMemo(() => createSessionUserStore(), []);
  return (
    <AuthProvider
      authority={settings.authority}
      client_id={settings.clientId}
      redirect_uri={settings.redirectUri}
      post_logout_redirect_uri={settings.postLogoutRedirectUri}
      scope={settings.scope}
      response_type="code"
      userStore={userStore}
      automaticSilentRenew
      // Al cerrar sesion se revocan en Keycloak el access token y el refresh token (ademas, el realm rota los
      // refresh tokens: revokeRefreshToken=true). Los tokens viven en sessionStorage: ver deploy/prod/README.md.
      revokeTokensOnSignout
      revokeTokenTypes={['access_token', 'refresh_token']}
      onSigninCallback={(user: User | void) => {
        navigate(safeReturnTo(user ? user.state : undefined), { replace: true });
      }}
    >
      {children}
    </AuthProvider>
  );
}

function normalizeRoles(value: unknown): string[] {
  const raw: unknown[] = Array.isArray(value) ? value : typeof value === 'string' ? value.split(',') : [];
  return raw
    .filter((item): item is string => typeof item === 'string')
    .map((item) => {
      const trimmed = item.trim();
      const slash = trimmed.lastIndexOf('/');
      return (slash >= 0 ? trimmed.slice(slash + 1) : trimmed).toUpperCase();
    })
    .filter(Boolean);
}

function decodeJwtPayload(token: string | undefined): Record<string, unknown> | null {
  if (!token) return null;
  const part = token.split('.')[1];
  if (!part) return null;
  try {
    const base64 = part.replace(/-/g, '+').replace(/_/g, '/');
    const padded = base64 + '='.repeat((4 - (base64.length % 4)) % 4);
    return JSON.parse(atob(padded)) as Record<string, unknown>;
  } catch {
    return null;
  }
}

/** Lee un claim por ruta con puntos, por ejemplo realm_access.roles. */
function readClaim(source: Record<string, unknown> | null | undefined, path: string): unknown {
  let current: unknown = source;
  for (const part of path.split('.')) {
    if (current === null || typeof current !== 'object') return undefined;
    current = (current as Record<string, unknown>)[part];
  }
  return current;
}

/**
 * Roles leidos del access token de Keycloak (realm_access.roles) y, si no estan, del id_token.
 * Solo sirven para la interfaz: el backend vuelve a autorizar cada llamada.
 */
export function useRoles(rolesClaim: string): string[] {
  const auth = useAuth();
  const user = auth.user;
  return useMemo(() => {
    if (!user) return [];
    const fromAccessToken = normalizeRoles(readClaim(decodeJwtPayload(user.access_token), rolesClaim));
    if (fromAccessToken.length > 0) return fromAccessToken;
    return normalizeRoles(readClaim(user.profile as Record<string, unknown>, rolesClaim));
  }, [user, rolesClaim]);
}

/**
 * Idioma para las pantallas de Keycloak (inicio de sesión, registro, recuperación de contraseña, errores): el idioma
 * activo del portal reducido a uno de los que el realm admite (es, en). Viaja en el parámetro OIDC `ui_locales`; sin
 * él, Keycloak elige por su cookie o por el idioma del navegador y puede no coincidir con el del portal. La
 * recuperación de contraseña se abre desde el inicio de sesión de Keycloak y hereda su idioma.
 */
export function authLocale(language: string | null | undefined): string {
  const base = (language ?? '').split(/[-_]/)[0]?.toLowerCase() ?? '';
  return (SUPPORTED_LANGUAGES as readonly string[]).includes(base) ? base : SUPPORTED_LANGUAGES[0];
}

/** `ui_locales` según el idioma activo de i18n. */
function useAuthLocale(): string {
  const { i18n } = useTranslation();
  return authLocale(i18n.resolvedLanguage ?? i18n.language);
}

function currentReturnState(): ReturnState {
  return { returnTo: window.location.pathname + window.location.search + window.location.hash };
}

/**
 * Inicia sesión y vuelve a la página actual (o a `returnTo`, una ruta interna). Todos los botones «Iniciar sesión»
 * del portal deben usar este helper: un signinRedirect() sin state deja a la persona en el inicio.
 */
export function useSignIn() {
  const auth = useAuth();
  const locale = useAuthLocale();
  // Admite usarse directo como onClick: el evento del clic no es una ruta y se ignora.
  return (returnTo?: unknown) => {
    const state = typeof returnTo === 'string' ? { returnTo } : currentReturnState();
    void auth.signinRedirect({ state, ui_locales: locale });
  };
}

/** Endpoint de registro de Keycloak, hermano del de autorización (…/protocol/openid-connect/registrations). */
export function registrationEndpoint(authorizationEndpoint: string): string {
  return authorizationEndpoint.replace(/\/auth(\?.*)?$/, '/registrations');
}

/**
 * Abre el formulario de registro de Keycloak, sin pantalla propia. Si el servidor anuncia el parámetro estándar
 * OIDC prompt=create (Keycloak 26.1 o posterior) se usa ese; si no (Keycloak 26.0 lo ignora y muestra el inicio de
 * sesión), se envía la misma solicitud al endpoint de registro del realm. En ambos casos el retorno es el normal:
 * /callback con el código y el state, que atiende el UserManager principal. `uiLocales` es el idioma del formulario.
 */
export async function startSignUp(settings: UserManagerSettings, state: unknown, uiLocales?: string): Promise<void> {
  const locale = uiLocales ? { ui_locales: uiLocales } : {};
  const manager = new UserManager(settings);
  const metadata = await manager.metadataService.getMetadata();
  const promptValues = (metadata as { prompt_values_supported?: unknown }).prompt_values_supported;
  if (Array.isArray(promptValues) && promptValues.includes('create')) {
    await manager.signinRedirect({ state, prompt: 'create', ...locale });
    return;
  }
  const authorizationEndpoint = metadata.authorization_endpoint;
  if (!authorizationEndpoint) {
    await manager.signinRedirect({ state, ...locale });
    return;
  }
  const registration = new UserManager({
    ...settings,
    metadata: { ...metadata, authorization_endpoint: registrationEndpoint(authorizationEndpoint) },
  });
  await registration.signinRedirect({ state, ...locale });
}

export function useSignUp() {
  const auth = useAuth();
  const locale = useAuthLocale();
  return () => {
    const state = currentReturnState();
    // Si no se pudo leer la configuración del servidor, se cae al inicio de sesión (que enlaza al registro).
    startSignUp(auth.settings, state, locale).catch(() => auth.signinRedirect({ state, ui_locales: locale }));
  };
}

/** Cierra la sesión en Keycloak; su pantalla de confirmación, si aparece, sale en el idioma del portal. */
export function useSignOut() {
  const auth = useAuth();
  const locale = useAuthLocale();
  return () => {
    void auth.signoutRedirect({ extraQueryParams: { ui_locales: locale } });
  };
}

/**
 * Acción pendiente sencilla que se retoma al volver de iniciar sesión (por ejemplo, guardar un favorito). Vive en
 * el sessionStorage de la pestaña, sin datos personales: solo el tipo de acción y el id público del recurso.
 */
const PENDING_ACTION_KEY = 'motoria.pendingAction';
const PENDING_ACTION_MAX_AGE_MS = 15 * 60 * 1000;

export function setPendingAction(type: string, id: string): void {
  try {
    window.sessionStorage.setItem(PENDING_ACTION_KEY, JSON.stringify({ type, id, at: Date.now() }));
  } catch {
    // Sin almacenamiento: la persona repite la acción tras iniciar sesión.
  }
}

/** Devuelve true (y la borra) si hay una acción pendiente reciente de ese tipo para ese recurso. */
export function takePendingAction(type: string, id: string): boolean {
  try {
    const raw = window.sessionStorage.getItem(PENDING_ACTION_KEY);
    if (!raw) return false;
    const parsed = JSON.parse(raw) as { type?: unknown; id?: unknown; at?: unknown };
    const fresh = typeof parsed.at === 'number' && Date.now() - parsed.at < PENDING_ACTION_MAX_AGE_MS;
    if (!fresh) {
      window.sessionStorage.removeItem(PENDING_ACTION_KEY);
      return false;
    }
    if (parsed.type !== type || parsed.id !== id) return false;
    window.sessionStorage.removeItem(PENDING_ACTION_KEY);
    return true;
  } catch {
    return false;
  }
}

/**
 * Ruta /callback. Mientras la URL trae la respuesta de Keycloak (code/state) solo se espera: el destino lo decide
 * onSigninCallback con el returnTo guardado. Antes esta ruta navegaba al inicio en cuanto había sesión y pisaba el
 * retorno (React Router aplica la navegación como transición, después de que la sesión ya está en el estado).
 */
export function SignInCallback({ fallback = '/' }: { fallback?: string }) {
  const auth = useAuth();
  const location = useLocation();
  const navigate = useNavigate();
  const params = new URLSearchParams(location.search);
  const hasResponse = params.has('code') || params.has('state') || params.has('error');
  const waiting = hasResponse && !auth.error;
  useEffect(() => {
    if (!waiting) return undefined;
    // Red de seguridad: una URL /callback vieja o abierta a mano no debe dejar la pantalla esperando para siempre.
    const timer = window.setTimeout(() => navigate(fallback, { replace: true }), 15000);
    return () => window.clearTimeout(timer);
  }, [waiting, navigate, fallback]);
  if (auth.error) {
    return (
      <RequireAuth>
        <Navigate to={fallback} replace />
      </RequireAuth>
    );
  }
  if (waiting || auth.isLoading || auth.activeNavigator) {
    return <Loading />;
  }
  return <Navigate to={fallback} replace />;
}

export function RequireAuth({ children }: { children: ReactNode }) {
  const auth = useAuth();
  const { t } = useTranslation();
  const signIn = useSignIn();
  if (auth.isLoading || auth.activeNavigator) {
    return <Loading label={t('auth.checking')} />;
  }
  if (auth.error) {
    return (
      <Alert tone="error" title={t('auth.errorTitle')}>
        <Button onClick={signIn}>{t('auth.signIn')}</Button>
      </Alert>
    );
  }
  if (!auth.isAuthenticated) {
    return (
      <Card title={t('auth.requiredTitle')} actions={<Button onClick={signIn}>{t('auth.signIn')}</Button>}>
        <p>{t('auth.requiredBody')}</p>
      </Card>
    );
  }
  return <>{children}</>;
}

export function RequireRole({ anyOf, rolesClaim, children }: { anyOf: string[]; rolesClaim: string; children: ReactNode }) {
  const roles = useRoles(rolesClaim);
  const { t } = useTranslation();
  return (
    <RequireAuth>
      {anyOf.some((role) => roles.includes(role)) ? (
        children
      ) : (
        <Alert tone="error" title={t('auth.forbiddenTitle')}>
          <p>{t('auth.forbiddenBody')}</p>
        </Alert>
      )}
    </RequireAuth>
  );
}

export function AuthButtons({ allowSignUp = false, signOutInMenu = false }: { allowSignUp?: boolean; signOutInMenu?: boolean }) {
  const auth = useAuth();
  const { t } = useTranslation();
  const signIn = useSignIn();
  const signUp = useSignUp();
  const signOut = useSignOut();
  if (auth.isLoading) return null;
  if (auth.isAuthenticated) {
    // Con signOutInMenu, «Cerrar sesión» va dentro del menú de la cuenta (SignOutButton).
    if (signOutInMenu) return null;
    return (
      <Button variant="secondary" onClick={signOut}>
        {t('auth.signOut')}
      </Button>
    );
  }
  return (
    <>
      <Button onClick={signIn}>{t('auth.signIn')}</Button>
      {allowSignUp ? (
        <Button variant="secondary" onClick={signUp}>
          {t('auth.signUp')}
        </Button>
      ) : null}
    </>
  );
}

/** «Cerrar sesión» como elemento del menú de la cuenta del portal. */
export function SignOutButton() {
  const auth = useAuth();
  const { t } = useTranslation();
  const signOut = useSignOut();
  if (!auth.isAuthenticated) return null;
  return (
    <button type="button" className="m-nav__link m-account__signout" onClick={signOut}>
      {t('auth.signOut')}
    </button>
  );
}
