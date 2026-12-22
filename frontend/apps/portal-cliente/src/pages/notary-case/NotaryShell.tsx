import type { ReactNode } from 'react';
import { NavLink, useLocation } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import './notaryCase.css';

/**
 * Marco del modulo de notarios (add-modulo-notarios): barra oscura «motoria Notarios» con Expedientes, Agenda,
 * Plantillas y Honorarios y facturas, como en el mockup aprobado.
 */
export function NotaryShell({ children, officeName }: { children: ReactNode; officeName?: string | null }) {
  const { t } = useTranslation();
  const location = useLocation();
  const params = new URLSearchParams(location.search);
  const view = params.get('view');
  const onCases = location.pathname.startsWith('/notary/cases');
  return (
    <div className="m-ncase-shell">
      <div className="m-ncase-topbar">
        <div className="m-ncase-topbar__inner">
          <span className="m-ncase-topbar__brand">
            motor<span>ia</span> <small>{t('notaryCase.shell.brand')}</small>
          </span>
          <nav aria-label={t('notaryCase.shell.nav')} className="m-ncase-topbar__nav">
            <NavLink to="/notary/cases" end className={() => (onCases && !view ? 'is-active' : '')}>
              {t('notaryCase.shell.cases')}
            </NavLink>
            <NavLink to="/notary/cases?view=agenda" className={() => (onCases && view === 'agenda' ? 'is-active' : '')}>
              {t('notaryCase.shell.agenda')}
            </NavLink>
            <NavLink to="/notary/templates" className={({ isActive }) => (isActive ? 'is-active' : '')}>
              {t('notaryCase.shell.templates')}
            </NavLink>
            <NavLink to="/notary/cases?view=fees" className={() => (onCases && view === 'fees' ? 'is-active' : '')}>
              {t('notaryCase.shell.fees')}
            </NavLink>
          </nav>
          {officeName ? <span className="m-ncase-topbar__office">{officeName}</span> : null}
        </div>
      </div>
      <div className="m-ncase-body">{children}</div>
    </div>
  );
}
