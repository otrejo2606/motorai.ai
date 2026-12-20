import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { NavLink } from 'react-router-dom';
import { SUPPORTED_LANGUAGES } from '@motoria/i18n';

export function LanguageSwitcher() {
  const { t, i18n } = useTranslation();
  return (
    <label className="m-lang">
      <span className="m-visually-hidden">{t('common.language')}</span>
      <select
        className="m-input m-select m-lang__select"
        value={i18n.language}
        onChange={(event) => void i18n.changeLanguage(event.target.value)}
      >
        {SUPPORTED_LANGUAGES.map((language) => (
          <option key={language} value={language}>
            {t('languages.' + language)}
          </option>
        ))}
      </select>
    </label>
  );
}

export interface NavItem {
  to: string;
  label: string;
  end?: boolean;
  /** Rotulo del grupo en el menu de la cuenta; los enlaces con el mismo rotulo se agrupan en el orden de aparicion. */
  group?: string;
}

interface NavGroup {
  label: string | null;
  items: NavItem[];
}

/** Agrupa los enlaces por `group` conservando el orden de la primera aparicion de cada grupo. */
export function groupNavItems(items: NavItem[]): NavGroup[] {
  const groups: NavGroup[] = [];
  for (const item of items) {
    const label = item.group ?? null;
    const existing = groups.find((group) => group.label === label);
    if (existing) existing.items.push(item);
    else groups.push({ label, items: [item] });
  }
  return groups;
}

export interface AppShellProps {
  brand: string;
  nav: NavItem[];
  actions?: ReactNode;
  /** Llamado a la accion destacado de la cabecera (por ejemplo «Vender mi carro»). */
  cta?: ReactNode;
  /** Enlaces de la cuenta: van en un menu desplegable para no saturar la cabecera. */
  accountNav?: NavItem[];
  /** Texto o contenido del botón de la cuenta (por ejemplo, iniciales y nombre); sin él, «Mi cuenta». */
  accountLabel?: ReactNode;
  /** Último elemento del menú de la cuenta (por ejemplo, «Cerrar sesión»). */
  accountFooter?: ReactNode;
  /** Pie propio; sin el se muestra el texto comun. */
  footer?: ReactNode;
  children: ReactNode;
}

/**
 * Isotipo de Motoria: una «M» de dos cumbres; el trazo del medio es una carretera que baja al valle (concepto 2026-12).
 * Jade y lima son fijos; la carretera toma --m-logo-road para no perderse en modo oscuro. Decorativo.
 */
/**
 * Isotipo de Motoria (concepto de Ramon): montana jade, montana lima con su doblez y la carretera que sube entre las
 * dos. La carretera usa --m-logo-road para aclararse sobre fondos oscuros. Decorativo: el nombre va en texto al lado.
 */
export function BrandMark({ size = 30 }: { size?: number }) {
  return (
    <svg
      className="m-logo"
      width={Math.round((size * 350) / 160)}
      height={size}
      viewBox="0 0 350 160"
      aria-hidden="true"
      focusable="false"
    >
      <g strokeLinejoin="round" strokeWidth="12">
        <path d="M10 152 L55 8 L125 8 L210 150 Z" fill="#0B7466" stroke="#0B7466" />
        <path d="M226 8 L292 8 L342 134 L292 151 L200 36 Z" fill="#C6F632" stroke="#C6F632" />
        <path d="M240 24 L258 24 L296 148 L190 152 Z" fill="#A6D926" stroke="#A6D926" />
        <path d="M10 146 L226 14 L248 30 L168 152 L14 152 Z" fill="var(--m-logo-road)" stroke="var(--m-logo-road)" />
      </g>
      <path d="M70 140 L236 22" stroke="#FAF7F2" strokeWidth="7" strokeDasharray="26 18" strokeDashoffset="4" strokeLinecap="round" />
    </svg>
  );
}

function MenuIcon({ open }: { open: boolean }) {
  return (
    <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" aria-hidden="true">
      {open ? <path d="M6 6l12 12M18 6L6 18" /> : <path d="M4 7h16M4 12h16M4 17h16" />}
    </svg>
  );
}

function navClass({ isActive }: { isActive: boolean }) {
  return 'm-nav__link' + (isActive ? ' m-nav__link--active' : '');
}

/** Marco comun: enlace para saltar al contenido, cabecera fija, navegacion plegable en movil y pie. */
export function AppShell({ brand, nav, actions, cta, accountNav, accountLabel, accountFooter, footer, children }: AppShellProps) {
  const { t } = useTranslation();
  const [open, setOpen] = useState(false);
  const close = () => setOpen(false);
  return (
    <div className="m-app">
      <a className="m-skip" href="#main">
        {t('common.skipToContent')}
      </a>
      <header className="m-header">
        <div className="m-header__inner">
          <div className="m-header__bar">
            <NavLink to="/" className="m-header__brand" onClick={close}>
              <BrandMark />
              <span>{brand}</span>
            </NavLink>
            <button
              type="button"
              className="m-header__toggle"
              aria-expanded={open}
              aria-controls="m-main-nav"
              aria-label={t('common.menu')}
              onClick={() => setOpen((value) => !value)}
            >
              <MenuIcon open={open} />
            </button>
          </div>
          <nav id="m-main-nav" className={'m-nav' + (open ? ' m-nav--open' : '')} aria-label={t('common.mainNav')}>
            <ul className="m-nav__list">
              {nav.map((item) => (
                <li key={item.to}>
                  <NavLink to={item.to} end={item.end} className={navClass} onClick={close}>
                    {item.label}
                  </NavLink>
                </li>
              ))}
            </ul>
            <div className="m-nav__actions">
              {cta}
              <LanguageSwitcher />
              {accountNav && accountNav.length > 0 ? (
                <details className="m-account">
                  <summary>{accountLabel ?? t('common.account')}</summary>
                  <ul className="m-account__menu">
                    {groupNavItems(accountNav).map((group, groupIndex) => {
                      const links = group.items.map((item) => (
                        <li key={item.to}>
                          <NavLink
                            to={item.to}
                            end={item.end}
                            className={navClass}
                            onClick={(event) => {
                              close();
                              event.currentTarget.closest('details')?.removeAttribute('open');
                            }}
                          >
                            {item.label}
                          </NavLink>
                        </li>
                      ));
                      if (group.label === null) return links;
                      const headingId = 'm-account-group-' + groupIndex;
                      return (
                        <li key={'group-' + group.label} className="m-account__group">
                          <span id={headingId} className="m-account__group-label">
                            {group.label}
                          </span>
                          <ul className="m-account__sublist" aria-labelledby={headingId}>
                            {links}
                          </ul>
                        </li>
                      );
                    })}
                    {accountFooter ? <li className="m-account__footer">{accountFooter}</li> : null}
                  </ul>
                </details>
              ) : null}
              {actions}
            </div>
          </nav>
        </div>
      </header>
      <main id="main" className="m-main" tabIndex={-1}>
        {children}
      </main>
      {footer ?? (
        <footer className="m-footer">
          <p>{t('common.footer')}</p>
        </footer>
      )}
    </div>
  );
}

export function PageTitle({ children, subtitle }: { children: ReactNode; subtitle?: ReactNode }) {
  return (
    <div className="m-page-title">
      <h1>{children}</h1>
      {subtitle ? <p className="m-page-title__subtitle">{subtitle}</p> : null}
    </div>
  );
}
