import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  savedToSearchParams,
  useDeleteSavedSearch,
  useSavedSearches,
  useUpdateSavedSearch,
  type SavedSearch,
} from '@motoria/api';
import { Badge, Button, Card, Dialog, EmptyState, ErrorAlert, Loading, PageTitle, TextField, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import './market.css';

/** Enlace a /search con los filtros de la alerta. */
export function alertSearchPath(alert: Pick<SavedSearch, 'params'>): string {
  const query = savedToSearchParams(alert.params).toString();
  return '/search' + (query ? '?' + query : '');
}

function RenameDialog({ alert, onClose }: { alert: SavedSearch | null; onClose: () => void }) {
  const { t } = useTranslation();
  const update = useUpdateSavedSearch();
  const [name, setName] = useState(alert?.name ?? '');
  const trimmed = name.trim();
  return (
    <Dialog
      open={alert !== null}
      title={t('market.alerts.renameTitle')}
      onClose={onClose}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            {t('common.cancel')}
          </Button>
          <Button type="submit" form="rename-alert-form" disabled={trimmed === ''} loading={update.isPending}>
            {t('common.save')}
          </Button>
        </>
      }
    >
      <form
        id="rename-alert-form"
        className="m-form"
        noValidate
        onSubmit={(event) => {
          event.preventDefault();
          if (!alert || trimmed === '') return;
          update.mutate({ id: alert.id, name: trimmed }, { onSuccess: onClose });
        }}
      >
        <TextField label={t('market.alerts.name')} required maxLength={80} value={name} onChange={(event) => setName(event.target.value)} />
        <ErrorAlert error={update.error} />
      </form>
    </Dialog>
  );
}

function DeleteDialog({ alert, onClose }: { alert: SavedSearch | null; onClose: () => void }) {
  const { t } = useTranslation();
  const remove = useDeleteSavedSearch();
  return (
    <Dialog
      open={alert !== null}
      title={t('market.alerts.deleteTitle')}
      onClose={onClose}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            {t('common.cancel')}
          </Button>
          <Button
            variant="danger"
            loading={remove.isPending}
            onClick={() => alert && remove.mutate(alert.id, { onSuccess: onClose })}
          >
            {t('market.alerts.delete')}
          </Button>
        </>
      }
    >
      <p>{t('market.alerts.deleteBody', { name: alert?.name ?? '' })}</p>
      <ErrorAlert error={remove.error} />
    </Dialog>
  );
}

/** Mis alertas de busqueda (add-captacion-mercado, design D4): activar, renombrar, borrar y ver resultados. */
export function AlertsPage() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const alerts = useSavedSearches();
  const update = useUpdateSavedSearch();
  const [renaming, setRenaming] = useState<SavedSearch | null>(null);
  const [deleting, setDeleting] = useState<SavedSearch | null>(null);
  const items = alerts.data ?? [];

  return (
    <>
      <PageTitle subtitle={t('market.alerts.subtitle')}>{t('market.alerts.title')}</PageTitle>
      <p>
        <Link to="/search">{t('market.alerts.goSearch')}</Link>
      </p>
      {alerts.isLoading ? <Loading /> : null}
      <ErrorAlert error={alerts.error ?? update.error} />
      {alerts.data && items.length === 0 ? <EmptyState>{t('market.alerts.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <ul className="m-alert-list">
          {items.map((alert) => {
            const filters = Object.keys(alert.params ?? {}).length;
            return (
              <li key={alert.id}>
                <Card
                  title={alert.name}
                  actions={
                    <div className="m-actions">
                      <Link className="m-btn m-btn--primary" to={alertSearchPath(alert)}>
                        {t('market.alerts.viewResults')}
                      </Link>
                      <Button variant="secondary" aria-haspopup="dialog" onClick={() => setRenaming(alert)}>
                        {t('market.alerts.rename')}
                      </Button>
                      <Button variant="danger" aria-haspopup="dialog" onClick={() => setDeleting(alert)}>
                        {t('market.alerts.delete')}
                      </Button>
                    </div>
                  }
                >
                  <p className="m-alert-list__meta">
                    <Badge tone={alert.active ? 'success' : 'neutral'}>
                      {alert.active ? t('market.alerts.active') : t('market.alerts.inactive')}
                    </Badge>
                    <span>{t('market.alerts.filters', { count: filters })}</span>
                    <span>{t('market.alerts.createdAt', { date: format.date(alert.createdAt) })}</span>
                    {alert.lastCheckedAt ? (
                      <span>{t('market.alerts.lastChecked', { date: format.dateTime(alert.lastCheckedAt) })}</span>
                    ) : null}
                  </p>
                  <label className="m-check">
                    <input
                      type="checkbox"
                      className="m-check__input"
                      checked={update.isPending && update.variables?.id === alert.id ? Boolean(update.variables.active) : alert.active}
                      disabled={update.isPending && update.variables?.id === alert.id}
                      onChange={(event) => update.mutate({ id: alert.id, active: event.target.checked })}
                    />
                    <span className="m-check__label">{t('market.alerts.toggle', { name: alert.name })}</span>
                  </label>
                </Card>
              </li>
            );
          })}
        </ul>
      ) : null}
      {renaming ? <RenameDialog key={renaming.id} alert={renaming} onClose={() => setRenaming(null)} /> : null}
      <DeleteDialog alert={deleting} onClose={() => setDeleting(null)} />
    </>
  );
}
