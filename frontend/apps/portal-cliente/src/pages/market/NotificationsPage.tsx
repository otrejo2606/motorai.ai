import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  useMarkAllNotificationsRead,
  useNotificationPreferences,
  useNotifications,
  useUnreadNotificationCount,
  useUpdateNotificationPreferences,
} from '@motoria/api';
import { Button, Card, CheckboxField, EmptyState, ErrorAlert, Loading, PageTitle, Pagination } from '@motoria/ui';
import { NotificationItem, useOpenNotification } from './NotificationBell';
import './market.css';

/** Bandeja completa con paginacion y la preferencia de correo (add-captacion-mercado, design D2). */
export function NotificationsPage() {
  const { t } = useTranslation();
  const [page, setPage] = useState(0);
  const list = useNotifications(page);
  const count = useUnreadNotificationCount(true);
  const markAll = useMarkAllNotificationsRead();
  const preferences = useNotificationPreferences();
  const updatePreferences = useUpdateNotificationPreferences();
  const openNotification = useOpenNotification();
  const items = list.data?.items ?? [];
  const unread = count.data?.count ?? 0;

  return (
    <>
      <PageTitle subtitle={t('market.notifications.subtitle')}>{t('market.notifications.title')}</PageTitle>
      <div className="m-actions">
        <Button variant="secondary" disabled={unread === 0} loading={markAll.isPending} onClick={() => markAll.mutate()}>
          {t('market.notifications.markAll')}
        </Button>
      </div>
      {list.isLoading ? <Loading /> : null}
      <ErrorAlert error={list.error ?? markAll.error} />
      {list.data && items.length === 0 ? <EmptyState>{t('market.notifications.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <ul className="m-notif-list">
          {items.map((notification) => (
            <li key={notification.id}>
              <NotificationItem notification={notification} onOpen={() => openNotification(notification)} />
            </li>
          ))}
        </ul>
      ) : null}
      {list.data && list.data.total > list.data.size ? (
        <Pagination page={list.data.page} size={list.data.size} total={list.data.total} onChange={setPage} />
      ) : null}

      <Card title={t('market.notifications.preferencesTitle')}>
        {preferences.isLoading ? <Loading /> : null}
        <ErrorAlert error={preferences.error ?? updatePreferences.error} />
        {preferences.data ? (
          <CheckboxField
            label={t('market.notifications.emailEnabled')}
            checked={updatePreferences.isPending ? Boolean(updatePreferences.variables?.emailEnabled) : preferences.data.emailEnabled}
            disabled={updatePreferences.isPending}
            onChange={(event) => updatePreferences.mutate({ emailEnabled: event.target.checked })}
          />
        ) : null}
        <p className="m-field__hint">{t('market.notifications.emailHint')}</p>
      </Card>
    </>
  );
}
