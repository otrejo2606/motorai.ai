import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  CURRENCIES,
  useCreateRunningCost,
  useDeactivateRunningCost,
  useRunningCosts,
  type CreateRunningCostRequest,
} from '@motoria/api';
import {
  Badge,
  Button,
  Card,
  CheckboxField,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  Pagination,
  SelectField,
  TextAreaField,
  TextField,
  useEnumOptions,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../config';

/**
 * Consumo y mantenimiento por marca, modelo y rango de anos, cargados por un ADMIN con su fuente (add-comparador-precio,
 * design D8). El comparador los muestra solo cuando cubren el vehiculo; si no, «Sin dato».
 */

const DATE_PATTERN = /^[0-9]{4}-[0-9]{2}-[0-9]{2}$/;
const DECIMAL_PATTERN = /^[0-9]+([.,][0-9]{1,2})?$/;

interface FormValues {
  brand: string;
  model: string;
  yearFrom: string;
  yearTo: string;
  kmPerLiter: string;
  maintenancePerYear: string;
  currency: string;
  sourceName: string;
  sourceDate: string;
  notes: string;
}

const EMPTY_FORM: FormValues = {
  brand: '',
  model: '',
  yearFrom: '',
  yearTo: '',
  kmPerLiter: '',
  maintenancePerYear: '',
  currency: appConfig.currency,
  sourceName: '',
  sourceDate: '',
  notes: '',
};

function digits(value: string): number | undefined {
  const clean = value.replace(/[^0-9]/g, '');
  return clean === '' ? undefined : Number(clean);
}

function decimal(value: string): number | undefined {
  const clean = value.trim();
  return DECIMAL_PATTERN.test(clean) ? Number(clean.replace(',', '.')) : undefined;
}

export function RunningCostsPage() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const [activeOnly, setActiveOnly] = useState(true);
  const [page, setPage] = useState(0);
  const [adding, setAdding] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const costs = useRunningCosts(activeOnly, page);
  const deactivate = useDeactivateRunningCost();
  const items = costs.data?.items ?? [];

  return (
    <>
      <PageTitle subtitle={t('pricing.admin.runningCosts.subtitle')}>{t('pricing.admin.runningCosts.title')}</PageTitle>
      {notice ? (
        <p role="status" className="m-text-muted">
          {notice}
        </p>
      ) : null}
      {adding ? (
        <RunningCostForm
          onDone={(created) => {
            setAdding(false);
            if (created) setNotice(t('pricing.admin.runningCosts.created'));
          }}
        />
      ) : (
        <p>
          <Button onClick={() => setAdding(true)}>{t('pricing.admin.runningCosts.add')}</Button>
        </p>
      )}
      <CheckboxField
        label={t('pricing.admin.referencePrices.activeOnly')}
        checked={activeOnly}
        onChange={(event) => {
          setActiveOnly(event.target.checked);
          setPage(0);
        }}
      />
      {costs.isLoading ? <Loading /> : null}
      <ErrorAlert error={costs.error ?? deactivate.error} />
      {costs.data && items.length === 0 ? <EmptyState>{t('pricing.admin.runningCosts.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <caption className="m-visually-hidden">{t('pricing.admin.runningCosts.title')}</caption>
            <thead>
              <tr>
                <th scope="col">{t('fields.brand')}</th>
                <th scope="col">{t('fields.model')}</th>
                <th scope="col">{t('pricing.admin.runningCosts.years')}</th>
                <th scope="col">{t('pricing.admin.runningCosts.kmPerLiter')}</th>
                <th scope="col">{t('pricing.admin.runningCosts.maintenancePerYear')}</th>
                <th scope="col">{t('pricing.admin.referencePrices.sourceName')}</th>
                <th scope="col">{t('pricing.admin.referencePrices.loadedBy')}</th>
                <th scope="col">{t('backoffice.columns.status')}</th>
                <th scope="col">{t('backoffice.columns.actions')}</th>
              </tr>
            </thead>
            <tbody>
              {items.map((item) => (
                <tr key={item.id}>
                  <td>{item.brand}</td>
                  <td>{item.model}</td>
                  <td>
                    {item.yearFrom} – {item.yearTo}
                  </td>
                  <td>{item.kmPerLiter !== null ? format.number(item.kmPerLiter) : '—'}</td>
                  <td>{item.maintenancePerYear !== null ? format.price(item.maintenancePerYear, item.currency) : '—'}</td>
                  <td>
                    {item.sourceName} ({format.date(item.sourceDate)})
                  </td>
                  <td>
                    {item.createdBy} ({format.date(item.createdAt)})
                  </td>
                  <td>
                    <Badge tone={item.active ? 'success' : 'neutral'}>
                      {item.active
                        ? t('pricing.admin.referencePrices.activeYes')
                        : t('pricing.admin.referencePrices.activeNo')}
                    </Badge>
                    {!item.active && item.deactivatedBy ? (
                      <div className="m-text-muted">
                        {t('pricing.admin.referencePrices.retiredBy', {
                          by: item.deactivatedBy,
                          date: format.date(item.deactivatedAt),
                        })}
                      </div>
                    ) : null}
                  </td>
                  <td>
                    {item.active ? (
                      <Button
                        variant="secondary"
                        loading={deactivate.isPending && deactivate.variables === item.id}
                        onClick={() =>
                          deactivate.mutate(item.id, {
                            onSuccess: () => setNotice(t('pricing.admin.runningCosts.deactivated')),
                          })
                        }
                      >
                        {t('pricing.admin.referencePrices.deactivate')}
                      </Button>
                    ) : null}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
      {costs.data && items.length > 0 ? (
        <Pagination page={costs.data.page} size={costs.data.size} total={costs.data.total} onChange={setPage} />
      ) : null}
    </>
  );
}

function RunningCostForm({ onDone }: { onDone: (created: boolean) => void }) {
  const { t } = useTranslation();
  const create = useCreateRunningCost();
  const currencyOptions = useEnumOptions(CURRENCIES, 'currency');
  const [values, setValues] = useState<FormValues>(EMPTY_FORM);
  const [showErrors, setShowErrors] = useState(false);

  const set = (patch: Partial<FormValues>) => setValues((current) => ({ ...current, ...patch }));
  const missing = (value: string) => (showErrors && value.trim() === '' ? t('validation.required') : undefined);

  const yearFrom = digits(values.yearFrom);
  const yearTo = digits(values.yearTo);
  const kmPerLiter = decimal(values.kmPerLiter);
  const maintenance = digits(values.maintenancePerYear);
  const noData = kmPerLiter === undefined && maintenance === undefined;
  const valid =
    values.brand.trim() !== '' &&
    values.model.trim() !== '' &&
    yearFrom !== undefined &&
    yearTo !== undefined &&
    yearTo >= yearFrom &&
    !noData &&
    values.sourceName.trim() !== '' &&
    DATE_PATTERN.test(values.sourceDate);

  return (
    <Card title={t('pricing.admin.runningCosts.add')}>
      <form
        className="m-form"
        noValidate
        onSubmit={(event) => {
          event.preventDefault();
          setShowErrors(true);
          if (!valid || yearFrom === undefined || yearTo === undefined) return;
          const body: CreateRunningCostRequest = {
            brand: values.brand.trim(),
            model: values.model.trim(),
            yearFrom,
            yearTo,
            kmPerLiter,
            maintenancePerYear: maintenance,
            currency: maintenance !== undefined ? values.currency : undefined,
            sourceName: values.sourceName.trim(),
            sourceDate: values.sourceDate,
            notes: values.notes.trim() || undefined,
          };
          create.mutate(body, { onSuccess: () => onDone(true) });
        }}
      >
        <TextField label={t('fields.brand')} required maxLength={80} value={values.brand} error={missing(values.brand)} onChange={(event) => set({ brand: event.target.value })} />
        <TextField label={t('fields.model')} required maxLength={80} value={values.model} error={missing(values.model)} onChange={(event) => set({ model: event.target.value })} />
        <TextField label={t('pricing.admin.runningCosts.yearFrom')} required inputMode="numeric" maxLength={4} value={values.yearFrom} error={missing(values.yearFrom)} onChange={(event) => set({ yearFrom: event.target.value })} />
        <TextField
          label={t('pricing.admin.runningCosts.yearTo')}
          required
          inputMode="numeric"
          maxLength={4}
          value={values.yearTo}
          error={
            missing(values.yearTo) ??
            (showErrors && yearFrom !== undefined && yearTo !== undefined && yearTo < yearFrom
              ? t('errors.RUNNING_COST_INVALID')
              : undefined)
          }
          onChange={(event) => set({ yearTo: event.target.value })}
        />
        <TextField
          label={t('pricing.admin.runningCosts.kmPerLiter')}
          inputMode="decimal"
          value={values.kmPerLiter}
          error={showErrors && noData ? t('errors.RUNNING_COST_INVALID') : undefined}
          onChange={(event) => set({ kmPerLiter: event.target.value })}
        />
        <TextField label={t('pricing.admin.runningCosts.maintenancePerYear')} inputMode="numeric" value={values.maintenancePerYear} onChange={(event) => set({ maintenancePerYear: event.target.value })} />
        <SelectField label={t('fields.currency')} options={currencyOptions} value={values.currency} onChange={(event) => set({ currency: event.target.value })} />
        <TextField label={t('pricing.admin.referencePrices.sourceName')} required maxLength={200} value={values.sourceName} error={missing(values.sourceName)} onChange={(event) => set({ sourceName: event.target.value })} />
        <TextField type="date" label={t('pricing.admin.referencePrices.sourceDate')} required value={values.sourceDate} error={showErrors && !DATE_PATTERN.test(values.sourceDate) ? t('validation.required') : undefined} onChange={(event) => set({ sourceDate: event.target.value })} />
        <TextAreaField label={t('fields.notes')} maxLength={500} value={values.notes} onChange={(event) => set({ notes: event.target.value })} />
        <ErrorAlert error={create.error} />
        <div className="m-actions">
          <Button type="submit" loading={create.isPending}>
            {t('common.save')}
          </Button>
          <Button type="button" variant="secondary" onClick={() => onDone(false)}>
            {t('pricing.admin.cancel')}
          </Button>
        </div>
      </form>
    </Card>
  );
}
