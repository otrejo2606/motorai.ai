import { useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  CHECKLIST_CATEGORIES,
  FAIL_EFFECTS,
  useAdminChecklist,
  useUpdateChecklistItem,
  type ChecklistCategory,
  type ChecklistItem,
  type FailEffect,
} from '@motoria/api';
import {
  Badge,
  Button,
  Card,
  CheckboxField,
  ErrorAlert,
  Loading,
  PageTitle,
  SelectField,
  TextField,
  useEnumOptions,
} from '@motoria/ui';
import { appConfig } from '../config';

const CODE_PATTERN = /^[A-Z_]{2,40}$/;
const KEY_PATTERN = /^[A-Za-z0-9._]{3,120}$/;

function ItemEditor({ item, country }: { item: ChecklistItem; country: string }) {
  const { t, i18n } = useTranslation();
  const update = useUpdateChecklistItem();
  const categoryOptions = useEnumOptions(CHECKLIST_CATEGORIES, 'checklistCategory');
  const effectOptions = useEnumOptions(FAIL_EFFECTS, 'failEffect');
  const [draft, setDraft] = useState(item);
  // Al recargar la lista (por ejemplo despues de guardar) el borrador vuelve a lo guardado.
  useEffect(() => {
    setDraft(item);
  }, [item]);
  const valid = KEY_PATTERN.test(draft.labelKey) && draft.order >= 1 && draft.order <= 99;

  return (
    <Card title={(i18n.exists(draft.labelKey) ? t(draft.labelKey) : draft.code) + ' (' + draft.code + ')'}>
      <ErrorAlert error={update.error} />
      <div className="m-form-grid">
        <SelectField
          label={t('fields.category')}
          options={categoryOptions}
          value={draft.category}
          onChange={(event) => setDraft({ ...draft, category: event.target.value as ChecklistCategory })}
        />
        <SelectField
          label={t('fields.failEffect')}
          options={effectOptions}
          value={draft.failEffect}
          onChange={(event) => setDraft({ ...draft, failEffect: event.target.value as FailEffect })}
        />
        <TextField
          label={t('backoffice.protocol.order')}
          inputMode="numeric"
          value={String(draft.order)}
          onChange={(event) => setDraft({ ...draft, order: Number(event.target.value.replace(/[^0-9]/g, '')) || 0 })}
        />
        <TextField
          label={t('fields.labelKey')}
          value={draft.labelKey}
          maxLength={120}
          onChange={(event) => setDraft({ ...draft, labelKey: event.target.value })}
        />
      </div>
      <CheckboxField label={t('fields.required')} checked={draft.required} onChange={(event) => setDraft({ ...draft, required: event.target.checked })} />
      <CheckboxField label={t('fields.active')} checked={draft.active} onChange={(event) => setDraft({ ...draft, active: event.target.checked })} />
      <Button
        disabled={!valid}
        loading={update.isPending}
        onClick={() =>
          update.mutate({
            country,
            code: draft.code,
            body: {
              category: draft.category,
              required: draft.required,
              order: draft.order,
              labelKey: draft.labelKey,
              failEffect: draft.failEffect,
              active: draft.active,
            },
          })
        }
      >
        {t('common.save')}
      </Button>
      {update.isSuccess ? <Badge tone="success">{t('backoffice.checklistAdmin.saved')}</Badge> : null}
    </Card>
  );
}

/** Lista de revision mecanica configurable por pais (solo ADMIN). */
export function ChecklistPage() {
  const { t } = useTranslation();
  const country = appConfig.country;
  const checklist = useAdminChecklist(country);
  const [newCode, setNewCode] = useState('');
  const [added, setAdded] = useState<ChecklistItem[]>([]);
  const items = [...(checklist.data ?? []), ...added.filter((item) => !(checklist.data ?? []).some((saved) => saved.code === item.code))];

  return (
    <>
      <PageTitle subtitle={t('backoffice.checklistAdmin.subtitle')}>{t('backoffice.checklistAdmin.title')}</PageTitle>
      {checklist.isLoading ? <Loading /> : null}
      <ErrorAlert error={checklist.error} />
      <div className="m-grid">
        {items.map((item) => (
          <ItemEditor key={item.code} item={item} country={country} />
        ))}
      </div>
      <Card title={t('backoffice.checklistAdmin.add')}>
        <TextField
          label={t('backoffice.checklistAdmin.newCode')}
          value={newCode}
          maxLength={40}
          onChange={(event) => setNewCode(event.target.value.toUpperCase())}
        />
        <Button
          disabled={!CODE_PATTERN.test(newCode) || items.some((item) => item.code === newCode)}
          onClick={() => {
            setAdded([
              ...added,
              {
                code: newCode,
                category: 'ENGINE',
                required: false,
                order: 99,
                labelKey: 'checklist.items.' + newCode,
                failEffect: 'NONE',
                active: true,
              },
            ]);
            setNewCode('');
          }}
        >
          {t('backoffice.checklistAdmin.add')}
        </Button>
      </Card>
    </>
  );
}
