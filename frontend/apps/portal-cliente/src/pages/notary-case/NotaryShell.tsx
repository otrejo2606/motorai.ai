import type { ReactNode } from 'react';
import './notaryCase.css';

/**
 * Marco del modulo de notarios (add-modulo-notarios). La barra «motoria Notarios» (Expedientes, Agenda, Plantillas y
 * Honorarios y facturas) es la cabecera del portal en modo oscuro (App.tsx, `notaryNav`): un solo encabezado en
 * /notary/*. Aqui queda el cuerpo y, si se conoce, el nombre de la notaria.
 */
export function NotaryShell({ children, officeName }: { children: ReactNode; officeName?: string | null }) {
  return (
    <div className="m-ncase-shell">
      {officeName ? <p className="m-ncase-office">{officeName}</p> : null}
      <div className="m-ncase-body">{children}</div>
    </div>
  );
}
