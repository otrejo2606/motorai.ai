import { useEffect, useMemo, useRef, useState, useSyncExternalStore } from 'react';
import type { PhotoSlotCode } from '@motoria/api';

/**
 * Fotos que se suben a la vez. Dos o tres aprovechan la conexión sin saturar un teléfono ni el servicio; el resto
 * espera su turno.
 */
export const PHOTO_UPLOAD_CONCURRENCY = 3;

export type PhotoQueueStatus = 'queued' | 'uploading' | 'checking' | 'failed' | 'cancelled';

export interface PhotoQueueItem {
  id: string;
  slot: PhotoSlotCode;
  file: File;
  status: PhotoQueueStatus;
  /** Avance del envío del archivo, de 0 a 1. */
  progress: number;
  error?: unknown;
}

export interface PhotoQueueContext {
  /** Se aborta cuando la persona cancela esa foto (o la reemplaza por otra del mismo ángulo). */
  signal: AbortSignal;
  onProgress: (fraction: number) => void;
  /** El archivo ya está arriba: el servidor revisa que corresponda al ángulo. */
  onChecking: () => void;
}

/** Sube una foto y la asigna a su ángulo. Debe terminar siempre (el envío tiene límites de espera propios). */
export type PhotoQueueJob = (item: { slot: PhotoSlotCode; file: File }, context: PhotoQueueContext) => Promise<void>;

/**
 * Cola de subida con concurrencia limitada. Cada foto es independiente: una que falla, se cancela o se queda sin
 * avance no detiene a las demás, y se puede reintentar o quitar. Las que terminan bien salen de la lista.
 *
 * Es un almacén externo (subscribe/getSnapshot) y no estado de un componente, así que no depende de banderas de
 * montaje: funciona igual con el montaje doble de StrictMode.
 */
export class PhotoQueue {
  private items: readonly PhotoQueueItem[] = [];
  private readonly listeners = new Set<() => void>();
  private readonly controllers = new Map<string, AbortController>();
  private sequence = 0;

  constructor(
    private job: PhotoQueueJob,
    private readonly concurrency: number = PHOTO_UPLOAD_CONCURRENCY,
  ) {}

  /** El trabajo captura valores del último pintado (id del anuncio, funciones): se actualiza sin recrear la cola. */
  setJob(job: PhotoQueueJob): void {
    this.job = job;
  }

  subscribe = (listener: () => void): (() => void) => {
    this.listeners.add(listener);
    return () => {
      this.listeners.delete(listener);
    };
  };

  getSnapshot = (): readonly PhotoQueueItem[] => this.items;

  enqueue(slot: PhotoSlotCode, file: File): void {
    // Un ángulo lleva una sola foto: la nueva reemplaza a la que estuviera en la cola (y corta su subida).
    for (const previous of this.items.filter((item) => item.slot === slot)) {
      this.controllers.get(previous.id)?.abort();
    }
    this.sequence += 1;
    const item: PhotoQueueItem = { id: 'photo-' + String(this.sequence), slot, file, status: 'queued', progress: 0 };
    this.commit([...this.items.filter((other) => other.slot !== slot), item]);
    this.pump();
  }

  /** Detiene una foto (en espera o subiendo). Queda en la lista como cancelada para reintentarla o quitarla. */
  cancel(id: string): void {
    const item = this.find(id);
    if (!item || (item.status !== 'queued' && item.status !== 'uploading')) return;
    this.controllers.get(id)?.abort();
    this.update(id, { status: 'cancelled' });
    this.pump();
  }

  retry(id: string): void {
    const item = this.find(id);
    if (!item || (item.status !== 'failed' && item.status !== 'cancelled')) return;
    this.update(id, { status: 'queued', progress: 0, error: undefined });
    this.pump();
  }

  /** Quita de la lista una foto fallida o cancelada. */
  dismiss(id: string): void {
    const item = this.find(id);
    if (!item || (item.status !== 'failed' && item.status !== 'cancelled')) return;
    this.commit(this.items.filter((other) => other.id !== id));
  }

  private find(id: string): PhotoQueueItem | undefined {
    return this.items.find((item) => item.id === id);
  }

  private commit(next: readonly PhotoQueueItem[]): void {
    this.items = next;
    this.listeners.forEach((listener) => listener());
  }

  private update(id: string, patch: Partial<PhotoQueueItem>): void {
    if (!this.find(id)) return;
    this.commit(this.items.map((item) => (item.id === id ? { ...item, ...patch } : item)));
  }

  private pump(): void {
    for (;;) {
      const running = this.items.filter((item) => item.status === 'uploading' || item.status === 'checking').length;
      const next = this.items.find((item) => item.status === 'queued');
      if (!next || running >= this.concurrency) return;
      this.start(next);
    }
  }

  private start(item: PhotoQueueItem): void {
    const controller = new AbortController();
    this.controllers.set(item.id, controller);
    this.update(item.id, { status: 'uploading', progress: 0 });
    // Solo la ejecución vigente de esta foto puede cambiar su estado: una cancelada y reintentada no se pisa.
    const current = () => this.controllers.get(item.id) === controller && !controller.signal.aborted;
    const context: PhotoQueueContext = {
      signal: controller.signal,
      onProgress: (fraction) => {
        if (current() && this.find(item.id)?.status === 'uploading') {
          this.update(item.id, { progress: Math.max(0, Math.min(1, fraction)) });
        }
      },
      onChecking: () => {
        if (current()) this.update(item.id, { status: 'checking', progress: 1 });
      },
    };
    let outcome: Promise<void>;
    try {
      outcome = this.job({ slot: item.slot, file: item.file }, context);
    } catch (error) {
      outcome = Promise.reject(error);
    }
    outcome
      .then(
        () => {
          if (current()) this.commit(this.items.filter((other) => other.id !== item.id));
        },
        (error: unknown) => {
          if (current()) this.update(item.id, { status: 'failed', error });
        },
      )
      .finally(() => {
        if (this.controllers.get(item.id) === controller) this.controllers.delete(item.id);
        this.pump();
      });
  }
}

/** La cola de subida como estado de React. `active` son los ángulos con una foto en espera, subiendo o en revisión. */
export function usePhotoQueue(job: PhotoQueueJob) {
  const [queue] = useState(() => new PhotoQueue(job));
  const latest = useRef(job);
  latest.current = job;
  useEffect(() => {
    queue.setJob((item, context) => latest.current(item, context));
  }, [queue]);
  const items = useSyncExternalStore(queue.subscribe, queue.getSnapshot, queue.getSnapshot);
  return useMemo(
    () => ({
      items,
      active: items
        .filter((item) => item.status === 'queued' || item.status === 'uploading' || item.status === 'checking')
        .map((item) => item.slot),
      enqueue: (slot: PhotoSlotCode, file: File) => queue.enqueue(slot, file),
      cancel: (id: string) => queue.cancel(id),
      retry: (id: string) => queue.retry(id),
      dismiss: (id: string) => queue.dismiss(id),
    }),
    [items, queue],
  );
}

/**
 * Registro de las URL de objeto (vistas previas locales). Cada una se revoca en cuanto deja de mostrarse (revoke) y
 * las que queden, al salir de la pantalla. Después de salir no crea más: una subida que termina tarde no deja una URL
 * sin dueño. El efecto vuelve a activarlo al montar, así que soporta el montaje doble de StrictMode.
 */
export function useObjectUrls() {
  const registry = useRef<{ urls: Set<string>; active: boolean }>({ urls: new Set(), active: true });
  useEffect(() => {
    const current = registry.current;
    current.active = true;
    return () => {
      current.active = false;
      current.urls.forEach((url) => URL.revokeObjectURL(url));
      current.urls.clear();
    };
  }, []);
  return useMemo(
    () => ({
      create: (file: Blob): string | null => {
        if (!registry.current.active) return null;
        const url = URL.createObjectURL(file);
        registry.current.urls.add(url);
        return url;
      },
      revoke: (url: string | null | undefined): void => {
        if (url && registry.current.urls.delete(url)) URL.revokeObjectURL(url);
      },
    }),
    [],
  );
}
