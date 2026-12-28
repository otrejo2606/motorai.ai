// Primero: configura zod antes de que otro módulo cree o use esquemas.
import './zodConfig';
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import { QueryClient } from '@tanstack/react-query';
import { useAuth } from 'react-oidc-context';
import { ApiError, ApiProvider, SessionQueryProvider, configurePaymentDestinations } from '@motoria/api';
import { initI18n, whenI18nReady } from '@motoria/i18n';
import { BuyerLocationProvider, ErrorBoundary, MotoriaAuthProvider, configureErrorReporting } from '@motoria/ui';
import '@motoria/ui/styles.css';
import { App } from './App';
import { appConfig, errorReporting, oidcSettings, paymentDestinations, uploadLimits } from './config';

// Reporte de errores de la interfaz (S03): no hace nada si no hay endpoint configurado.
configureErrorReporting(errorReporting);
initI18n(appConfig.defaultLanguage);
// Procesadores de pago a los que el portal puede llevar a la persona (S01): ver config.ts.
configurePaymentDestinations(paymentDestinations);

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      refetchOnWindowFocus: false,
      retry: (failureCount, error) => {
        if (error instanceof ApiError && error.status >= 400 && error.status < 500) return false;
        return failureCount < 2;
      },
    },
  },
});

function ApiRoot() {
  const auth = useAuth();
  // Un 401 con token significa que la sesión guardada ya no vale (venció, se revocó o Keycloak cambió sus claves):
  // se descarta para que la persona siga navegando como visitante y el encabezado ofrezca «Iniciar sesión».
  const discardSession = () => {
    if (auth.user) void auth.removeUser();
  };
  // Antes de descartarla se intenta renovar una vez en silencio (refresh token): un token vencido a media tarea no
  // debe sacar a la persona de lo que estaba haciendo.
  const renewSession = async () => {
    if (!auth.user) return undefined;
    const renewed = await auth.signinSilent();
    return renewed?.access_token;
  };
  // Identidad de la sesión: al perderla o cambiar de persona se vacía la caché de consultas (SessionQueryProvider) y
  // se descartan las respuestas que venían en camino con el token anterior.
  const sessionKey = auth.user?.profile.sub ?? null;
  return (
    <ApiProvider
      baseUrl={appConfig.apiBaseUrl}
      accessToken={auth.user?.access_token}
      uploadLimits={uploadLimits}
      onUnauthorized={discardSession}
      refreshAccessToken={renewSession}
      requestTimeoutMs={appConfig.requestTimeoutMs}
      sessionKey={sessionKey}
    >
      <SessionQueryProvider client={queryClient} sessionKey={sessionKey}>
        {/* add-ubicacion-cercania: ubicacion del comprador para la busqueda, el inicio, los aliados y el marketplace. */}
        <BuyerLocationProvider signedIn={auth.isAuthenticated}>
          <App />
        </BuyerLocationProvider>
      </SessionQueryProvider>
    </ApiProvider>
  );
}

const container = document.getElementById('root');
if (container) {
  // Con el idioma inicial en inglés, sus textos se descargan aparte: se espera para no pintar en español y cambiar.
  void whenI18nReady().then(() => {
    createRoot(container).render(
      <StrictMode>
        {/* Límite exterior: cubre también el armazón (cabecera, menú); cada ruta tiene además el suyo. */}
        <ErrorBoundary>
          <BrowserRouter>
            <MotoriaAuthProvider settings={oidcSettings}>
              <ApiRoot />
            </MotoriaAuthProvider>
          </BrowserRouter>
        </ErrorBoundary>
      </StrictMode>,
    );
  });
}
