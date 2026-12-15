import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import { defaultSavedSearchName, searchParamsToSaved, useCreateSavedSearch } from '@motoria/api';
import { Alert, Button, Dialog, ErrorAlert, TextField } from '@motoria/ui';

const NAME_MAX = 80;

/**
 * «Crear alerta» en la busqueda (add-captacion-mercado, design D4): guarda los filtros de la URL actual (sin pagina ni
 * orden) con un nombre sugerido que el usuario puede cambiar. Solo con sesion.
 */
export function SaveSearchButton({ searchParams }: { searchParams: URLSearchParams }) {
  const { t } = useTranslation();
  const auth = useAuth();
  const create = useCreateSavedSearch();
  const [open, setOpen] = useState(false);
  const [name, setName] = useState('');
  const [done, setDone] = useState(false);

  if (!auth.isAuthenticated) return null;

  const start = () => {
    create.reset();
    setDone(false);
    setName(defaultSavedSearchName(searchParams, t('market.alerts.defaultName')));
    setOpen(true);
  };
  const trimmed = name.trim();

  return (
    <>
      <Button variant="secondary" className="m-save-search" aria-haspopup="dialog" onClick={start}>
        {t('market.alerts.create')}
      </Button>
      <Dialog
        open={open}
        title={t('market.alerts.createTitle')}
        onClose={() => setOpen(false)}
        footer={
          done ? (
            <>
              <Link className="m-btn m-btn--secondary" to="/alerts">
                {t('market.alerts.manage')}
              </Link>
              <Button onClick={() => setOpen(false)}>{t('common.close')}</Button>
            </>
          ) : (
            <>
              <Button variant="secondary" onClick={() => setOpen(false)}>
                {t('common.cancel')}
              </Button>
              <Button
                type="submit"
                form="save-search-form"
                disabled={trimmed === ''}
                loading={create.isPending}
              >
                {t('market.alerts.save')}
              </Button>
            </>
          )
        }
      >
        {done ? (
          <Alert tone="success" title={t('market.alerts.saved')}>
            <p>{t('market.alerts.savedBody')}</p>
          </Alert>
        ) : (
          <form
            id="save-search-form"
            className="m-form"
            noValidate
            onSubmit={(event) => {
              event.preventDefault();
              if (trimmed === '') return;
              create.mutate(
                { name: trimmed, params: searchParamsToSaved(searchParams) },
                { onSuccess: () => setDone(true) },
              );
            }}
          >
            <p>{t('market.alerts.createBody')}</p>
            <TextField
              label={t('market.alerts.name')}
              required
              maxLength={NAME_MAX}
              value={name}
              onChange={(event) => setName(event.target.value)}
            />
            <ErrorAlert error={create.error} />
          </form>
        )}
      </Dialog>
    </>
  );
}
