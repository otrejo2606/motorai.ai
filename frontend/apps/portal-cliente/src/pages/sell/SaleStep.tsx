import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  TRANSFER_COST_PAYERS,
  WEEK_DAYS,
  useAvailability,
  useListing,
  useSaveAvailability,
  useSaveTransferTerms,
  type Availability,
  type ListingDetail,
  type TransferCostPayer,
  type WeekDay,
  type WeeklyWindow,
} from '@motoria/api';
import { Alert, Button, Card, CheckboxField, ErrorAlert, Loading, TextField, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import type { WizardProps } from './wizard';
import '../appointments/appointments.css';
import { todayInCostaRica } from '../appointments/appointmentUtils';
import { SellerHighEndCard } from '../highend/SellerHighEndCard';

/**
 * Paso «Venta y citas» (add-citas-y-compraventa, design D5, D9 y D11): casilla del traspaso con notario aliado y quien paga
 * los honorarios, horario semanal para mostrar el vehiculo en un punto seguro (un rango por dia, hora de Costa Rica) y
 * fechas bloqueadas. Se guarda al continuar y al salir por el indicador de pasos.
 */

interface DayRow {
  enabled: boolean;
  from: string;
  to: string;
}

type DayRows = Record<WeekDay, DayRow>;

const DEFAULT_FROM = '09:00';
const DEFAULT_TO = '17:00';
const MAX_BLOCKED = 60;
const EDITABLE_STATUSES = ['DRAFT', 'PENDING_REVIEW', 'PUBLISHED'];

function emptyRows(): DayRows {
  const rows = {} as DayRows;
  for (const day of WEEK_DAYS) {
    rows[day] = { enabled: false, from: DEFAULT_FROM, to: DEFAULT_TO };
  }
  return rows;
}

function rowsFrom(availability: Availability | undefined): DayRows {
  const rows = emptyRows();
  for (const item of availability?.windows ?? []) {
    // Un rango por dia en este paso: si el backend guardo varios, se muestra el primero.
    if (!rows[item.day].enabled) {
      rows[item.day] = { enabled: true, from: item.startsAt, to: item.endsAt };
    }
  }
  return rows;
}

function windowsFrom(rows: DayRows): WeeklyWindow[] {
  return WEEK_DAYS.filter((day) => rows[day].enabled).map((day) => ({
    day,
    startsAt: rows[day].from,
    endsAt: rows[day].to,
  }));
}

export function SaleStep({ listingId, go, registerLeaveGuard }: WizardProps) {
  const id = listingId ?? '';
  const listing = useListing(id);
  const availability = useAvailability(id);
  if (listing.isLoading || availability.isLoading) return <Loading />;
  if (!listing.data) return <ErrorAlert error={listing.error} />;
  return (
    <SaleForm
      listing={listing.data}
      availability={availability.data}
      loadError={availability.error}
      go={go}
      registerLeaveGuard={registerLeaveGuard}
    />
  );
}

function SaleForm({
  listing,
  availability,
  loadError,
  go,
  registerLeaveGuard,
}: {
  listing: ListingDetail;
  availability: Availability | undefined;
  loadError: unknown;
  go: WizardProps['go'];
  registerLeaveGuard: WizardProps['registerLeaveGuard'];
}) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const saveTerms = useSaveTransferTerms(listing.id);
  const saveAvailability = useSaveAvailability(listing.id);
  const editable = EDITABLE_STATUSES.includes(listing.status);
  const [include, setInclude] = useState(listing.includesNotarialTransfer);
  const [payer, setPayer] = useState<TransferCostPayer | null>(listing.transferCostPayer);
  const [rows, setRows] = useState<DayRows>(() => rowsFrom(availability));
  const [blocked, setBlocked] = useState<string[]>(() => [...(availability?.blockedDates ?? [])].sort());
  const [newDate, setNewDate] = useState('');
  const [showErrors, setShowErrors] = useState(false);
  const [saved, setSaved] = useState(false);
  const today = todayInCostaRica();

  const payerMissing = include && payer === null;
  const badDays = WEEK_DAYS.filter((day) => rows[day].enabled && !(rows[day].from < rows[day].to));
  const valid = !payerMissing && badDays.length === 0;

  const persist = async (): Promise<boolean> => {
    if (!editable) return true;
    setShowErrors(true);
    if (!valid) return false;
    try {
      await saveTerms.mutateAsync({ includesNotarialTransfer: include, transferCostPayer: include ? payer : null });
      await saveAvailability.mutateAsync({ windows: windowsFrom(rows), blockedDates: blocked });
      setSaved(true);
      return true;
    } catch {
      return false;
    }
  };

  // La guarda del indicador de pasos siempre usa el ultimo estado del formulario.
  const persistRef = useRef(persist);
  persistRef.current = persist;
  useEffect(() => {
    if (!registerLeaveGuard) return undefined;
    registerLeaveGuard(() => persistRef.current());
    return () => registerLeaveGuard(null);
  }, [registerLeaveGuard]);

  const setRow = (day: WeekDay, patch: Partial<DayRow>) => {
    setSaved(false);
    setRows((current) => ({ ...current, [day]: { ...current[day], ...patch } }));
  };

  const addBlocked = () => {
    if (newDate === '' || newDate < today || blocked.includes(newDate) || blocked.length >= MAX_BLOCKED) return;
    setSaved(false);
    setBlocked((current) => [...current, newDate].sort());
    setNewDate('');
  };

  const removeBlocked = (date: string) => {
    setSaved(false);
    setBlocked((current) => current.filter((item) => item !== date));
  };

  const busy = saveTerms.isPending || saveAvailability.isPending;
  const disabled = !editable || busy;
  const dayName = (day: WeekDay) => t('appointments.weekday.' + day);

  return (
    <form
      className="m-form m-sale"
      noValidate
      onSubmit={(event) => {
        event.preventDefault();
        void persist().then((ok) => {
          if (ok) go('lookup');
        });
      }}
    >
      <header>
        <h2 className="m-card__title">{t('sell.sale.title')}</h2>
        <p>{t('sell.sale.intro')}</p>
      </header>
      <ErrorAlert error={loadError} />
      <ErrorAlert error={saveTerms.error} />
      <ErrorAlert error={saveAvailability.error} />
      {!editable ? (
        <Alert tone="info" title={t('sell.sale.notEditable', { status: t('listingStatus.' + listing.status) })} />
      ) : null}
      {saved ? <Alert tone="success" title={t('sell.sale.saved')} /> : null}

      <Card>
        <fieldset className="m-fieldset">
          <legend>{t('sell.sale.transferLegend')}</legend>
          <CheckboxField
            label={t('sell.sale.includeTransfer')}
            checked={include}
            disabled={disabled}
            onChange={(event) => {
              setSaved(false);
              setInclude(event.target.checked);
            }}
          />
          <p className="m-field__hint">{t('sell.sale.includeHint')}</p>
          {include ? (
            <fieldset
              className="m-fieldset m-appt-radios"
              aria-describedby={payerMissing && showErrors ? 'sale-payer-error' : undefined}
            >
              <legend>{t('sell.sale.payerLegend')}</legend>
              {TRANSFER_COST_PAYERS.map((option) => (
                <label key={option} className="m-appt-radio">
                  <input
                    type="radio"
                    name="transferCostPayer"
                    value={option}
                    checked={payer === option}
                    disabled={disabled}
                    onChange={() => {
                      setSaved(false);
                      setPayer(option);
                    }}
                  />
                  <span>{t('transfers.payer.' + option)}</span>
                </label>
              ))}
              {payerMissing && showErrors ? (
                <p id="sale-payer-error" className="m-field__error" role="alert">
                  {t('errors.LISTING_TRANSFER_PAYER_REQUIRED')}
                </p>
              ) : null}
            </fieldset>
          ) : null}
        </fieldset>
      </Card>

      <Card>
        <fieldset className="m-fieldset">
          <legend>{t('sell.sale.availabilityLegend')}</legend>
          <p className="m-field__hint">{t('sell.sale.availabilityHint')}</p>
          <div className="m-week">
            {WEEK_DAYS.map((day) => {
              const row = rows[day];
              const bad = showErrors && badDays.includes(day);
              return (
                <div key={day} className={row.enabled ? 'm-week__day m-week__day--on' : 'm-week__day'}>
                  <CheckboxField
                    label={t('sell.sale.dayEnabled', { day: dayName(day) })}
                    checked={row.enabled}
                    disabled={disabled}
                    onChange={(event) => setRow(day, { enabled: event.target.checked })}
                  />
                  {row.enabled ? (
                    <div className="m-week__times">
                      <TextField
                        type="time"
                        step={1800}
                        label={t('sell.sale.from')}
                        value={row.from}
                        disabled={disabled}
                        onChange={(event) => setRow(day, { from: event.target.value })}
                      />
                      <TextField
                        type="time"
                        step={1800}
                        label={t('sell.sale.to')}
                        value={row.to}
                        disabled={disabled}
                        error={bad ? t('sell.sale.rangeInvalid', { day: dayName(day) }) : undefined}
                        onChange={(event) => setRow(day, { to: event.target.value })}
                      />
                    </div>
                  ) : null}
                </div>
              );
            })}
          </div>
          {WEEK_DAYS.every((day) => !rows[day].enabled) ? <Alert tone="warning" title={t('sell.sale.noDays')} /> : null}
        </fieldset>
      </Card>

      <Card>
        <fieldset className="m-fieldset">
          <legend>{t('sell.sale.blockedLegend')}</legend>
          <p className="m-field__hint">{t('sell.sale.blockedHint')}</p>
          <div className="m-blocked__add">
            <TextField
              type="date"
              label={t('sell.sale.blockedDate')}
              min={today}
              value={newDate}
              disabled={disabled || blocked.length >= MAX_BLOCKED}
              onChange={(event) => setNewDate(event.target.value)}
            />
            <Button
              type="button"
              variant="secondary"
              disabled={disabled || newDate === '' || newDate < today}
              onClick={addBlocked}
            >
              {t('sell.sale.addBlocked')}
            </Button>
          </div>
          <p aria-live="polite">
            {blocked.length === 0 ? t('sell.sale.noBlocked') : t('sell.sale.blockedCount', { count: blocked.length })}
          </p>
          {blocked.length > 0 ? (
            <ul className="m-blocked__list">
              {blocked.map((date) => (
                <li key={date}>
                  <span>{format.date(date)}</span>
                  <Button
                    type="button"
                    variant="link"
                    disabled={disabled}
                    aria-label={t('sell.sale.removeBlocked', { date: format.date(date) })}
                    onClick={() => removeBlocked(date)}
                  >
                    ×
                  </Button>
                </li>
              ))}
            </ul>
          ) : null}
        </fieldset>
      </Card>

      {/* add-gama-alta-coleccion: paso opcional de gama alta y colección (componente propio). */}
      <SellerHighEndCard listingId={listing.id} modelYear={listing.modelYear} />

      <div className="m-actions">
        <Button type="submit" loading={busy} disabled={busy}>
          {editable ? t('sell.sale.saveAndContinue') : t('common.continue')}
        </Button>
        <Button
          type="button"
          variant="secondary"
          disabled={busy}
          onClick={() =>
            void persist().then((ok) => {
              if (ok) go('equipment');
            })
          }
        >
          {t('common.back')}
        </Button>
      </div>
    </form>
  );
}
