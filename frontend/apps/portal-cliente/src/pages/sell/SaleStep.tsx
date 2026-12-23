import { useEffect, useMemo, useRef, useState } from 'react';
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
import {
  Alert,
  Button,
  Card,
  CheckboxField,
  ErrorAlert,
  Loading,
  SaveStatus,
  TextField,
  UnsavedChangesGuard,
  saveStateOf,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../../config';
import type { WizardProps } from './wizard';
import '../appointments/appointments.css';
import { todayInCostaRica } from '../appointments/appointmentUtils';
import { SellerHighEndCard } from '../highend/SellerHighEndCard';

/**
 * Paso «Venta y citas» (add-citas-y-compraventa, design D5, D9 y D11): casilla del traspaso con notario aliado y quien paga
 * los honorarios, horario semanal para mostrar el vehiculo en un punto seguro (una o varias franjas por dia, hora de
 * Costa Rica) y fechas bloqueadas. Se guarda al continuar, al salir por el indicador de pasos y, si la persona lo pide,
 * al salir de la pagina con cambios pendientes (UnsavedChangesGuard).
 *
 * Dos reglas para no perder datos del vendedor:
 * - Todas las franjas que devuelve el backend se muestran y se reenvian: el PUT reemplaza lo guardado, asi que omitir
 *   una franja la borraria.
 * - Si la disponibilidad no se pudo cargar, es DESCONOCIDA, no vacia: no se muestra ni se escribe hasta cargarla
 *   (hay reintento). El resto del formulario (traspaso) se guarda igual.
 */

/** Una franja del dia. El id solo sirve de clave estable en pantalla. */
export interface DaySlot {
  id: number;
  from: string;
  to: string;
}

export type DaySlots = Record<WeekDay, DaySlot[]>;

const DEFAULT_FROM = '09:00';
const DEFAULT_TO = '17:00';
const MAX_BLOCKED = 60;
/** El backend admite 28 franjas por semana (AvailabilityRules.MAX_WINDOWS): cuatro por dia. */
const MAX_SLOTS_PER_DAY = 4;
const EDITABLE_STATUSES = ['DRAFT', 'PENDING_REVIEW', 'PUBLISHED'];

let slotSequence = 0;
function newSlot(from: string, to: string): DaySlot {
  slotSequence += 1;
  return { id: slotSequence, from, to };
}

function emptySlots(): DaySlots {
  const slots = {} as DaySlots;
  for (const day of WEEK_DAYS) slots[day] = [];
  return slots;
}

/** Todas las franjas guardadas, por dia y ordenadas por hora de inicio. */
export function slotsFrom(windows: readonly WeeklyWindow[]): DaySlots {
  const slots = emptySlots();
  for (const item of windows) slots[item.day].push(newSlot(item.startsAt, item.endsAt));
  for (const day of WEEK_DAYS) slots[day].sort((a, b) => a.from.localeCompare(b.from));
  return slots;
}

export function windowsFrom(slots: DaySlots): WeeklyWindow[] {
  return WEEK_DAYS.flatMap((day) => slots[day].map((slot) => ({ day, startsAt: slot.from, endsAt: slot.to })));
}

export type DayProblem = 'RANGE' | 'OVERLAP';

/**
 * Problema de las franjas de un dia, o null: cada una debe terminar despues de empezar y no pueden traslaparse (una
 * puede empezar justo cuando termina otra). Es la misma regla del backend (AvailabilityRules.windowProblems).
 */
export function dayProblem(slots: readonly DaySlot[]): DayProblem | null {
  if (slots.some((slot) => !(slot.from !== '' && slot.from < slot.to))) return 'RANGE';
  const sorted = [...slots].sort((a, b) => a.from.localeCompare(b.from));
  for (let index = 1; index < sorted.length; index += 1) {
    if (sorted[index].from < sorted[index - 1].to) return 'OVERLAP';
  }
  return null;
}

function minutes(time: string): number {
  const [hours, mins] = time.split(':').map(Number);
  return hours * 60 + mins;
}

function clock(total: number): string {
  const capped = Math.min(total, 23 * 60 + 30);
  return String(Math.floor(capped / 60)).padStart(2, '0') + ':' + String(capped % 60).padStart(2, '0');
}

/** Franja propuesta al agregar otra: una hora despues de la ultima, dos horas de largo. */
function nextSlot(slots: readonly DaySlot[]): DaySlot {
  if (slots.length === 0) return newSlot(DEFAULT_FROM, DEFAULT_TO);
  const lastEnd = Math.max(...slots.map((slot) => (slot.to ? minutes(slot.to) : 0)));
  return newSlot(clock(lastEnd + 60), clock(lastEnd + 180));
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
      loadError={availability.data ? null : availability.error}
      reloading={availability.isFetching}
      onReload={() => void availability.refetch()}
      go={go}
      registerLeaveGuard={registerLeaveGuard}
    />
  );
}

function SaleForm({
  listing,
  availability,
  loadError,
  reloading,
  onReload,
  go,
  registerLeaveGuard,
}: {
  listing: ListingDetail;
  /** undefined = no se pudo cargar: la disponibilidad es desconocida y no se escribe. */
  availability: Availability | undefined;
  loadError: unknown;
  reloading: boolean;
  onReload: () => void;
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
  const [slots, setSlots] = useState<DaySlots>(() => slotsFrom(availability?.windows ?? []));
  const [blocked, setBlocked] = useState<string[]>(() => [...(availability?.blockedDates ?? [])].sort());
  const [newDate, setNewDate] = useState('');
  const [showErrors, setShowErrors] = useState(false);
  const [savedOnce, setSavedOnce] = useState(false);
  const today = todayInCostaRica();

  // La disponibilidad llega despues (reintento tras un fallo de carga): se adopta una sola vez, sin tocar lo que la
  // persona ya eligio en el resto del formulario.
  const availabilityKnown = availability !== undefined;
  const adopted = useRef(availabilityKnown);
  useEffect(() => {
    if (!availability || adopted.current) return;
    adopted.current = true;
    setSlots(slotsFrom(availability.windows));
    setBlocked([...availability.blockedDates].sort());
  }, [availability]);

  const payerMissing = include && payer === null;
  const problems = useMemo(() => {
    const found = {} as Record<WeekDay, DayProblem | null>;
    for (const day of WEEK_DAYS) found[day] = dayProblem(slots[day]);
    return found;
  }, [slots]);
  const scheduleValid = !availabilityKnown || WEEK_DAYS.every((day) => problems[day] === null);
  const valid = !payerMissing && scheduleValid;

  // Cambios pendientes: lo que hay en pantalla frente a lo ultimo que confirmo el servidor.
  const termsNow = JSON.stringify([include, include ? payer : null]);
  const termsSaved = JSON.stringify([
    listing.includesNotarialTransfer,
    listing.includesNotarialTransfer ? listing.transferCostPayer : null,
  ]);
  const scheduleNow = JSON.stringify([windowsFrom(slots), blocked]);
  const scheduleSaved = availability
    ? JSON.stringify([windowsFrom(slotsFrom(availability.windows)), [...availability.blockedDates].sort()])
    : null;
  // La comparacion vale cuando el formulario ya adopto la disponibilidad cargada (mismo render o el siguiente).
  const scheduleDirty = scheduleSaved !== null && adopted.current && scheduleNow !== scheduleSaved;
  const dirty = editable && (termsNow !== termsSaved || scheduleDirty);

  const persist = async (): Promise<boolean> => {
    if (!editable) return true;
    setShowErrors(true);
    if (!valid) return false;
    try {
      await saveTerms.mutateAsync({ includesNotarialTransfer: include, transferCostPayer: include ? payer : null });
      // Disponibilidad desconocida (no cargo): no se escribe; enviarla vacia borraria el horario del vendedor.
      if (availabilityKnown) {
        await saveAvailability.mutateAsync({ windows: windowsFrom(slots), blockedDates: blocked });
      }
      setSavedOnce(true);
      setShowErrors(false);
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

  const setDay = (day: WeekDay, update: (current: DaySlot[]) => DaySlot[]) => {
    setSlots((current) => ({ ...current, [day]: update(current[day]) }));
  };
  const setSlot = (day: WeekDay, id: number, patch: Partial<Pick<DaySlot, 'from' | 'to'>>) => {
    setDay(day, (current) => current.map((slot) => (slot.id === id ? { ...slot, ...patch } : slot)));
  };

  const addBlocked = () => {
    if (newDate === '' || newDate < today || blocked.includes(newDate) || blocked.length >= MAX_BLOCKED) return;
    setBlocked((current) => [...current, newDate].sort());
    setNewDate('');
  };

  const removeBlocked = (date: string) => {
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
      <UnsavedChangesGuard when={dirty} onSave={persist} />
      <ErrorAlert error={saveTerms.error} />
      <ErrorAlert error={saveAvailability.error} />
      {!editable ? (
        <Alert tone="info" title={t('sell.sale.notEditable', { status: t('listingStatus.' + listing.status) })} />
      ) : null}
      {savedOnce && !dirty && !busy ? (
        <Alert tone="success" title={availabilityKnown ? t('sell.sale.saved') : t('sell.sale.savedTermsOnly')} />
      ) : null}

      <Card>
        <fieldset className="m-fieldset">
          <legend>{t('sell.sale.transferLegend')}</legend>
          <CheckboxField
            label={t('sell.sale.includeTransfer')}
            checked={include}
            disabled={disabled}
            onChange={(event) => setInclude(event.target.checked)}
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
                    onChange={() => setPayer(option)}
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

      {!availabilityKnown ? (
        <Card>
          <fieldset className="m-fieldset">
            <legend>{t('sell.sale.availabilityLegend')}</legend>
            <Alert tone="warning" title={t('sell.sale.availabilityUnknownTitle')}>
              <p>{t('sell.sale.availabilityUnknownBody')}</p>
              <ErrorAlert error={loadError} />
              <Button type="button" variant="secondary" loading={reloading} disabled={reloading} onClick={onReload}>
                {t('sell.sale.availabilityRetry')}
              </Button>
            </Alert>
          </fieldset>
        </Card>
      ) : (
        <>
          <Card>
            <fieldset className="m-fieldset">
              <legend>{t('sell.sale.availabilityLegend')}</legend>
              <p className="m-field__hint">{t('sell.sale.availabilityHint')}</p>
              <div className="m-week">
                {WEEK_DAYS.map((day) => {
                  const daySlots = slots[day];
                  const enabled = daySlots.length > 0;
                  const problem = showErrors ? problems[day] : null;
                  const errorId = 'sale-day-' + day + '-error';
                  return (
                    <div
                      key={day}
                      role="group"
                      aria-label={t('sell.sale.dayGroup', { day: dayName(day) })}
                      aria-describedby={problem ? errorId : undefined}
                      className={enabled ? 'm-week__day m-week__day--on' : 'm-week__day'}
                    >
                      <CheckboxField
                        label={t('sell.sale.dayEnabled', { day: dayName(day) })}
                        checked={enabled}
                        disabled={disabled}
                        onChange={(event) => setDay(day, () => (event.target.checked ? [nextSlot([])] : []))}
                      />
                      {daySlots.map((slot, index) => (
                        <div
                          key={slot.id}
                          role="group"
                          aria-label={t('sell.sale.slotGroup', { number: index + 1, day: dayName(day) })}
                          className="m-week__times"
                        >
                          <TextField
                            type="time"
                            step={1800}
                            label={t('sell.sale.from')}
                            value={slot.from}
                            disabled={disabled}
                            aria-invalid={problem ? true : undefined}
                            onChange={(event) => setSlot(day, slot.id, { from: event.target.value })}
                          />
                          <TextField
                            type="time"
                            step={1800}
                            label={t('sell.sale.to')}
                            value={slot.to}
                            disabled={disabled}
                            aria-invalid={problem ? true : undefined}
                            onChange={(event) => setSlot(day, slot.id, { to: event.target.value })}
                          />
                          {daySlots.length > 1 ? (
                            <Button
                              type="button"
                              variant="link"
                              className="m-week__remove"
                              disabled={disabled}
                              aria-label={t('sell.sale.removeSlotAria', { number: index + 1, day: dayName(day) })}
                              onClick={() => setDay(day, (current) => current.filter((item) => item.id !== slot.id))}
                            >
                              {t('sell.sale.removeSlot')}
                            </Button>
                          ) : null}
                        </div>
                      ))}
                      {problem ? (
                        <p id={errorId} className="m-field__error" role="alert">
                          {t(problem === 'OVERLAP' ? 'sell.sale.overlap' : 'sell.sale.rangeInvalid', { day: dayName(day) })}
                        </p>
                      ) : null}
                      {enabled && daySlots.length < MAX_SLOTS_PER_DAY ? (
                        <Button
                          type="button"
                          variant="link"
                          disabled={disabled}
                          aria-label={t('sell.sale.addSlotAria', { day: dayName(day) })}
                          onClick={() => setDay(day, (current) => [...current, nextSlot(current)])}
                        >
                          {t('sell.sale.addSlot')}
                        </Button>
                      ) : null}
                    </div>
                  );
                })}
              </div>
              {WEEK_DAYS.every((day) => slots[day].length === 0) ? (
                <Alert tone="warning" title={t('sell.sale.noDays')} />
              ) : null}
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
        </>
      )}

      {/* add-gama-alta-coleccion: paso opcional de gama alta y colección (componente propio). */}
      <SellerHighEndCard listingId={listing.id} modelYear={listing.modelYear} />

      <SaveStatus state={saveStateOf({ dirty, saving: busy, saved: savedOnce })} />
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
