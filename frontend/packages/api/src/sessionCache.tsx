import { Fragment, useLayoutEffect, useState, type ReactNode } from 'react';
import { QueryClientProvider, type QueryClient } from '@tanstack/react-query';

/**
 * Borra todo lo que la caché guarda de la sesión anterior: cancela las consultas en curso (su respuesta ya no se
 * escribe), quita consultas y mutaciones. Se usa cuando la persona deja de estar identificada o cambia de cuenta sin
 * recargar la página (por ejemplo, un 401 que descarta la sesión).
 */
export function purgeSessionCache(queryClient: QueryClient): void {
  void queryClient.cancelQueries();
  queryClient.clear();
}

export interface SessionQueryProviderProps {
  client: QueryClient;
  /** Identidad de la sesión (el `sub` del token) o null si la persona navega sin iniciar sesión. */
  sessionKey: string | null;
  children: ReactNode;
}

/**
 * QueryClientProvider que aísla la caché por identidad. La misma clave de consulta (por ejemplo ['listing', id])
 * devuelve más datos a su dueño que a un visitante, así que al perder la sesión o cambiar de persona:
 *
 * 1. se desmonta el contenido (ningún observador conserva el dato anterior, ni como placeholderData),
 * 2. se cancela lo que estaba en curso y se vacía la caché,
 * 3. se vuelve a montar, y cada pantalla pide sus datos con la identidad nueva.
 *
 * Todo ocurre antes de que el navegador pinte. Iniciar sesión desde anónimo no borra nada: lo ya cargado es público.
 */
export function SessionQueryProvider({ client, sessionKey, children }: SessionQueryProviderProps) {
  const [settled, setSettled] = useState<{ key: string | null; generation: number }>({ key: sessionKey, generation: 0 });
  const changed = settled.key !== sessionKey;
  const mustPurge = changed && settled.key !== null;

  useLayoutEffect(() => {
    if (!changed) return;
    if (mustPurge) purgeSessionCache(client);
    setSettled((current) => ({ key: sessionKey, generation: current.generation + (mustPurge ? 1 : 0) }));
  }, [changed, mustPurge, client, sessionKey]);

  return (
    <QueryClientProvider client={client}>
      <Fragment key={settled.generation}>{mustPurge ? null : children}</Fragment>
    </QueryClientProvider>
  );
}
