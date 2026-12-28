import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useDeedTemplateVariables, useDeedTemplates, useSaveDeedTemplate, type DeedTemplate } from '@motoria/api';
import { Alert, Button, CheckboxField, EmptyState, ErrorAlert, Loading, TextAreaField, TextField, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import { NotaryShell } from './NotaryShell';
import { DeedDocument, Pill } from './caseParts';

/**
 * Plantillas de escritura del notario (add-modulo-notarios D8): las globales de Motoria (solo lectura) y las propias.
 * Las variables van entre llaves dobles, por ejemplo {{vendedor.nombre}}; el texto es Markdown restringido.
 */
export function NotaryTemplatesPage() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const templates = useDeedTemplates('notary');
  const [editing, setEditing] = useState<DeedTemplate | 'new' | null>(null);

  return (
    <NotaryShell>
      <header className="m-ncase-head">
        <div>
          <h1 className="m-ncase-head__title">{t('notaryCase.templates.title')}</h1>
          <p className="m-ncase-head__sub">{t('notaryCase.templates.intro')}</p>
        </div>
        <div className="m-ncase-head__side">
          <Button onClick={() => setEditing('new')}>{t('notaryCase.templates.new')}</Button>
        </div>
      </header>
      <Alert tone="warning">{t('notaryCase.templates.validation')}</Alert>
      {templates.isLoading ? <Loading /> : null}
      <ErrorAlert error={templates.error} />
      {templates.data && templates.data.length === 0 ? <EmptyState>{t('notaryCase.templates.empty')}</EmptyState> : null}
      <div className="m-ncase-templates">
        <ul className="m-ncase-card m-ncase-template-list">
          {(templates.data ?? []).map((template) => (
            <li key={template.id}>
              <button
                type="button"
                className={'m-ncase-template-item' + (editing !== 'new' && editing?.id === template.id ? ' is-active' : '')}
                onClick={() => setEditing(template)}
              >
                <strong>{template.name}</strong>
                <small>
                  {template.global ? t('notaryCase.templates.global') : t('notaryCase.templates.own')} ·{' '}
                  {t('notaryCase.templates.revision', { revision: template.revision, date: format.date(template.updatedAt) })}
                </small>
                {!template.active ? <Pill tone="todo">{t('notaryCase.templates.inactive')}</Pill> : null}
              </button>
            </li>
          ))}
        </ul>
        {editing ? (
          <TemplateEditor key={editing === 'new' ? 'new' : editing.id} template={editing === 'new' ? null : editing} onDone={() => setEditing(null)} />
        ) : (
          <div className="m-ncase-card m-ncase-empty">
            <p>{t('notaryCase.templates.pick')}</p>
          </div>
        )}
      </div>
    </NotaryShell>
  );
}

export function TemplateEditor({
  template,
  onDone,
  scope = 'notary',
}: {
  template: DeedTemplate | null;
  onDone: () => void;
  scope?: 'notary' | 'backoffice';
}) {
  const { t } = useTranslation();
  const save = useSaveDeedTemplate(scope);
  const variables = useDeedTemplateVariables(scope);
  const readOnly = template != null && !template.mine && scope === 'notary';
  const [name, setName] = useState(template?.name ?? '');
  const [description, setDescription] = useState(template?.description ?? '');
  const [body, setBody] = useState(template?.body ?? '');
  const [active, setActive] = useState(template?.active ?? true);
  const submit = () =>
    save.mutate(
      { id: template?.id, body: { name: name.trim(), description: description.trim() || undefined, body, active } },
      { onSuccess: onDone },
    );
  return (
    <section className="m-ncase-card m-ncase-template-editor">
      <h2 className="m-ncase-card__title">{template ? template.name : t('notaryCase.templates.new')}</h2>
      {readOnly ? <p className="m-ncase-muted">{t('notaryCase.templates.readOnly')}</p> : null}
      <TextField label={t('notaryCase.templates.name')} required maxLength={120} disabled={readOnly} value={name} onChange={(event) => setName(event.target.value)} />
      <TextField label={t('notaryCase.templates.description')} maxLength={500} disabled={readOnly} value={description} onChange={(event) => setDescription(event.target.value)} />
      <TextAreaField
        label={t('notaryCase.templates.body')}
        hint={t('notaryCase.draft.bodyHint', { example: '{{vendedor.nombre}}' })}
        className="m-ncase-editor"
        rows={18}
        readOnly={readOnly}
        value={body}
        onChange={(event) => setBody(event.target.value)}
      />
      {variables.data ? (
        <details className="m-ncase-preview">
          <summary>{t('notaryCase.templates.variables')}</summary>
          <ul className="m-ncase-vars">
            {variables.data.map((variable) => (
              <li key={variable}>
                <code>{'{{' + variable + '}}'}</code>
              </li>
            ))}
          </ul>
        </details>
      ) : null}
      <details className="m-ncase-preview">
        <summary>{t('notaryCase.draft.preview')}</summary>
        <DeedDocument body={body} compact />
      </details>
      {!readOnly ? <CheckboxField label={t('notaryCase.templates.active')} checked={active} onChange={(event) => setActive(event.target.checked)} /> : null}
      <ErrorAlert error={save.error} />
      <div className="m-ncase-actions">
        <Button variant="secondary" onClick={onDone}>
          {t('notaryCase.cancel')}
        </Button>
        {!readOnly ? (
          <Button loading={save.isPending} disabled={!name.trim() || !body.trim()} onClick={submit}>
            {t('notaryCase.save')}
          </Button>
        ) : null}
      </div>
    </section>
  );
}
