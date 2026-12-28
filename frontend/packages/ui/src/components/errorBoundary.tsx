import { Component, Suspense, lazy, type ComponentType, type ErrorInfo, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { reportError } from '../errorReporting';
import { Loading } from './feedback';
import { Button } from './forms';

/** Pantalla de error general: explica qué pasó y ofrece recargar o volver al inicio. */
export function ErrorScreen({ onReload }: { onReload?: () => void }) {
  const { t } = useTranslation();
  const reload = onReload ?? (() => window.location.reload());
  return (
    <div className="m-error-screen" role="alert">
      <h1 className="m-error-screen__title">{t('errorBoundary.title')}</h1>
      <p className="m-error-screen__body">{t('errorBoundary.body')}</p>
      <div className="m-error-screen__actions">
        <Button onClick={reload}>{t('errorBoundary.reload')}</Button>
        <a className="m-btn m-btn--secondary" href="/">
          {t('errorBoundary.home')}
        </a>
      </div>
    </div>
  );
}

interface BoundaryProps {
  children: ReactNode;
  /** Al cambiar (por ejemplo, la ruta), el límite se restablece y vuelve a mostrar el contenido. */
  resetKey?: string;
  onReload?: () => void;
}

interface BoundaryState {
  failed: boolean;
  resetKey: string | undefined;
}

/**
 * Límite de errores global: si una pantalla falla al pintarse (o no se pudo descargar su código tras una
 * actualización), se muestra una pantalla de error en lugar de la página en blanco.
 */
export class ErrorBoundary extends Component<BoundaryProps, BoundaryState> {
  state: BoundaryState = { failed: false, resetKey: this.props.resetKey };

  static getDerivedStateFromError(): Partial<BoundaryState> {
    return { failed: true };
  }

  static getDerivedStateFromProps(props: BoundaryProps, state: BoundaryState): Partial<BoundaryState> | null {
    if (props.resetKey !== state.resetKey) {
      return { failed: false, resetKey: props.resetKey };
    }
    return null;
  }

  componentDidCatch(error: Error, info: ErrorInfo) {
    // Siempre queda en la consola para el soporte; además se reporta si la app configuró un endpoint
    // (configureErrorReporting): con la versión de despliegue, un id de correlación y sin datos personales.
    console.error('Error de interfaz', error, info.componentStack);
    reportError(error, { kind: 'render', componentStack: info.componentStack });
  }

  render() {
    if (this.state.failed) {
      return <ErrorScreen onReload={this.props.onReload} />;
    }
    return this.props.children;
  }
}

/** React.lazy para módulos con exportaciones con nombre: lazyNamed(() => import('./X'), 'X'). */
export function lazyNamed<M extends Record<string, unknown>, K extends keyof M & string>(
  load: () => Promise<M>,
  name: K,
) {
  return lazy(async () => {
    const module = await load();
    return { default: module[name] as ComponentType<any> };
  }) as unknown as M[K];
}

/** Suspense de una ruta: reserva altura mientras llega el código de la pantalla para que el pie no salte. */
export function RouteSuspense({ children }: { children: ReactNode }) {
  return (
    <Suspense
      fallback={
        <div className="m-route-fallback">
          <Loading />
        </div>
      }
    >
      {children}
    </Suspense>
  );
}
