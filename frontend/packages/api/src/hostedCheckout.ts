import { useMutation } from '@tanstack/react-query';
import { seg } from './client';
import { useApiClient } from './context';
import { safePaymentDestination } from './paymentDestinations';
import type { Uuid } from './types';

// Pago con formulario firmado (add-pagos-cybersource): el backend firma los campos y el navegador los envia por POST
// a la pagina segura del procesador (CyberSource Secure Acceptance). Los datos de la tarjeta nunca pasan por Motoria.

export interface HostedCheckoutForm {
  /** Pagina del procesador que recibe el formulario. */
  action: string;
  method: 'POST';
  /** Campos firmados por Motoria, en orden. Ninguno es dato de tarjeta. */
  fields: Record<string, string>;
}

/** Resultado que la pagina de pago del procesador devolvio al navegador (solo elige el mensaje que se muestra). */
export type HostedPaymentResult = 'approved' | 'declined' | 'review' | 'cancelled' | 'error';

const RESULTS: readonly HostedPaymentResult[] = ['approved', 'declined', 'review', 'cancelled', 'error'];

export function parseHostedPaymentResult(value: string | null | undefined): HostedPaymentResult | null {
  return value && (RESULTS as readonly string[]).includes(value) ? (value as HostedPaymentResult) : null;
}

/**
 * El formulario firmado solo se envia a la pagina https del procesador: su origen debe estar en la lista «form» del
 * entorno (paymentDestinations.ts; por defecto CyberSource Secure Acceptance, igual que `form-action` de la CSP).
 * Nunca javascript:, data:, http ni otro sitio. Devuelve la URL normalizada o null.
 */
export function safeFormAction(action: string | null | undefined): string | null {
  return safePaymentDestination('form', action, null);
}

/** Pide al backend los campos firmados de un intento de pago (cada llamada crea un intento nuevo). */
export function useHostedCheckoutForm() {
  const client = useApiClient();
  return useMutation({
    mutationFn: ({ chargeId, language }: { chargeId: Uuid; language: string }) =>
      client.post<HostedCheckoutForm>(
        '/payments/charges/' + seg(chargeId) + '/checkout-form?lang=' + (language === 'en' ? 'en' : 'es'),
      ),
  });
}
