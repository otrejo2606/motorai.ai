import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  PROVINCES,
  WEEK_DAYS,
  useAdminSafePoints,
  useSaveSafePoint,
  type Province,
  type SafePoint,
  type WeekDay,
} from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  Card,
  CheckboxField,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  SelectField,
  TextField,
  useEnumOptions,
  useFormat,
  useRoles,
} from '@motoria/ui';
import { ADMIN_ROLES, appConfig, oidcSettings } from '../config';
import './appointments.css';

/**
 * Catalogo de puntos seguros (add-citas-y-compraventa, design D2 y D4): nombre, provincia, canton, direccion, horario y
 * activo; sin coordenadas. BACKOFFICE lo consulta; solo ADMIN crea y edita (el backend lo exige igual).
 */

interface HoursRow {
  open: boolean;
  from: string;
  to: string;
}

interface FormValues {
  name: string;
  province: Province | '';
  canton: string;
  address: string;
  hours: Record<WeekDay, HoursRow>;
  active: boolean;
}

function formFrom(point: SafePoint | null): FormValues {
  const hours = {} as Record<WeekDay, HoursRow>;
  for (const day of WEEK_DAYS) {
    hours[day] = { open: false, from: '08:00', to: '17:00' };
  }
  for (const item of point?.openingHours ?? []) {
    if (!hours[item.day].open) {
      hours[item.day] = { open: true, from: item.startsAt, to: item.endsAt };
    }
  }
  return {
    name: point?.name ?? '',
    province: point?.province ?? '',
    canton: point?.canton ?? '',
    address: point?.address ?? '',
    hours,
    active: point?.active ?? true,
  };
}

export function SafePointsPage() {
  const { t } = useTranslation();
  const roles = useRoles(oidcSettings.rolesClaim);
  const isAdmin = ADMIN_ROLES.some((role) => roles.includes(role));
  const format = useFormat(appConfig.currency);
  const points = useAdminSafePoints();
  const [editing, setEditing] = useState<SafePoint | null | undefined>(undefined);
  const items = points.data ?? [];

  return (
    <>
      <PageTitle subtitle={t('safePoints.intro')}>{t('safePoints.title')}</PageTitle>
      {!isAdmin ? <Alert tone="info" title={t('safePoints.readOnly')} /> : null}
      {isAdmin && editing === undefined ? (
        <p>
          <Button onClick={() => setEditing(null)}>{t('safePoints.add')}</Button>
        </p>
      ) : null}
      {isAdmin && editing !== undefined ? (
        <SafePointForm key={editing?.id ?? 'new'} point={editing} onDone={() => setEditing(undefined)} />
      ) : null}
      {points.isLoading ? <Loading /> : null}
      <ErrorAlert error={points.error} />
      {points.data && items.length === 0 ? <EmptyState>{t('safePoints.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <caption className="m-visually-hidden">{t('safePoints.title')}</caption>
            <thead>
              <tr>
                <th scope="col">{t('safePoints.name')}</th>
                <th scope="col">{t('safePoints.province')}</th>
                <th scope="col">{t('safePoints.address')}</th>
                <th scope="col">{t('safePoints.hoursLegend')}</th>
                <th scope="col">{t('backoffice.columns.status')}</th>
                {isAdmin ? <th scope="col">{t('backoffice.columns.actions')}</th> : null}
              </tr>
            </thead>
            <tbody>
              {items.map((point) => (
                <tr key={point.id}>
                  <td>{point.name}</td>
                  <td>
                    {t('province.' + point.province)}, {point.canton}
                  </td>
                  <td>{point.address}</td>
                  <td>
                    {point.openingHours.length === 0
                      ? t('safePoints.noHours')
                      : point.openingHours
                          .map((item) =>
                            t('appointments.window', {
                              day: t('appointments.weekday.' + item.day),
                              from: format.hhmm(item.startsAt),
                              to: format.hhmm(item.endsAt),
                            }),
                          )
                          .join('; ')}
                  </td>
                  <td>
                    <Badge tone={point.active ? 'success' : 'neutral'}>
                      {point.active ? t('safePoints.activeBadge') : t('safePoints.inactiveBadge')}
                    </Badge>
                  </td>
                  {isAdmin ? (
                    <td>
                      <Button variant="secondary" onClick={() => setEditing(point)}>
                        {t('safePoints.edit')}
                      </Button>
                    </td>
                  ) : null}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
    </>
  );
}

function SafePointForm({ point, onDone }: { point: SafePoint | null; onDone: () => void }) {
  const { t } = useTranslation();
  const save = useSaveSafePoint();
  const provinceOptions = useEnumOptions(PROVINCES, 'province');
  const [values, setValues] = useState<FormValues>(() => formFrom(point));
  const [showErrors, setShowErrors] = useState(false);

  const missing = (value: string) => (showErrors && value.trim() === '' ? t('validation.required') : undefined);
  const badDays = WEEK_DAYS.filter((day) => values.hours[day].open && !(values.hours[day].from < values.hours[day].to));
  const valid =
    values.name.trim() !== '' &&
    values.province !== '' &&
    values.canton.trim() !== '' &&
    values.address.trim() !== '' &&
    badDays.length === 0;

  const setHours = (day: WeekDay, patch: Partial<HoursRow>) =>
    setValues((current) => ({ ...current, hours: { ...current.hours, [day]: { ...current.hours[day], ...patch } } }));

  return (
    <Card title={point ? t('safePoints.formTitleEdit', { name: point.name }) : t('safePoints.formTitleNew')}>
      <form
        className="m-form"
        noValidate
        onSubmit={(event) => {
          event.preventDefault();
          setShowErrors(true);
          if (!valid || values.province === '') return;
          save.mutate(
            {
              id: point?.id,
              body: {
                name: values.name.trim(),
                province: values.province,
                canton: values.canton.trim(),
                address: values.address.trim(),
                openingHours: WEEK_DAYS.filter((day) => values.hours[day].open).map((day) => ({
                  day,
                  startsAt: values.hours[day].from,
                  endsAt: values.hours[day].to,
                })),
                active: values.active,
              },
            },
            { onSuccess: onDone },
          );
        }}
      >
        <TextField
          label={t('safePoints.name')}
          required
          maxLength={120}
          value={values.name}
          error={missing(values.name)}
          onChange={(event) => setValues((current) => ({ ...current, name: event.target.value }))}
        />
        <SelectField
          label={t('safePoints.province')}
          required
          options={provinceOptions}
          placeholder={t('common.select')}
          value={values.province}
          error={showErrors && values.province === '' ? t('validation.required') : undefined}
          onChange={(event) => setValues((current) => ({ ...current, province: event.target.value as Province | '' }))}
        />
        <TextField
          label={t('safePoints.canton')}
          required
          maxLength={80}
          value={values.canton}
          error={missing(values.canton)}
          onChange={(event) => setValues((current) => ({ ...current, canton: event.target.value }))}
        />
        <TextField
          label={t('safePoints.address')}
          required
          maxLength={500}
          value={values.address}
          error={missing(values.address)}
          onChange={(event) => setValues((current) => ({ ...current, address: event.target.value }))}
        />
        <fieldset className="m-fieldset">
          <legend>{t('safePoints.hoursLegend')}</legend>
          <div className="m-bo-week">
            {WEEK_DAYS.map((day) => {
              const row = values.hours[day];
              const dayName = t('appointments.weekday.' + day);
              return (
                <div key={day} className="m-bo-week__day">
                  <CheckboxField
                    label={t('safePoints.dayOpen', { day: dayName })}
                    checked={row.open}
                    onChange={(event) => setHours(day, { open: event.target.checked })}
                  />
                  {row.open ? (
                    <div className="m-bo-week__times">
                      <TextField
                        type="time"
                        step={1800}
                        label={t('safePoints.from')}
                        value={row.from}
                        onChange={(event) => setHours(day, { from: event.target.value })}
                      />
                      <TextField
                        type="time"
                        step={1800}
                        label={t('safePoints.to')}
                        value={row.to}
                        error={
                          showErrors && badDays.includes(day) ? t('errors.APPOINTMENT_WINDOW_RANGE_INVALID') : undefined
                        }
                        onChange={(event) => setHours(day, { to: event.target.value })}
                      />
                    </div>
                  ) : null}
                </div>
              );
            })}
          </div>
        </fieldset>
        <CheckboxField
          label={t('safePoints.active')}
          checked={values.active}
          onChange={(event) => setValues((current) => ({ ...current, active: event.target.checked }))}
        />
        <ErrorAlert error={save.error} />
        <div className="m-actions">
          <Button type="submit" loading={save.isPending}>
            {t('safePoints.save')}
          </Button>
          <Button type="button" variant="secondary" onClick={onDone}>
            {t('safePoints.cancel')}
          </Button>
        </div>
      </form>
    </Card>
  );
}
