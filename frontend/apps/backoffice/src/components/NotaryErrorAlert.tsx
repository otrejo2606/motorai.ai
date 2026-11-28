import { useTranslation } from 'react-i18next';
import { ApiError } from '@motoria/api';
import { Alert, ErrorAlert } from '@motoria/ui';

/** Grupo de details al que pertenece cada nombre que sigue a un codigo (ver NotaryErrorCodes en el backend). */
const GROUP_NAMESPACE: Record<string, string> = {
  NOTARY_FIELDS_MISSING: 'notary.fields.',
  NOTARY_DOCUMENTS_MISSING: 'notary.documentType.',
  NOTARY_DOCUMENT_REJECTED: 'notary.documentType.',
  NOTARY_DOCUMENT_NOT_ACCEPTED: 'notary.documentType.',
  NOTARY_CREDENTIAL_UNVERIFIED: 'notary.credential.',
  NOTARY_CREDENTIAL_LAPSED: 'notary.credential.',
};

/**
 * Errores del modulo de notarios (codigos NOTARY_*) con sus details traducidos por grupo; igual al del portal
 * (apps/portal-cliente/src/pages/notary/NotaryErrorAlert.tsx). Otros errores usan el ErrorAlert comun.
 */
export function NotaryErrorAlert({ error }: { error: unknown }) {
  const { t, i18n } = useTranslation();
  if (!error) return null;
  if (!(error instanceof ApiError) || !i18n.exists('notary.errors.' + error.code)) {
    return <ErrorAlert error={error} />;
  }
  const lines: { text: string; nested: boolean }[] = [];
  let namespace = '';
  for (const detail of error.details) {
    if (detail === error.code) continue;
    if (i18n.exists('notary.errors.' + detail)) {
      lines.push({ text: t('notary.errors.' + detail), nested: false });
      namespace = GROUP_NAMESPACE[detail] ?? '';
    } else if (namespace !== '' && i18n.exists(namespace + detail)) {
      lines.push({ text: t(namespace + detail), nested: true });
    }
  }
  return (
    <Alert tone="error" title={t('common.errorTitle')}>
      <p>{t('notary.errors.' + error.code)}</p>
      {lines.length > 0 ? (
        <ul>
          {lines.map((line, index) => (
            <li key={String(index)} style={line.nested ? { marginLeft: 16 } : undefined}>
              {line.text}
            </li>
          ))}
        </ul>
      ) : null}
    </Alert>
  );
}
