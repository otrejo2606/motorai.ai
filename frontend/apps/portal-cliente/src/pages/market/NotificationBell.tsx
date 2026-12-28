import { useEffect, useId, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import {
  safeNotificationLink,
  useMarkAllNotificationsRead,
  useMarkNotificationRead,
  useNotifications,
  useUnreadNotificationCount,
  type Notification,
} from '@motoria/api';
import { ErrorAlert, Loading, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import './market.css';

const PANEL_SIZE = 10;

function BellIcon() {
  return (
    <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true" focusable="false">
      <path d="M6 8a6 6 0 1 1 12 0c0 7 3 8 3 8H3s3-1 3-8" />
      <path d="M10.3 20a1.9 1.9 0 0 0 3.4 0" />
    </svg>
  );
}

/** Abre un aviso: lo marca leido y navega a su enlace si es una ruta interna del portal. */
export function useOpenNotification() {
  const navigate = useNavigate();
  const markRead = useMarkNotificationRead();
  return (notification: Notification) => {
    if (!notification.readAt) markRead.mutate(notification.id);
    const link = safeNotificationLink(notification.link);
    if (link) navigate(link);
  };
}

/** Un aviso como texto plano (titulo y cuerpo llegan del backend; nunca se interpretan como HTML). */
export function NotificationItem({ notification, onOpen }: { notification: Notification; onOpen: () => void }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const unread = !notification.readAt;
  return (
    <button
      type="button"
      className={'m-notif' + (unread ? ' m-notif--unread' : '')}
      onClick={onOpen}
    >
      <span className="m-notif__title">
        {unread ? <span className="m-visually-hidden">{t('market.notifications.unreadMark')} </span> : null}
        {notification.title}
      </span>
      <span className="m-notif__body">{notification.body}</span>
      <span className="m-notif__meta">
        {t('notificationType.' + notification.type)} · {format.dateTime(notification.createdAt)}
      </span>
    </button>
  );
}

/** Campana de la cabecera (solo con sesion): contador cada 60 s y los ultimos 10 avisos. */
export function NotificationBell() {
  const { t } = useTranslation();
  const auth = useAuth();
  const [open, setOpen] = useState(false);
  const panelId = useId();
  const root = useRef<HTMLDivElement>(null);
  const button = useRef<HTMLButtonElement>(null);
  const count = useUnreadNotificationCount(auth.isAuthenticated);
  const list = useNotifications(0, { size: PANEL_SIZE, enabled: open && auth.isAuthenticated });
  const markAll = useMarkAllNotificationsRead();
  const openNotification = useOpenNotification();

  useEffect(() => {
    if (!open) return undefined;
    const onPointer = (event: MouseEvent) => {
      if (root.current && !root.current.contains(event.target as Node)) setOpen(false);
    };
    document.addEventListener('mousedown', onPointer);
    return () => document.removeEventListener('mousedown', onPointer);
  }, [open]);

  if (!auth.isAuthenticated) return null;
  const unread = count.data?.count ?? 0;
  const items = list.data?.items ?? [];
  const close = (returnFocus: boolean) => {
    setOpen(false);
    if (returnFocus) button.current?.focus();
  };

  return (
    <div
      className="m-bell"
      ref={root}
      onKeyDown={(event) => {
        if (event.key === 'Escape' && open) {
          event.stopPropagation();
          close(true);
        }
      }}
    >
      <button
        ref={button}
        type="button"
        className="m-bell__button"
        aria-expanded={open}
        aria-controls={panelId}
        aria-label={unread > 0 ? t('market.notifications.bellUnread', { count: unread }) : t('market.notifications.bell')}
        onClick={() => setOpen((value) => !value)}
      >
        <BellIcon />
        {unread > 0 ? (
          <span className="m-bell__badge" aria-hidden="true">
            {unread > 99 ? '99+' : unread}
          </span>
        ) : null}
      </button>
      {open ? (
        <div id={panelId} className="m-bell__panel" role="region" aria-label={t('market.notifications.title')}>
          <div className="m-bell__header">
            <h2 className="m-bell__title">{t('market.notifications.title')}</h2>
            <button
              type="button"
              className="m-search-link m-bell__link"
              disabled={unread === 0 || markAll.isPending}
              onClick={() => markAll.mutate()}
            >
              {t('market.notifications.markAll')}
            </button>
          </div>
          {list.isLoading ? <Loading /> : null}
          <ErrorAlert error={list.error ?? markAll.error} />
          {list.data && items.length === 0 ? <p className="m-bell__empty">{t('market.notifications.empty')}</p> : null}
          {items.length > 0 ? (
            <ul className="m-bell__list">
              {items.map((notification) => (
                <li key={notification.id}>
                  <NotificationItem
                    notification={notification}
                    onOpen={() => {
                      close(false);
                      openNotification(notification);
                    }}
                  />
                </li>
              ))}
            </ul>
          ) : null}
          <p className="m-bell__footer">
            <Link to="/notifications" onClick={() => close(false)}>
              {t('market.notifications.seeAll')}
            </Link>
          </p>
        </div>
      ) : null}
    </div>
  );
}
