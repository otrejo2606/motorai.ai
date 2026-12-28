import { useEffect, useId, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import { AuthButtons, useRoles, useSignOut } from '../auth';
import { initialsOf } from './initials';

/** Roles que se muestran, del de mas alcance al de menos. */
const ROLE_ORDER = ['ADMIN', 'BACKOFFICE', 'BANK', 'NOTARY', 'PARTNER', 'DEALER', 'SELLER'];

export interface UserMenuProps {
  rolesClaim: string;
  /** Consola de cuenta del proveedor (Keycloak: {authority}/account). Vacio: no se muestra el enlace. */
  accountUrl?: string;
}

/**
 * Menu de la cuenta del backoffice: avatar con iniciales, nombre, correo y roles de quien esta conectado, enlace a la
 * cuenta y cierre de sesion. Se cierra con Escape, al hacer clic fuera o al elegir una opcion; el foco vuelve al boton.
 */
export function UserMenu({ rolesClaim, accountUrl }: UserMenuProps) {
  const { t } = useTranslation();
  const auth = useAuth();
  const signOut = useSignOut();
  const roles = useRoles(rolesClaim);
  const [open, setOpen] = useState(false);
  const rootRef = useRef<HTMLDivElement>(null);
  const buttonRef = useRef<HTMLButtonElement>(null);
  const menuId = useId();

  useEffect(() => {
    if (!open) return undefined;
    const onKey = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setOpen(false);
        buttonRef.current?.focus();
      }
    };
    const onClick = (event: MouseEvent) => {
      if (!rootRef.current?.contains(event.target as Node)) setOpen(false);
    };
    window.addEventListener('keydown', onKey);
    window.addEventListener('mousedown', onClick);
    return () => {
      window.removeEventListener('keydown', onKey);
      window.removeEventListener('mousedown', onClick);
    };
  }, [open]);

  if (auth.isLoading) return null;
  if (!auth.isAuthenticated || !auth.user) return <AuthButtons />;

  const profile = auth.user.profile;
  const name = (profile.name || [profile.given_name, profile.family_name].filter(Boolean).join(' ') || profile.preferred_username || '').trim();
  const email = profile.email ?? '';
  const display = name || email || t('userMenu.anonymous');
  const shownRoles = ROLE_ORDER.filter((role) => roles.includes(role));

  return (
    <div className="m-user" ref={rootRef}>
      <button
        type="button"
        ref={buttonRef}
        className="m-user__button"
        aria-haspopup="true"
        aria-expanded={open}
        aria-controls={menuId}
        onClick={() => setOpen((value) => !value)}
      >
        <span className="m-user__avatar" aria-hidden="true">
          {initialsOf(display)}
        </span>
        <span className="m-user__who">
          <span className="m-user__name">{display}</span>
          {shownRoles[0] ? <span className="m-user__role">{t('userMenu.role.' + shownRoles[0])}</span> : null}
        </span>
        <svg className="m-user__chevron" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <path d="M6 9l6 6 6-6" />
        </svg>
        <span className="m-visually-hidden">{t('userMenu.open')}</span>
      </button>
      {open ? (
        <div className="m-user__panel" id={menuId}>
          <div className="m-user__card">
            <span className="m-user__avatar m-user__avatar--lg" aria-hidden="true">
              {initialsOf(display)}
            </span>
            <div className="m-user__card-text">
              <p className="m-user__card-label">{t('userMenu.signedInAs')}</p>
              <p className="m-user__card-name">{display}</p>
              {email ? <p className="m-user__card-email">{email}</p> : null}
            </div>
          </div>
          {shownRoles.length > 0 ? (
            <div className="m-user__roles">
              <p className="m-user__card-label">{t('userMenu.roles')}</p>
              <ul>
                {shownRoles.map((role) => (
                  <li key={role}>{t('userMenu.role.' + role)}</li>
                ))}
              </ul>
            </div>
          ) : null}
          <div className="m-user__actions">
            {accountUrl ? (
              <a className="m-user__action" href={accountUrl} target="_blank" rel="noopener noreferrer">
                <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                  <circle cx="12" cy="8" r="4" />
                  <path d="M4 21c1-4 4-6 8-6s7 2 8 6" />
                </svg>
                {t('userMenu.account')}
              </a>
            ) : null}
            <button type="button" className="m-user__action m-user__action--danger" onClick={signOut}>
              <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.9" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
                <path d="M15 4h4v16h-4M10 8l-4 4 4 4M6 12h10" />
              </svg>
              {t('auth.signOut')}
            </button>
          </div>
        </div>
      ) : null}
    </div>
  );
}
