import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  CURRENCIES,
  MAINTENANCE_KINDS,
  VEHICLE_SIZES,
  useCreateMaintenancePlan,
  useDeactivateMaintenancePlan,
  useMaintenancePlans,
  useRunningCostsConfig,
  type CreateMaintenancePlanRequest,
  type MaintenanceKind,
  type MaintenancePlan,
} from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  Card,
  EmptyState,
  ErrorAlert,
  Loading,
  Pagination,
  SelectField,
  TextAreaField,
  TextField,
  useEnumOptions,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../config';
import { parseAmount, type ParseResult } from '../forms/amounts';

/**
 * add-costo-de-uso, en «Consumo y mantenimiento» del backoffice:
 *  - los valores vigentes del gasto de combustible de la ficha (solo lectura: son configuración del despliegue);
 *  - el plan de mantenimiento de referencia que carga el ADMIN con su fuente, por marca y modelo o por tamaño.
 * Motoria nunca inventa estas cifras: cada línea exige fuente y fecha, y se da de baja en vez de editarse.
 */

const DATE_PATTERN = /^[0-9]{4}-[0-9]{2}-[0-9]{2}$/;

export function RunningCostsConfigCard() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const config = useRunningCostsConfig();
  const data = config.data;
  if (!data) return config.error ? <ErrorAlert error={config.error} /> : null;
  const price = (value: number | null) =>
    value === null ? t('runningCosts.admin.notSet') : format.price(value, data.currency);
  const noPrices = data.gasolinePrice === null && data.dieselPrice === null && data.electricityKwhPrice === null;
  return (
    <Card title={t('runningCosts.admin.configTitle')}>
      <p className="m-text-muted">{t('runningCosts.admin.configIntro')}</p>
      {noPrices ? <Alert tone="warning">{t('runningCosts.admin.noPrices')}</Alert> : null}
      <dl className="m-dl">
        <div className="m-dl__row">
          <dt>{t('runningCosts.admin.annualKm')}</dt>
          <dd>{format.number(data.annualKm)}</dd>
        </div>
        <div className="m-dl__row">
          <dt>{t('runningCosts.admin.gasoline')}</dt>
          <dd>{price(data.gasolinePrice)}</dd>
        </div>
        <div className="m-dl__row">
          <dt>{t('runningCosts.admin.diesel')}</dt>
          <dd>{price(data.dieselPrice)}</dd>
        </div>
        <div className="m-dl__row">
          <dt>{t('runningCosts.admin.electricity')}</dt>
          <dd>{price(data.electricityKwhPrice)}</dd>
        </div>
        <div className="m-dl__row">
          <dt>{t('runningCosts.admin.priceDate')}</dt>
          <dd>{data.priceDate ? format.date(data.priceDate) : t('runningCosts.admin.notSet')}</dd>
        </div>
        <div className="m-dl__row">
          <dt>{t('runningCosts.admin.priceSource')}</dt>
          <dd>{data.priceSource ?? t('runningCosts.admin.notSet')}</dd>
        </div>
      </dl>
      <p className="m-text-muted">{t('runningCosts.admin.epaNote')}</p>
    </Card>
  );
}

export function MaintenancePlanSection() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const [page, setPage] = useState(0);
  const [adding, setAdding] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const plans = useMaintenancePlans(true, page);
  const deactivate = useDeactivateMaintenancePlan();
  const items = plans.data?.items ?? [];
  const scopeText = (item: MaintenancePlan) =>
    item.brand
      ? item.brand + ' ' + (item.model ?? '') + ' · ' + (item.yearFrom ? item.yearFrom + '–' + item.yearTo : t('runningCosts.admin.allYears'))
      : t('carServices.size.' + item.vehicleSize);
  const intervalText = (item: MaintenancePlan) =>
    [
      item.intervalKm !== null ? t('runningCosts.maintenance.everyKm', { km: format.number(item.intervalKm) }) : null,
      item.intervalMonths !== null ? t('runningCosts.maintenance.everyMonths', { count: item.intervalMonths }) : null,
    ]
      .filter(Boolean)
      .join(' / ');

  return (
    <section aria-labelledby="maintenance-plan-title">
      <h2 id="maintenance-plan-title">{t('runningCosts.admin.planTitle')}</h2>
      <p className="m-text-muted">{t('runningCosts.admin.planSubtitle')}</p>
      {notice ? (
        <p role="status" className="m-text-muted">
          {notice}
        </p>
      ) : null}
      {adding ? (
        <MaintenancePlanForm
          onDone={(created) => {
            setAdding(false);
            if (created) setNotice(t('runningCosts.admin.planCreated'));
          }}
        />
      ) : (
        <p>
          <Button onClick={() => setAdding(true)}>{t('runningCosts.admin.planAdd')}</Button>
        </p>
      )}
      {plans.isLoading ? <Loading /> : null}
      <ErrorAlert error={plans.error ?? deactivate.error} />
      {plans.data && items.length === 0 ? <EmptyState>{t('runningCosts.admin.planEmpty')}</EmptyState> : null}
      {items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <caption className="m-visually-hidden">{t('runningCosts.admin.planTitle')}</caption>
            <thead>
              <tr>
                <th scope="col">{t('runningCosts.admin.scope')}</th>
                <th scope="col">{t('runningCosts.admin.serviceKind')}</th>
                <th scope="col">{t('runningCosts.admin.interval')}</th>
                <th scope="col">{t('runningCosts.admin.cost')}</th>
                <th scope="col">{t('pricing.admin.referencePrices.sourceName')}</th>
                <th scope="col">
                  <span className="m-visually-hidden">{t('pricing.admin.referencePrices.deactivate')}</span>
                </th>
              </tr>
            </thead>
            <tbody>
              {items.map((item) => (
                <tr key={item.id}>
                  <td>{scopeText(item)}</td>
                  <td>{t('carServices.maintenanceKind.' + item.serviceKind)}</td>
                  <td>{intervalText(item)}</td>
                  <td>
                    {format.price(item.costMin, item.currency)} – {format.price(item.costMax, item.currency)}
                  </td>
                  <td>
                    {item.sourceName} ({format.date(item.sourceDate)})
                    {item.notes ? <div className="m-text-muted">{item.notes}</div> : null}
                  </td>
                  <td>
                    {item.active ? (
                      <Button
                        variant="secondary"
                        loading={deactivate.isPending && deactivate.variables === item.id}
                        onClick={() =>
                          deactivate.mutate(item.id, {
                            onSuccess: () => setNotice(t('runningCosts.admin.planDeactivated')),
                          })
                        }
                      >
                        {t('pricing.admin.referencePrices.deactivate')}
                      </Button>
                    ) : (
                      <Badge tone="neutral">{t('pricing.admin.referencePrices.activeNo')}</Badge>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
      {plans.data && items.length > 0 ? (
        <Pagination page={plans.data.page} size={plans.data.size} total={plans.data.total} onChange={setPage} />
      ) : null}
    </section>
  );
}

interface PlanValues {
  scope: 'MODEL' | 'SEGMENT';
  brand: string;
  model: string;
  vehicleSize: string;
  yearFrom: string;
  yearTo: string;
  serviceKind: MaintenanceKind;
  intervalKm: string;
  intervalMonths: string;
  costMin: string;
  costMax: string;
  currency: string;
  sourceName: string;
  sourceDate: string;
  notes: string;
}

const EMPTY_PLAN: PlanValues = {
  scope: 'MODEL',
  brand: '',
  model: '',
  vehicleSize: VEHICLE_SIZES[0],
  yearFrom: '',
  yearTo: '',
  serviceKind: MAINTENANCE_KINDS[0],
  intervalKm: '',
  intervalMonths: '',
  costMin: '',
  costMax: '',
  currency: appConfig.currency,
  sourceName: '',
  sourceDate: '',
  notes: '',
};

function valueOf(result: ParseResult | null): number | undefined {
  return result && result.ok ? result.value : undefined;
}

/** Arma el cuerpo de la línea, o dice qué falta. Se exporta para probar la validación sin montar el formulario. */
export function planRequestOf(values: PlanValues): { body: CreateMaintenancePlanRequest | null; problems: string[] } {
  const problems: string[] = [];
  const number = (text: string, decimals: boolean) => valueOf(parseAmount(text, { decimals }));
  const filled = (text: string) => text.trim() !== '';
  const model = values.scope === 'MODEL';
  if (model && (!filled(values.brand) || !filled(values.model))) problems.push('scope');
  const yearFrom = number(values.yearFrom, false);
  const yearTo = number(values.yearTo, false);
  const inYears = (year: number | undefined) => year !== undefined && year >= 1950 && year <= 2100;
  if (model && (filled(values.yearFrom) || filled(values.yearTo))) {
    if (!inYears(yearFrom) || !inYears(yearTo) || (yearTo as number) < (yearFrom as number)) problems.push('yearRange');
  }
  const intervalKm = number(values.intervalKm, false);
  const intervalMonths = number(values.intervalMonths, false);
  const kmOk = !filled(values.intervalKm) || (intervalKm !== undefined && intervalKm >= 500 && intervalKm <= 500000);
  const monthsOk =
    !filled(values.intervalMonths) || (intervalMonths !== undefined && intervalMonths >= 1 && intervalMonths <= 240);
  if ((!filled(values.intervalKm) && !filled(values.intervalMonths)) || !kmOk || !monthsOk) problems.push('interval');
  const costMin = number(values.costMin, true);
  const costMax = number(values.costMax, true);
  if (costMin === undefined || costMax === undefined || costMin <= 0 || costMax < costMin) problems.push('costRange');
  if (!filled(values.sourceName) || !DATE_PATTERN.test(values.sourceDate)) problems.push('source');
  if (problems.length > 0 || costMin === undefined || costMax === undefined) return { body: null, problems };
  return {
    problems,
    body: {
      brand: model ? values.brand.trim() : undefined,
      model: model ? values.model.trim() : undefined,
      vehicleSize: model ? undefined : values.vehicleSize,
      yearFrom: model && filled(values.yearFrom) ? yearFrom : undefined,
      yearTo: model && filled(values.yearTo) ? yearTo : undefined,
      serviceKind: values.serviceKind,
      intervalKm: filled(values.intervalKm) ? intervalKm : undefined,
      intervalMonths: filled(values.intervalMonths) ? intervalMonths : undefined,
      costMin,
      costMax,
      currency: values.currency,
      sourceName: values.sourceName.trim(),
      sourceDate: values.sourceDate,
      notes: values.notes.trim() || undefined,
    },
  };
}

function MaintenancePlanForm({ onDone }: { onDone: (created: boolean) => void }) {
  const { t } = useTranslation();
  const create = useCreateMaintenancePlan();
  const currencyOptions = useEnumOptions(CURRENCIES, 'currency');
  const [values, setValues] = useState<PlanValues>(EMPTY_PLAN);
  const [showErrors, setShowErrors] = useState(false);
  const set = (patch: Partial<PlanValues>) => setValues((current) => ({ ...current, ...patch }));
  const { body, problems } = planRequestOf(values);
  const shown = (problem: string, message: string) => (showErrors && problems.includes(problem) ? message : undefined);
  const missing = (value: string) => (showErrors && value.trim() === '' ? t('validation.required') : undefined);
  const model = values.scope === 'MODEL';

  return (
    <Card title={t('runningCosts.admin.planAdd')}>
      <form
        className="m-form"
        noValidate
        onSubmit={(event) => {
          event.preventDefault();
          setShowErrors(true);
          if (!body) return;
          create.mutate(body, { onSuccess: () => onDone(true) });
        }}
      >
        <SelectField
          label={t('runningCosts.admin.scope')}
          value={values.scope}
          options={[
            { value: 'MODEL', label: t('runningCosts.admin.scopeModel') },
            { value: 'SEGMENT', label: t('runningCosts.admin.scopeSegment') },
          ]}
          onChange={(event) => set({ scope: event.target.value as PlanValues['scope'] })}
        />
        {model ? (
          <>
            <TextField label={t('fields.brand')} required maxLength={80} value={values.brand} error={missing(values.brand)} onChange={(event) => set({ brand: event.target.value })} />
            <TextField label={t('fields.model')} required maxLength={80} value={values.model} error={missing(values.model)} onChange={(event) => set({ model: event.target.value })} />
            <TextField
              label={t('pricing.admin.runningCosts.yearFrom') + ' · ' + t('runningCosts.admin.yearsOptional')}
              inputMode="numeric"
              maxLength={4}
              value={values.yearFrom}
              onChange={(event) => set({ yearFrom: event.target.value })}
            />
            <TextField
              label={t('pricing.admin.runningCosts.yearTo') + ' · ' + t('runningCosts.admin.yearsOptional')}
              inputMode="numeric"
              maxLength={4}
              value={values.yearTo}
              error={shown('yearRange', t('runningCosts.admin.yearRange'))}
              onChange={(event) => set({ yearTo: event.target.value })}
            />
          </>
        ) : (
          <SelectField
            label={t('runningCosts.admin.vehicleSize')}
            value={values.vehicleSize}
            options={VEHICLE_SIZES.map((size) => ({ value: size, label: t('carServices.size.' + size) }))}
            onChange={(event) => set({ vehicleSize: event.target.value })}
          />
        )}
        <SelectField
          label={t('runningCosts.admin.serviceKind')}
          value={values.serviceKind}
          options={MAINTENANCE_KINDS.map((kind) => ({ value: kind, label: t('carServices.maintenanceKind.' + kind) }))}
          onChange={(event) => set({ serviceKind: event.target.value as MaintenanceKind })}
        />
        <TextField label={t('runningCosts.admin.intervalKm')} inputMode="numeric" value={values.intervalKm} onChange={(event) => set({ intervalKm: event.target.value })} />
        <TextField
          label={t('runningCosts.admin.intervalMonths')}
          inputMode="numeric"
          value={values.intervalMonths}
          error={shown('interval', t('runningCosts.admin.intervalRequired'))}
          onChange={(event) => set({ intervalMonths: event.target.value })}
        />
        <TextField label={t('runningCosts.admin.costMin')} required inputMode="decimal" value={values.costMin} error={missing(values.costMin)} onChange={(event) => set({ costMin: event.target.value })} />
        <TextField
          label={t('runningCosts.admin.costMax')}
          required
          inputMode="decimal"
          value={values.costMax}
          error={missing(values.costMax) ?? shown('costRange', t('runningCosts.admin.costRange'))}
          onChange={(event) => set({ costMax: event.target.value })}
        />
        <SelectField label={t('fields.currency')} options={currencyOptions} value={values.currency} onChange={(event) => set({ currency: event.target.value })} />
        <TextField label={t('pricing.admin.referencePrices.sourceName')} required maxLength={200} value={values.sourceName} error={missing(values.sourceName)} onChange={(event) => set({ sourceName: event.target.value })} />
        <TextField
          type="date"
          label={t('pricing.admin.referencePrices.sourceDate')}
          required
          value={values.sourceDate}
          error={showErrors && !DATE_PATTERN.test(values.sourceDate) ? t('validation.required') : undefined}
          onChange={(event) => set({ sourceDate: event.target.value })}
        />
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
