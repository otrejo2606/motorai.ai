import { useEffect, useRef } from 'react';
import { useLocation } from 'react-router-dom';
import { useAuth } from 'react-oidc-context';
import { ApiError, useSetReferrer } from '@motoria/api';
import { captureReferralCode, clearReferralCode, pendingReferralCode } from './referral';

/**
 * Sin interfaz: guarda ?ref= de cualquier URL y, con la sesion iniciada, lo envia una sola vez. Un 4xx (codigo
 * invalido, propio, tardio o ya asignado) se ignora en silencio y el codigo se borra; un error de red lo conserva para
 * la proxima visita.
 */
export function ReferralCapture() {
  const location = useLocation();
  const auth = useAuth();
  const setReferrer = useSetReferrer();
  const sent = useRef(false);

  useEffect(() => {
    captureReferralCode(location.search);
  }, [location.search]);

  const { mutate } = setReferrer;
  useEffect(() => {
    if (!auth.isAuthenticated || sent.current) return;
    const code = pendingReferralCode();
    if (!code) return;
    sent.current = true;
    mutate(code, {
      onSuccess: () => clearReferralCode(),
      onError: (error) => {
        if (error instanceof ApiError && error.status >= 400 && error.status < 500) clearReferralCode();
      },
    });
  }, [auth.isAuthenticated, location.search, mutate]);

  return null;
}
