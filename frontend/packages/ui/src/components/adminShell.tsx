import { useEffect, useRef, useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { NavLink, useLocation } from 'react-router-dom';
import { BrandMark, LanguageSwitcher, Wordmark } from './layout';
import { BreadcrumbProvider, Breadcrumbs, ScrollToTopOnNavigate, useBreadcrumbOverride } from './navigation';
import { useMediaQuery } from './equipment';
import { useScrollableRegions } from './scrollRegions';

/** Iconos del menu del backoffice: trazo 24x24 con currentColor, decorativos (el texto del enlace los nombra). */
const ADMIN_ICONS = {
  dashboard: <path d="M4 4h7v7H4zM13 4h7v4h-7zM13 10h7v10h-7zM4 13h7v7H4z" />,
  listings: <path d="M4 5h16v14H4zM4 9h16M8 13h8M8 16h5" />,
  photo: (
    <>
      <path d="M4 8h3l2-3h6l2 3h3v11H4z" />
      <circle cx="12" cy="13" r="3.5" />
    </>
  ),
  inspection: (
    <>
      <circle cx="10.5" cy="10.5" r="6" />
      <path d="M15 15l5 5M8 10.5l2 2 3.5-4" />
    </>
  ),
  registry: <path d="M6 3h9l4 4v14H6zM14 3v5h5M9 12h7M9 15h7M9 18h4" />,
  request: <path d="M6 3h12v18H6zM9 7h6M9 11h6M12 14v4M10 16h4" />,
  identity: (
    <>
      <path d="M3 6h18v12H3z" />
      <circle cx="9" cy="11" r="2.2" />
      <path d="M5.8 16c.6-1.6 1.8-2.4 3.2-2.4s2.6.8 3.2 2.4M14.5 10h4M14.5 13h3" />
    </>
  ),
  person: (
    <>
      <circle cx="11" cy="8" r="3.5" />
      <path d="M4 20c.8-3.6 3.6-5.5 7-5.5 1.3 0 2.5.3 3.5.8M17 15.5a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5zM19 19.5l2 2" />
    </>
  ),
  calendar: <path d="M4 6h16v14H4zM4 10h16M8 3v5M16 3v5M8 14h3v3H8z" />,
  transfer: <path d="M4 8h13l-3-3M20 16H7l3 3M7 8v0M17 16v0" />,
  pin: (
    <>
      <path d="M12 21s-6.5-6.2-6.5-11a6.5 6.5 0 0 1 13 0c0 4.8-6.5 11-6.5 11z" />
      <circle cx="12" cy="10" r="2.4" />
    </>
  ),
  payment: <path d="M3 6h18v12H3zM3 10h18M7 15h4" />,
  price: (
    <>
      <path d="M3 12V4h8l10 10-8 8z" />
      <circle cx="7.5" cy="8" r="1.4" />
    </>
  ),
  chart: <path d="M4 20V4M4 20h16M8 16l3.5-4.5 3 2.5L19 8" />,
  fuel: <path d="M5 20V5a1 1 0 0 1 1-1h7a1 1 0 0 1 1 1v15M3 20h13M8 8h3M14 10h2.5a1.5 1.5 0 0 1 1.5 1.5V16a1.5 1.5 0 0 0 3 0V8l-2.5-2.5" />,
  partner: <path d="M7 11l3-3 3 2 3-3 4 4-6 6-2-2M3 12l4-4M4 13l4 4 2-2M10 15l2 2M12 13l2 2" />,
  notary: <path d="M5 21h14M7 17h10M12 3l1.8 4.6L18 8.5l-3.5 3 1 4.5L12 13.6 8.5 16l1-4.5L6 8.5l4.2-.9z" />,
  checklist: <path d="M9 6h11M9 12h11M9 18h11M4 6l1 1 2-2M4 12l1 1 2-2M4 18l1 1 2-2" />,
  protocol: (
    <>
      <path d="M3 7h4l1.5-2h7L17 7h4v12H3z" />
      <path d="M9 13l2 2 4-4" />
    </>
  ),
  catalog: <path d="M4 5h6v14H4zM10 5h4v14h-4zM15 6l3.5-1 3 13.5-3.5 1z" />,
  pending: (
    <>
      <circle cx="12" cy="12" r="8.5" />
      <path d="M12 7v5l3 2" />
    </>
  ),
  social: <path d="M3 10v4h3l7 4V6L6 10zM6 14l1.5 5h2.5l-1-4.4M16.5 9.5a3.5 3.5 0 0 1 0 5M19 7a7 7 0 0 1 0 10" />,
  video: <path d="M7 3h10a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2zM10.5 9.5v5l4-2.5z" />,
  bank: <path d="M3 9l9-5 9 5M4 9h16M6 9v8M10 9v8M14 9v8M18 9v8M3 20h18M4 17h16" />,
  chat: <path d="M4 5h16v11H9l-5 4zM8 9h8M8 12h5" />,
  credit: <path d="M5 3h10l4 4v14H5zM14 3v5h5M8 12h8M8 15h5M15.5 15.5l1.5 1.5 3-3" />,
} as const;

export type AdminIconName = keyof typeof ADMIN_ICONS;

export function AdminIcon({ name, size = 20 }: { name: AdminIconName; size?: number }) {
  return (
    <svg
      className="m-icon"
      viewBox="0 0 24 24"
      width={size}
      height={size}
      fill="none"
      stroke="currentColor"
      strokeWidth={1.75}
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
      focusable="false"
    >
      {ADMIN_ICONS[name]}
    </svg>
  );
}

export interface AdminNavItem {
  to: string;
  label: string;
  icon: AdminIconName;
  /** Frase corta que explica la seccion (se muestra en el panel de inicio). */
  hint?: string;
  end?: boolean;
}

export interface AdminNavGroup {
  id: string;
  label: string;
  items: AdminNavItem[];
}

export interface AdminShellProps {
  brand: string;
  groups: AdminNavGroup[];
  /** Acciones de la cuenta (iniciar o cerrar sesion), a la derecha de la barra superior. */
  actions?: ReactNode;
  /** Ambiente visible en la barra superior (por ejemplo «Demo»); vacio en produccion. */
  environment?: string;
  children: ReactNode;
}

const COLLAPSED_KEY = 'motoria.admin.sidebarCollapsed';

function readCollapsed(): boolean {
  try {
    return window.localStorage.getItem(COLLAPSED_KEY) === '1';
  } catch {
    return false;
  }
}

function HamburgerIcon() {
  return (
    <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" aria-hidden="true">
      <path d="M4 7h16M4 12h16M4 17h16" />
    </svg>
  );
}

/**
 * Marco del backoffice: menu lateral agrupado con iconos y barra superior con el titulo de la seccion.
 * En pantallas anchas el boton de hamburguesa pliega el menu a solo iconos (se recuerda en el navegador);
 * en movil el menu es un panel que se abre encima del contenido y se cierra con Escape, el fondo o al navegar.
 */
export function AdminShell(props: AdminShellProps) {
  return (
    <BreadcrumbProvider>
      <AdminShellFrame {...props} />
    </BreadcrumbProvider>
  );
}

function AdminShellFrame({ brand, groups, actions, environment, children }: AdminShellProps) {
  const { t } = useTranslation();
  useScrollableRegions(t('common.scrollableTable'));
  const crumbOverride = useBreadcrumbOverride();
  const location = useLocation();
  const [collapsed, setCollapsed] = useState(readCollapsed);
  const [mobileOpen, setMobileOpen] = useState(false);

  useEffect(() => {
    try {
      window.localStorage.setItem(COLLAPSED_KEY, collapsed ? '1' : '0');
    } catch {
      // Sin almacenamiento (modo privado): el menu simplemente no recuerda el estado.
    }
  }, [collapsed]);

  const desktop = useMediaQuery('(min-width: 1024px)', true);
  const drawerOpen = !desktop && mobileOpen;
  const sidebarRef = useRef<HTMLElement>(null);
  const toggleRef = useRef<HTMLButtonElement>(null);

  useEffect(() => setMobileOpen(false), [location.pathname]);
  useEffect(() => {
    if (desktop) setMobileOpen(false);
  }, [desktop]);

  // Menu movil cerrado: inerte (ni foco ni lectores de pantalla). React 18 no conoce el atributo, se pone a mano.
  useEffect(() => {
    const sidebar = sidebarRef.current;
    if (!sidebar) return;
    if (!desktop && !mobileOpen) sidebar.setAttribute('inert', '');
    else sidebar.removeAttribute('inert');
  }, [desktop, mobileOpen]);

  // Menu movil abierto: foco al primer enlace, el foco no sale del menu (Tab y Mayus+Tab dan la vuelta), Escape lo
  // cierra, el fondo no se desplaza y al cerrar el foco vuelve al boton del menu.
  useEffect(() => {
    if (!drawerOpen) return undefined;
    const sidebar = sidebarRef.current;
    const toggleButton = toggleRef.current;
    const focusables = () =>
      Array.from(sidebar?.querySelectorAll<HTMLElement>('a[href], button:not([disabled])') ?? []);
    focusables()[0]?.focus();
    const previousOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    const onKey = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setMobileOpen(false);
        return;
      }
      if (event.key !== 'Tab') return;
      const items = focusables();
      if (items.length === 0) return;
      const first = items[0];
      const last = items[items.length - 1];
      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault();
        last.focus();
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first.focus();
      } else if (!sidebar?.contains(document.activeElement)) {
        event.preventDefault();
        first.focus();
      }
    };
    window.addEventListener('keydown', onKey);
    return () => {
      window.removeEventListener('keydown', onKey);
      document.body.style.overflow = previousOverflow;
      toggleButton?.focus();
    };
  }, [drawerOpen]);

  const allItems = groups.flatMap((group) => group.items);
  const current = allItems
    .filter((item) => location.pathname === item.to || location.pathname.startsWith(item.to + '/'))
    .sort((a, b) => b.to.length - a.to.length)[0];
  const currentGroup = current ? groups.find((group) => group.items.includes(current)) : undefined;
  const nested = current !== undefined && location.pathname.startsWith(current.to + '/');

  const toggle = () => {
    if (desktop) setCollapsed((value) => !value);
    else setMobileOpen((value) => !value);
  };

  return (
    <div className={'m-admin' + (collapsed ? ' m-admin--collapsed' : '') + (mobileOpen ? ' m-admin--open' : '')}>
      <a className="m-skip" href="#main">
        {t('common.skipToContent')}
      </a>
      <aside ref={sidebarRef} className="m-admin__sidebar" id="m-admin-nav" aria-label={t('common.mainNav')}>
        <NavLink to="/" className="m-admin__brand" title={brand}>
          <BrandMark size={24} />
          <Wordmark name={brand} className="m-admin__brand-text" />
        </NavLink>
        <nav className="m-admin__nav">
          {groups.map((group) => (
            <div key={group.id} className="m-admin__group">
              {group.label ? <p className="m-admin__group-label">{group.label}</p> : null}
              <ul>
                {group.items.map((item) => (
                  <li key={item.to}>
                    <NavLink
                      to={item.to}
                      end={item.end}
                      title={collapsed && desktop ? item.label : undefined}
                      className={() => 'm-admin__link' + (current === item ? ' m-admin__link--active' : '')}
                      aria-current={current === item ? 'page' : undefined}
                    >
                      <AdminIcon name={item.icon} />
                      <span className="m-admin__link-text">{item.label}</span>
                    </NavLink>
                  </li>
                ))}
              </ul>
            </div>
          ))}
        </nav>
      </aside>
      <div className="m-admin__scrim" aria-hidden="true" onClick={() => setMobileOpen(false)} />
      <div className="m-admin__body">
        <header className="m-admin__topbar">
          <button
            type="button"
            ref={toggleRef}
            className="m-admin__toggle"
            aria-controls="m-admin-nav"
            aria-expanded={desktop ? !collapsed : mobileOpen}
            aria-label={t('common.menu')}
            onClick={toggle}
          >
            <HamburgerIcon />
          </button>
          <div className="m-admin__crumb">
            {currentGroup?.label ? <span className="m-admin__crumb-group">{currentGroup.label}</span> : null}
            {current && nested ? (
              // Página de detalle anidada (/listings/:id, /verifications/:id...): «Sección › Detalle» con enlace de
              // vuelta a la sección; la página puede poner su título real con useBreadcrumbs({ current }).
              <Breadcrumbs
                className="m-admin__crumbs"
                items={[{ label: current.label, to: current.to }, { label: crumbOverride?.current ?? t('common.breadcrumbDetail') }]}
              />
            ) : current ? (
              <span className="m-admin__crumb-page">
                <AdminIcon name={current.icon} size={18} />
                {current.label}
              </span>
            ) : null}
          </div>
          <div className="m-admin__actions">
            {environment ? <span className="m-admin__env">{environment}</span> : null}
            <LanguageSwitcher />
            {actions}
          </div>
        </header>
        <main id="main" className="m-admin__main" tabIndex={-1}>
          <ScrollToTopOnNavigate />
          {children}
        </main>
      </div>
    </div>
  );
}
