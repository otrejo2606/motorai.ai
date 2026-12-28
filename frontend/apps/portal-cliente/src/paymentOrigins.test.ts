import { describe, expect, it } from 'vitest';
import { DEFAULT_PAYMENT_FORM_ORIGINS, parseOriginList } from '@motoria/api';
import cspScript from '../../../nginx/18-motoria-csp.envsh?raw';
import prodCompose from '../../../../deploy/prod/docker-compose.yml?raw';

// S01: el destino del formulario de la tarjeta se valida dos veces, en la CSP (form-action, nginx) y en la SPA. Las
// dos listas deben salir de la misma fuente para que no se separen.
describe('procesadores de pago: una sola lista para la CSP y para la SPA', () => {
  it('el valor por defecto de la SPA es el de form-action en la CSP', () => {
    const match = /MOTORIA_CSP_PAYMENT_ORIGINS:=([^}]*)\}/.exec(cspScript);
    expect(match).not.toBeNull();
    expect(parseOriginList(match?.[1])).toEqual([...DEFAULT_PAYMENT_FORM_ORIGINS]);
  });

  it('en producción, el build del portal recibe la misma variable que usa la CSP', () => {
    expect(prodCompose).toContain('VITE_PAYMENT_FORM_ORIGINS: ${MOTORIA_CSP_PAYMENT_ORIGINS:-}');
    expect(prodCompose).toContain('MOTORIA_CSP_PAYMENT_ORIGINS: ${MOTORIA_CSP_PAYMENT_ORIGINS:-}');
  });
});
