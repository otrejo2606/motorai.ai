import { seg, type ApiClient } from './client';
import type { Uuid } from './types';

// «No me interesa» sincronizado: con sesion, los anuncios ocultos se guardan en el backend (/me/hidden-listings,
// como mucho 500, los mas antiguos primero). Sin sesion la lista vive solo en el navegador.

export const hiddenListingsApi = (client: ApiClient) => ({
  list: () => client.get<Uuid[]>('/me/hidden-listings'),
  /** Fusiona la lista del navegador al iniciar sesion; devuelve la lista completa sincronizada. */
  merge: (listingIds: readonly Uuid[]) => client.put<Uuid[]>('/me/hidden-listings', { listingIds }),
  hide: (listingId: Uuid) => client.put<void>('/me/hidden-listings/' + seg(listingId)),
  show: (listingId: Uuid) => client.delete<void>('/me/hidden-listings/' + seg(listingId)),
});

export type HiddenListingsApi = ReturnType<typeof hiddenListingsApi>;
