import { useEffect, useId, useRef, useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, NavLink, matchPath, useLocation } from 'react-router-dom';
import { SUPPORTED_LANGUAGES } from '@motoria/i18n';
import { BreadcrumbProvider, ScrollToTopOnNavigate } from './navigation';
import { useScrollableRegions } from './scrollRegions';

/**
 * Selector de idioma. `compact` (cabecera del portal) muestra el código (ES, EN) para que el menú quepa en una línea;
 * el nombre completo del idioma queda en el atributo `title` y la etiqueta accesible sigue siendo «Idioma».
 */
export function LanguageSwitcher({ compact = false }: { compact?: boolean }) {
  const { t, i18n } = useTranslation();
  return (
    <label className={'m-lang' + (compact ? ' m-lang--compact' : '')}>
      <span className="m-visually-hidden">{t('common.language')}</span>
      <select
        className="m-input m-select m-lang__select"
        value={i18n.language}
        title={t('languages.' + i18n.language)}
        onChange={(event) => void i18n.changeLanguage(event.target.value)}
      >
        {SUPPORTED_LANGUAGES.map((language) => (
          <option key={language} value={language} aria-label={t('languages.' + language)}>
            {compact ? language.toUpperCase() : t('languages.' + language)}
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
  /** Submenú desplegable (menú principal): la entrada se vuelve un botón que abre estos enlaces. */
  children?: NavItem[];
  /** Fuerza el estado activo (por ejemplo, vistas que se distinguen por un parámetro de la URL). */
  active?: boolean;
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
  /** Texto junto a la marca (por ejemplo «Notarios» en el módulo de notarios). */
  brandSuffix?: ReactNode;
  /** `dark`: cabecera petróleo (módulo de notarios); por defecto, la clara del portal. */
  tone?: 'light' | 'dark';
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

/**
 * Logotipo de texto: «motor» + «ia» en jade (el nombre se lee motor + IA). Solo cambia el dibujo: el texto sigue siendo
 * el nombre tal cual («Motoria», «Motoria Backoffice»), sin cortes para el lector de pantalla. Un nombre que no empieza
 * por «Motoria» se muestra sin destacar.
 */
export function Wordmark({ name, className }: { name: string; className?: string }) {
  const match = /^(motor)(ia)(.*)$/is.exec(name);
  if (!match) return <span className={className}>{name}</span>;
  return (
    <span className={'m-wordmark' + (className ? ' ' + className : '')}>
      {match[1]}
      <span className="m-wordmark__ia">{match[2]}</span>
      {match[3]}
    </span>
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

/** NavLink del menú; `active` (si viene) reemplaza la comparación por ruta. */
function MenuLink({ item, onNavigate }: { item: NavItem; onNavigate: () => void }) {
  if (item.active !== undefined) {
    return (
      <Link to={item.to} className={navClass({ isActive: item.active })} aria-current={item.active ? 'page' : undefined} onClick={onNavigate}>
        {item.label}
      </Link>
    );
  }
  return (
    <NavLink to={item.to} end={item.end} className={navClass} onClick={onNavigate}>
      {item.label}
    </NavLink>
  );
}

/** Cierra con Esc (devolviendo el foco al botón) y al hacer clic o mover el foco fuera del contenedor. */
function useDismiss(open: boolean, close: (restoreFocus: boolean) => void) {
  const ref = useRef<HTMLElement | null>(null);
  useEffect(() => {
    if (!open) return;
    const onKey = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        event.stopPropagation();
        close(true);
      }
    };
    const onPointer = (event: PointerEvent) => {
      if (ref.current && !ref.current.contains(event.target as Node)) close(false);
    };
    const onFocus = (event: FocusEvent) => {
      if (ref.current && event.target instanceof Node && !ref.current.contains(event.target)) close(false);
    };
    document.addEventListener('keydown', onKey);
    document.addEventListener('pointerdown', onPointer);
    document.addEventListener('focusin', onFocus);
    return () => {
      document.removeEventListener('keydown', onKey);
      document.removeEventListener('pointerdown', onPointer);
      document.removeEventListener('focusin', onFocus);
    };
  }, [open, close]);
  return ref;
}

function isItemActive(item: NavItem, pathname: string, search: string): boolean {
  if (item.active !== undefined) return item.active;
  const [path, query] = item.to.split('?');
  if (!matchPath({ path, end: item.end ?? path === '/' }, pathname)) return false;
  if (!query) return true;
  const wanted = new URLSearchParams(query);
  const current = new URLSearchParams(search);
  return [...wanted.entries()].every(([key, value]) => current.get(key) === value);
}

/**
 * Entrada del menú principal con submenú (patrón «disclosure»): botón con aria-expanded y aria-controls, lista de
 * enlaces normal (sin role="menu", para que el lector de pantalla los anuncie como enlaces). Se cierra con Esc, al
 * elegir un enlace, al hacer clic fuera o al sacar el foco. En móvil el mismo botón despliega la lista en línea.
 */
function NavDropdown({ item, onNavigate }: { item: NavItem; onNavigate: () => void }) {
  const [open, setOpen] = useState(false);
  const buttonRef = useRef<HTMLButtonElement>(null);
  const listId = useId();
  const { pathname, search } = useLocation();
  const children = item.children ?? [];
  // El hijo activo es el más específico que coincide (/search?category=MOTORCYCLE gana a /search).
  const activeChild = children
    .filter((child) => isItemActive(child, pathname, search))
    .sort((a, b) => b.to.length - a.to.length)[0];
  const childActive = activeChild !== undefined;
  const close = useRef((restoreFocus: boolean) => {
    setOpen(false);
    if (restoreFocus) buttonRef.current?.focus();
  }).current;
  const ref = useDismiss(open, close);
  useEffect(() => setOpen(false), [pathname, search]);
  return (
    <li className={'m-nav__dropdown' + (open ? ' m-nav__dropdown--open' : '')} ref={(node) => (ref.current = node)}>
      <button
        ref={buttonRef}
        type="button"
        className={'m-nav__link m-nav__dropdown-button' + (childActive ? ' m-nav__link--active' : '')}
        aria-expanded={open}
        aria-controls={listId}
        onClick={() => setOpen((value) => !value)}
      >
        {item.label}
        <svg className="m-nav__caret" width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.6" aria-hidden="true">
          <path d="M6 9l6 6 6-6" />
        </svg>
      </button>
      <ul id={listId} className="m-nav__submenu" hidden={!open}>
        {children.map((child) => (
          <li key={child.to}>
            <Link
              to={child.to}
              className={navClass({ isActive: child === activeChild })}
              aria-current={child === activeChild ? 'page' : undefined}
              onClick={() => {
                setOpen(false);
                onNavigate();
              }}
            >
              {child.label}
            </Link>
          </li>
        ))}
      </ul>
    </li>
  );
}

/** Menú de la cuenta: botón con aria-expanded y panel agrupado; Esc lo cierra y devuelve el foco al botón. */
function AccountMenu({ items, label, footer, onNavigate }: { items: NavItem[]; label?: ReactNode; footer?: ReactNode; onNavigate: () => void }) {
  const { t } = useTranslation();
  const [open, setOpen] = useState(false);
  const buttonRef = useRef<HTMLButtonElement>(null);
  const panelId = useId();
  const { pathname } = useLocation();
  const close = useRef((restoreFocus: boolean) => {
    setOpen(false);
    if (restoreFocus) buttonRef.current?.focus();
  }).current;
  const ref = useDismiss(open, close);
  useEffect(() => setOpen(false), [pathname]);
  return (
    <div className={'m-account' + (open ? ' m-account--open' : '')} ref={(node) => (ref.current = node)}>
      <button
        ref={buttonRef}
        type="button"
        className="m-account__button"
        aria-expanded={open}
        aria-controls={panelId}
        onClick={() => setOpen((value) => !value)}
      >
        {label ?? t('common.account')}
      </button>
      <ul id={panelId} className="m-account__menu" hidden={!open}>
        {groupNavItems(items).map((group, groupIndex) => {
          const links = group.items.map((item) => (
            <li key={item.to}>
              <MenuLink
                item={item}
                onNavigate={() => {
                  setOpen(false);
                  onNavigate();
                }}
              />
            </li>
          ));
          if (group.label === null) return links;
          const headingId = panelId + '-g' + groupIndex;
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
        {footer ? <li className="m-account__footer">{footer}</li> : null}
      </ul>
    </div>
  );
}

/**
 * Marco comun: enlace para saltar al contenido, cabecera fija de UNA línea en escritorio (marca, menú principal corto
 * con submenús, acciones y menú de la cuenta), navegación plegable en móvil y pie.
 */
export function AppShell({
  brand,
  brandSuffix,
  tone = 'light',
  nav,
  actions,
  cta,
  accountNav,
  accountLabel,
  accountFooter,
  footer,
  children,
}: AppShellProps) {
  const { t } = useTranslation();
  useScrollableRegions(t('common.scrollableTable'));
  const [open, setOpen] = useState(false);
  const toggleRef = useRef<HTMLButtonElement>(null);
  const { pathname } = useLocation();
  const close = () => setOpen(false);
  useEffect(() => setOpen(false), [pathname]);
  // Menú móvil abierto: Esc lo cierra y devuelve el foco al botón (los submenús abiertos lo interceptan antes).
  useEffect(() => {
    if (!open) return;
    const onKey = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setOpen(false);
        toggleRef.current?.focus();
      }
    };
    document.addEventListener('keydown', onKey);
    return () => document.removeEventListener('keydown', onKey);
  }, [open]);
  return (
    <BreadcrumbProvider>
      <div className="m-app">
        <a className="m-skip" href="#main">
          {t('common.skipToContent')}
        </a>
        <header className={'m-header' + (tone === 'dark' ? ' m-header--dark' : '')}>
          <div className="m-header__inner">
            <div className="m-header__bar">
              <NavLink to="/" className="m-header__brand" onClick={close}>
                <BrandMark />
                <Wordmark name={brand} />
                {brandSuffix ? <span className="m-header__brand-suffix">{brandSuffix}</span> : null}
              </NavLink>
              <button
                ref={toggleRef}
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
                {nav.map((item) =>
                  item.children && item.children.length > 0 ? (
                    <NavDropdown key={item.to} item={item} onNavigate={close} />
                  ) : (
                    <li key={item.to}>
                      <MenuLink item={item} onNavigate={close} />
                    </li>
                  ),
                )}
              </ul>
              <div className="m-nav__actions">
                {cta}
                <LanguageSwitcher compact />
                {actions}
                {accountNav && accountNav.length > 0 ? (
                  <AccountMenu items={accountNav} label={accountLabel} footer={accountFooter} onNavigate={close} />
                ) : null}
              </div>
            </nav>
          </div>
        </header>
        <main id="main" className="m-main" tabIndex={-1}>
          <ScrollToTopOnNavigate />
          {children}
        </main>
        {footer ?? (
          <footer className="m-footer">
            <p>{t('common.footer')}</p>
          </footer>
        )}
      </div>
    </BreadcrumbProvider>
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
