import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { PageTitle } from '@motoria/ui';

/** Ruta desconocida del backoffice: antes redirigía en silencio al tablero y ocultaba los enlaces rotos. */
export function NotFoundPage() {
  const { t } = useTranslation();
  return (
    <>
      <PageTitle>{t('notFound.title')}</PageTitle>
      <p>{t('notFound.backofficeBody')}</p>
      <p>
        <Link to="/dashboard">{t('notFound.backofficeBack')}</Link>
      </p>
    </>
  );
}
