import { createContext, useContext, useMemo, useRef, type ReactNode } from 'react';
import { ApiClient } from './client';
import { DEFAULT_UPLOAD_LIMITS, type UploadLimits } from './upload';

interface ApiContextValue {
  client: ApiClient;
  uploadLimits: UploadLimits;
  /** Hay token: las consultas que dependen de la persona (p. ej. su carro de Mi Garaje) se repiten al tenerlo. */
  signedIn: boolean;
}

const ApiContext = createContext<ApiContextValue | null>(null);

export interface ApiProviderProps {
  baseUrl: string;
  /** Token de acceso en memoria (react-oidc-context); nunca se lee de localStorage. */
  accessToken: string | undefined;
  uploadLimits?: UploadLimits;
  /** La sesión guardada ya no vale (401 con token): la app la descarta. */
  onUnauthorized?: () => void;
  /** Renueva la sesión en silencio ante un 401 (signinSilent) y devuelve el token nuevo, o undefined. */
  refreshAccessToken?: () => Promise<string | undefined>;
  /** Tiempo máximo de una petición JSON en milisegundos (60 s por defecto). */
  requestTimeoutMs?: number;
  children: ReactNode;
}

export function ApiProvider({
  baseUrl,
  accessToken,
  uploadLimits,
  onUnauthorized,
  refreshAccessToken,
  requestTimeoutMs,
  children,
}: ApiProviderProps) {
  const tokenRef = useRef<string | undefined>(accessToken);
  tokenRef.current = accessToken;
  const signedIn = Boolean(accessToken);
  const unauthorizedRef = useRef(onUnauthorized);
  unauthorizedRef.current = onUnauthorized;
  const refreshRef = useRef(refreshAccessToken);
  refreshRef.current = refreshAccessToken;

  const value = useMemo<ApiContextValue>(
    () => ({
      client: new ApiClient({
        baseUrl,
        getAccessToken: () => tokenRef.current,
        onUnauthorized: () => unauthorizedRef.current?.(),
        refreshAccessToken: async () => {
          const renewed = await refreshRef.current?.();
          // El token renovado se usa de inmediato, sin esperar a que React vuelva a pintar el proveedor.
          if (renewed) tokenRef.current = renewed;
          return renewed;
        },
        timeoutMs: requestTimeoutMs,
      }),
      uploadLimits: uploadLimits ?? DEFAULT_UPLOAD_LIMITS,
      signedIn,
    }),
    [baseUrl, uploadLimits, signedIn, requestTimeoutMs],
  );

  return <ApiContext.Provider value={value}>{children}</ApiContext.Provider>;
}

function useApiContext(): ApiContextValue {
  const value = useContext(ApiContext);
  if (!value) {
    throw new Error('ApiProvider is missing');
  }
  return value;
}

export function useApiClient(): ApiClient {
  return useApiContext().client;
}

export function useUploadLimits(): UploadLimits {
  return useApiContext().uploadLimits;
}

export function useSignedIn(): boolean {
  return useApiContext().signedIn;
}
