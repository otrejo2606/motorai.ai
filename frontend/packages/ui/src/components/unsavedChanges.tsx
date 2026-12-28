import { useCallback, useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useLocation, useNavigate } from 'react-router-dom';
import { Dialog } from './dialog';
import { Button } from './forms';

/**
 * Guarda de cambios sin guardar, una sola para toda la aplicación.
 *
 * Las apps montan el router declarativo (`<BrowserRouter>`), y `useBlocker` de react-router solo funciona con un data
 * router (`createBrowserRouter` + `<RouterProvider>`). Esta guarda cubre lo mismo sin cambiar cómo se monta el router:
 *
 * - Enlaces internos (`<Link>`, `<NavLink>`, `<a href>` del mismo origen): se intercepta el clic en fase de captura,
 *   antes de que el router lo vea. Al confirmar se repite el MISMO clic, así el enlace conserva su `state`, `replace`
 *   y sus propios `onClick`.
 * - Atrás/Adelante del navegador: el `popstate` se detiene antes de que llegue al router y la entrada del historial se
 *   repone con `history.go(-delta)` (react-router guarda el índice de cada entrada en `history.state.idx`). El router
 *   nunca ve la navegación cancelada; al confirmar se repite con `history.go(delta)` y la ve como un POP normal (la
 *   memoria de scroll de la búsqueda no cambia).
 * - Cerrar o recargar la pestaña, o salir a otro sitio: `beforeunload` (el navegador muestra su propio aviso).
 *
 * No cubre un `navigate()` hecho por código ajeno al formulario: quien navega por código desde el propio formulario
 * (por ejemplo «Guardar y continuar») ya decide qué hacer con los cambios.
 *
 * Solo está activa mientras `when` es true; sin cambios pendientes no escucha nada.
 */
export interface UnsavedChangesGuardProps {
  /** Hay cambios locales sin guardar. */
  when: boolean;
  /**
   * Guarda los cambios; true si quedaron guardados (se sigue con la navegación) o false si no (validación o error del
   * servidor: la persona se queda en el formulario, que muestra el motivo). Sin onSave no se ofrece «Guardar».
   */
  onSave?: () => Promise<boolean>;
}

type Pending = { kind: 'link'; anchor: HTMLAnchorElement; to: string } | { kind: 'history'; delta: number };

function historyIndex(state: unknown): number | null {
  if (typeof state !== 'object' || state === null) return null;
  const idx = (state as { idx?: unknown }).idx;
  return typeof idx === 'number' ? idx : null;
}

/** Destino interno de un clic que cambiaría de página, o null si el clic no es una navegación de la SPA. */
function internalTarget(event: MouseEvent): { anchor: HTMLAnchorElement; to: string } | null {
  if (event.defaultPrevented || event.button !== 0) return null;
  if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return null;
  const origin = event.target instanceof Element ? event.target.closest('a[href]') : null;
  if (!(origin instanceof HTMLAnchorElement)) return null;
  const target = origin.getAttribute('target');
  if ((target && target !== '_self') || origin.hasAttribute('download')) return null;
  let url: URL;
  try {
    url = new URL(origin.href, window.location.href);
  } catch {
    return null;
  }
  // Otro origen o esquema (mailto:, tel:, https://otro…): lo cubre beforeunload, no esta guarda.
  if (url.origin !== window.location.origin) return null;
  // Misma página (solo cambia el ancla): no se pierde nada.
  if (url.pathname === window.location.pathname && url.search === window.location.search) return null;
  return { anchor: origin, to: url.pathname + url.search + url.hash };
}

export function UnsavedChangesGuard({ when, onSave }: UnsavedChangesGuardProps) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const location = useLocation();
  const [pending, setPending] = useState<Pending | null>(null);
  const [saving, setSaving] = useState(false);
  const [saveFailed, setSaveFailed] = useState(false);
  // Índice del historial de la página actual (la que tiene los cambios).
  const index = useRef<number | null>(null);
  // La próxima navegación la pidió la propia guarda (confirmada): pasa sin preguntar.
  const allowLink = useRef(false);
  const allowPop = useRef(false);
  // El próximo popstate es el que repone la entrada del historial tras cancelar: el router no debe verlo.
  const reverting = useRef(false);

  useEffect(() => {
    index.current = historyIndex(window.history.state);
  }, [location]);

  useEffect(() => {
    if (!when) return undefined;

    const onBeforeUnload = (event: BeforeUnloadEvent) => {
      event.preventDefault();
      // Chrome y Safari piden además returnValue para mostrar el aviso.
      event.returnValue = '';
    };

    const onClick = (event: MouseEvent) => {
      if (allowLink.current) {
        allowLink.current = false;
        return;
      }
      const target = internalTarget(event);
      if (!target) return;
      event.preventDefault();
      event.stopPropagation();
      setSaveFailed(false);
      setPending({ kind: 'link', ...target });
    };

    const onPopState = (event: PopStateEvent) => {
      if (reverting.current) {
        reverting.current = false;
        event.stopImmediatePropagation();
        return;
      }
      if (allowPop.current) {
        allowPop.current = false;
        return;
      }
      const next = historyIndex(event.state);
      // Entradas que no son del router (sin índice): no se puede reponer con certeza; se dejan pasar.
      if (next === null || index.current === null) return;
      const delta = next - index.current;
      if (delta === 0) return;
      event.stopImmediatePropagation();
      reverting.current = true;
      window.history.go(-delta);
      setSaveFailed(false);
      setPending({ kind: 'history', delta });
    };

    window.addEventListener('beforeunload', onBeforeUnload);
    // Captura: antes que el manejador de clics de React y que el popstate del router.
    document.addEventListener('click', onClick, true);
    window.addEventListener('popstate', onPopState, true);
    return () => {
      window.removeEventListener('beforeunload', onBeforeUnload);
      document.removeEventListener('click', onClick, true);
      window.removeEventListener('popstate', onPopState, true);
      // Sin cambios ya no se escucha: una navegación confirmada pasa sola y sus marcas no deben quedar puestas.
      allowLink.current = false;
      allowPop.current = false;
    };
  }, [when]);

  const proceed = useCallback(
    (target: Pending) => {
      if (target.kind === 'history') {
        allowPop.current = true;
        window.history.go(target.delta);
        return;
      }
      if (target.anchor.isConnected) {
        allowLink.current = true;
        target.anchor.click();
        // Si el clic no llegó a la guarda (ya no escucha porque no quedan cambios), la marca no debe quedar puesta.
        allowLink.current = false;
        return;
      }
      navigate(target.to);
    },
    [navigate],
  );

  const stay = () => {
    if (saving) return;
    setPending(null);
  };

  const discard = () => {
    if (!pending || saving) return;
    const target = pending;
    setPending(null);
    proceed(target);
  };

  const save = async () => {
    if (!pending || !onSave || saving) return;
    const target = pending;
    setSaving(true);
    setSaveFailed(false);
    let saved = false;
    try {
      saved = await onSave();
    } catch {
      saved = false;
    } finally {
      setSaving(false);
    }
    if (!saved) {
      // Se queda en el formulario, que muestra qué falta o el error del servidor.
      setPending(null);
      setSaveFailed(true);
      return;
    }
    setPending(null);
    proceed(target);
  };

  return (
    <>
      <Dialog
        open={pending !== null}
        onClose={stay}
        title={t('unsaved.dialogTitle')}
        footer={
          <>
            <Button variant="secondary" disabled={saving} onClick={stay}>
              {t('unsaved.keepEditing')}
            </Button>
            <Button variant="danger" disabled={saving} onClick={discard}>
              {t('unsaved.discard')}
            </Button>
            {onSave ? (
              <Button loading={saving} disabled={saving} onClick={() => void save()}>
                {t('unsaved.save')}
              </Button>
            ) : null}
          </>
        }
      >
        <p>{onSave ? t('unsaved.dialogBody') : t('unsaved.dialogBodyNoSave')}</p>
        <p role="status">{saving ? t('unsaved.saving') : ''}</p>
      </Dialog>
      <p className="m-visually-hidden" role="alert">
        {saveFailed && pending === null ? t('unsaved.saveFailed') : ''}
      </p>
    </>
  );
}

export type SaveState = 'idle' | 'dirty' | 'saving' | 'saved';

/** Estado del guardado a partir de lo que sabe el formulario; «guardando» manda sobre los demás. */
export function saveStateOf({ dirty, saving, saved }: { dirty: boolean; saving: boolean; saved: boolean }): SaveState {
  if (saving) return 'saving';
  if (dirty) return 'dirty';
  return saved ? 'saved' : 'idle';
}

/** Estado visible del guardado: «Cambios sin guardar», «Guardando…» o «Guardado». Se anuncia (role="status"). */
export function SaveStatus({ state }: { state: SaveState }) {
  const { t } = useTranslation();
  return (
    <p className={'m-save-status m-save-status--' + state} role="status">
      {state === 'idle' ? '' : t('unsaved.status.' + state)}
    </p>
  );
}
