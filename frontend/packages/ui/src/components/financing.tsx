import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import {
  RATE_TYPES,
  type CapacityResult,
  type CreditApplicationStatus,
  type LoanCurrency,
  type LoanProduct,
  type LoanProductRequest,
  type RateType,
} from '@motoria/api';
import { useFormat } from '../format';
import { useEnumOptions } from '../helpers';
import { Badge, ErrorAlert, type Tone } from './feedback';
import { Button, CheckboxField, SelectField, TextAreaField, TextField } from './forms';

// Piezas compartidas del estudio crediticio (add-estudio-crediticio) entre el portal del banco y el backoffice.

const CAPACITY_TONE: Record<CapacityResult, Tone> = {
  FITS: 'success',
  TIGHT: 'warning',
  EXCEEDS: 'error',
};

const STATUS_TONE: Record<CreditApplicationStatus, Tone | 'neutral'> = {
  SENT: 'info',
  IN_REVIEW: 'warning',
  PREAPPROVED: 'success',
  DECLINED: 'error',
  WITHDRAWN: 'neutral',
};

/** «Le alcanza» (verde), «Le alcanza justo» (ambar) o «Supera su capacidad» (rojo). */
export function CapacityBadge({ result }: { result: CapacityResult | null | undefined }) {
  const { t } = useTranslation();
  if (!result) return null;
  return <Badge tone={CAPACITY_TONE[result]}>{t('credit.capacity.' + result)}</Badge>;
}

export function CreditStatusBadge({ status }: { status: CreditApplicationStatus }) {
  const { t } = useTranslation();
  return <Badge tone={STATUS_TONE[status]}>{t('credit.status.' + status)}</Badge>;
}

const LOAN_CURRENCIES: readonly LoanCurrency[] = ['CRC', 'USD'];

interface ProductDraft {
  name: string;
  currency: LoanCurrency;
  annualRate: string;
  rateType: RateType;
  minDownPaymentPct: string;
  minTermMonths: string;
  maxTermMonths: string;
  maxDebtRatioPct: string;
  originationFeePct: string;
  minAmount: string;
  maxAmount: string;
  maxVehicleAgeYears: string;
  minEmploymentMonths: string;
  active: boolean;
  notes: string;
}

function text(value: number | null | undefined): string {
  return value === null || value === undefined ? '' : String(value);
}

function draftFrom(product: LoanProduct | null | undefined, currency: LoanCurrency): ProductDraft {
  return {
    name: product?.name ?? '',
    currency: product?.currency ?? currency,
    annualRate: text(product?.annualRate),
    rateType: product?.rateType ?? 'FIXED',
    minDownPaymentPct: text(product?.minDownPaymentPct ?? 20),
    minTermMonths: text(product?.minTermMonths ?? 12),
    maxTermMonths: text(product?.maxTermMonths ?? 96),
    maxDebtRatioPct: text(product?.maxDebtRatioPct ?? 40),
    originationFeePct: text(product?.originationFeePct ?? 0),
    minAmount: text(product?.minAmount),
    maxAmount: text(product?.maxAmount),
    maxVehicleAgeYears: text(product?.maxVehicleAgeYears),
    minEmploymentMonths: text(product?.minEmploymentMonths),
    active: product?.active ?? true,
    notes: product?.notes ?? '',
  };
}

type NumericField =
  | 'annualRate'
  | 'minDownPaymentPct'
  | 'minTermMonths'
  | 'maxTermMonths'
  | 'maxDebtRatioPct'
  | 'originationFeePct'
  | 'minAmount'
  | 'maxAmount'
  | 'maxVehicleAgeYears'
  | 'minEmploymentMonths';

/** Limites del backend (ProductRequest): [min, max, entero, obligatorio]. */
const LIMITS: Record<NumericField, [number, number, boolean, boolean]> = {
  annualRate: [0, 60, false, true],
  minDownPaymentPct: [0, 99.99, false, true],
  minTermMonths: [1, 120, true, true],
  maxTermMonths: [1, 120, true, true],
  maxDebtRatioPct: [1, 100, false, true],
  originationFeePct: [0, 10, false, false],
  minAmount: [0, 999_999_999_999, false, false],
  maxAmount: [0, 999_999_999_999, false, false],
  maxVehicleAgeYears: [0, 40, true, false],
  minEmploymentMonths: [0, 240, true, false],
};

function parseNumber(value: string): number | null {
  const trimmed = value.trim().replace(',', '.');
  if (trimmed === '') return null;
  const parsed = Number(trimmed);
  return Number.isFinite(parsed) ? parsed : Number.NaN;
}

/** Valida el borrador; devuelve la solicitud o los campos con error. */
function toRequest(draft: ProductDraft): { body: LoanProductRequest | null; invalid: Set<string> } {
  const invalid = new Set<string>();
  if (draft.name.trim() === '') invalid.add('name');
  const values = {} as Record<NumericField, number | null>;
  for (const field of Object.keys(LIMITS) as NumericField[]) {
    const [min, max, integer, required] = LIMITS[field];
    const value = parseNumber(draft[field]);
    if (value === null) {
      if (required) invalid.add(field);
      values[field] = null;
    } else if (Number.isNaN(value) || value < min || value > max || (integer && !Number.isInteger(value))) {
      invalid.add(field);
      values[field] = null;
    } else {
      values[field] = value;
    }
  }
  if (values.minTermMonths !== null && values.maxTermMonths !== null && values.maxTermMonths < values.minTermMonths) {
    invalid.add('termRange');
  }
  if (values.minAmount !== null && values.maxAmount !== null && values.maxAmount < values.minAmount) {
    invalid.add('maxAmount');
  }
  if (invalid.size > 0) return { body: null, invalid };
  return {
    body: {
      name: draft.name.trim(),
      currency: draft.currency,
      annualRate: values.annualRate ?? 0,
      rateType: draft.rateType,
      minDownPaymentPct: values.minDownPaymentPct ?? 0,
      minTermMonths: values.minTermMonths ?? 1,
      maxTermMonths: values.maxTermMonths ?? 1,
      maxDebtRatioPct: values.maxDebtRatioPct ?? 1,
      originationFeePct: values.originationFeePct ?? 0,
      minAmount: values.minAmount,
      maxAmount: values.maxAmount,
      maxVehicleAgeYears: values.maxVehicleAgeYears,
      minEmploymentMonths: values.minEmploymentMonths,
      active: draft.active,
      notes: draft.notes.trim() === '' ? null : draft.notes.trim(),
    },
    invalid,
  };
}

export interface LoanProductFormProps {
  /** Condicion a editar; sin ella, el formulario crea una nueva. */
  product?: LoanProduct | null;
  defaultCurrency?: LoanCurrency;
  saving: boolean;
  error: unknown;
  onSubmit: (body: LoanProductRequest) => void;
  onCancel: () => void;
}

/** Formulario de una condicion de credito (ProductRequest), igual en el portal del banco y en el backoffice. */
export function LoanProductForm({ product, defaultCurrency = 'CRC', saving, error, onSubmit, onCancel }: LoanProductFormProps) {
  const { t } = useTranslation();
  const [draft, setDraft] = useState<ProductDraft>(() => draftFrom(product, defaultCurrency));
  const [invalid, setInvalid] = useState<Set<string>>(new Set());
  const rateTypeOptions = useEnumOptions(RATE_TYPES, 'credit.rateType');
  const currencyOptions = useEnumOptions(LOAN_CURRENCIES, 'currency');

  const set = <K extends keyof ProductDraft>(key: K, value: ProductDraft[K]) =>
    setDraft((previous) => ({ ...previous, [key]: value }));
  const fieldError = (key: string) => (invalid.has(key) ? t('credit.product.invalid') : undefined);
  const numeric = (key: NumericField, label: string, hint?: string) => {
    const [min, max, integer, required] = LIMITS[key];
    return (
      <TextField
        label={label}
        type="number"
        inputMode={integer ? 'numeric' : 'decimal'}
        min={min}
        max={max}
        step={integer ? 1 : 'any'}
        required={required}
        hint={hint ?? (required ? undefined : t('credit.product.optional'))}
        error={fieldError(key)}
        value={draft[key]}
        onChange={(event) => set(key, event.target.value)}
      />
    );
  };

  const submit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const result = toRequest(draft);
    setInvalid(result.invalid);
    if (result.body) onSubmit(result.body);
  };

  return (
    <form className="m-form" noValidate onSubmit={submit}>
      <div className="m-form-grid">
        <TextField
          label={t('credit.product.name')}
          hint={t('credit.product.nameHint')}
          required
          maxLength={120}
          error={fieldError('name')}
          value={draft.name}
          onChange={(event) => set('name', event.target.value)}
        />
        <SelectField
          label={t('credit.product.currency')}
          options={currencyOptions}
          required
          value={draft.currency}
          onChange={(event) => set('currency', event.target.value as LoanCurrency)}
        />
        {numeric('annualRate', t('credit.product.annualRate'))}
        <SelectField
          label={t('credit.product.rateType')}
          options={rateTypeOptions}
          required
          value={draft.rateType}
          onChange={(event) => set('rateType', event.target.value as RateType)}
        />
        {numeric('minDownPaymentPct', t('credit.product.minDownPaymentPct'))}
        {numeric('maxDebtRatioPct', t('credit.product.maxDebtRatioPct'), t('credit.product.maxDebtRatioPctHint'))}
        {numeric('minTermMonths', t('credit.product.minTermMonths'))}
        <TextField
          label={t('credit.product.maxTermMonths')}
          type="number"
          inputMode="numeric"
          min={1}
          max={120}
          step={1}
          required
          error={invalid.has('termRange') ? t('credit.product.termRangeInvalid') : fieldError('maxTermMonths')}
          value={draft.maxTermMonths}
          onChange={(event) => set('maxTermMonths', event.target.value)}
        />
        {numeric('originationFeePct', t('credit.product.originationFeePct'))}
        {numeric('minAmount', t('credit.product.minAmount'))}
        {numeric('maxAmount', t('credit.product.maxAmount'))}
        {numeric('maxVehicleAgeYears', t('credit.product.maxVehicleAgeYears'))}
        {numeric('minEmploymentMonths', t('credit.product.minEmploymentMonths'))}
      </div>
      <TextAreaField
        label={t('credit.product.notes')}
        hint={t('credit.product.optional')}
        maxLength={500}
        rows={3}
        value={draft.notes}
        onChange={(event) => set('notes', event.target.value)}
      />
      <CheckboxField
        label={t('credit.product.active')}
        checked={draft.active}
        onChange={(event) => set('active', event.target.checked)}
      />
      <ErrorAlert error={error} />
      <div className="m-actions">
        <Button type="submit" loading={saving}>
          {t('credit.product.save')}
        </Button>
        <Button variant="secondary" onClick={onCancel}>
          {t('common.cancel')}
        </Button>
      </div>
    </form>
  );
}

export interface LoanProductTableProps {
  products: LoanProduct[];
  /** Sin onEdit la tabla es de solo lectura. */
  onEdit?: (product: LoanProduct) => void;
}

/** Condiciones de credito de un banco. */
export function LoanProductTable({ products, onEdit }: LoanProductTableProps) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  if (products.length === 0) return <p className="m-empty">{t('credit.product.empty')}</p>;
  return (
    <div className="m-table-wrap">
      <table className="m-table">
        <thead>
          <tr>
            <th scope="col">{t('credit.product.columns.name')}</th>
            <th scope="col">{t('credit.product.columns.rate')}</th>
            <th scope="col">{t('credit.product.columns.downPayment')}</th>
            <th scope="col">{t('credit.product.columns.term')}</th>
            <th scope="col">{t('credit.product.columns.debtRatio')}</th>
            <th scope="col">{t('credit.product.columns.fee')}</th>
            <th scope="col">{t('credit.product.columns.status')}</th>
            {onEdit ? <th scope="col">{t('credit.product.columns.actions')}</th> : null}
          </tr>
        </thead>
        <tbody>
          {products.map((product) => (
            <tr key={product.id}>
              <td>
                <strong>{product.name}</strong>
                <br />
                <span className="m-text-muted">{t('currency.' + product.currency)}</span>
              </td>
              <td>
                {format.rate(product.annualRate)}
                <br />
                <span className="m-text-muted">{t('credit.rateType.' + product.rateType)}</span>
              </td>
              <td>{format.rate(product.minDownPaymentPct)}</td>
              <td>{t('credit.product.termRange', { min: product.minTermMonths, max: product.maxTermMonths })}</td>
              <td>{format.rate(product.maxDebtRatioPct)}</td>
              <td>{format.rate(product.originationFeePct)}</td>
              <td>
                <Badge tone={product.active ? 'success' : 'neutral'}>
                  {product.active ? t('credit.product.activeBadge') : t('credit.product.inactiveBadge')}
                </Badge>
              </td>
              {onEdit ? (
                <td>
                  <Button
                    variant="secondary"
                    aria-label={t('credit.product.editLabel', { name: product.name })}
                    onClick={() => onEdit(product)}
                  >
                    {t('credit.product.edit')}
                  </Button>
                </td>
              ) : null}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
