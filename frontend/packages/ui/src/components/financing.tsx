import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import {
  INSURANCE_MODES,
  LOAN_PRODUCT_KINDS,
  RATE_TYPES,
  REFERENCE_RATE_CODES,
  type BankAgreement,
  type InsuranceMode,
  type ReferenceRateCode,
  type CapacityResult,
  type CreditApplicationStatus,
  type CreditLead,
  type FinancingSettlement,
  type LeadStatus,
  type LoanProductKind,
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
  FORMALIZED: 'success',
  CANCELLED: 'neutral',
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
  kind: LoanProductKind;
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
  fixedRateYears: string;
  referenceRate: ReferenceRateCode | '';
  referenceMargin: string;
  transferIncluded: boolean;
  insurance: InsuranceMode | '';
  prepaymentPenaltyPct: string;
  prepaymentPenaltyYears: string;
  purchaseOptionPct: string;
  validUntil: string;
}

function text(value: number | null | undefined): string {
  return value === null || value === undefined ? '' : String(value);
}

function draftFrom(product: LoanProduct | null | undefined, currency: LoanCurrency): ProductDraft {
  return {
    name: product?.name ?? '',
    currency: product?.currency ?? currency,
    kind: product?.kind ?? 'LOAN',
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
    fixedRateYears: text(product?.fixedRateYears),
    referenceRate: product?.referenceRate ?? '',
    referenceMargin: text(product?.referenceMargin),
    transferIncluded: product?.transferIncluded ?? false,
    insurance: product?.insurance ?? '',
    prepaymentPenaltyPct: text(product?.prepaymentPenaltyPct),
    prepaymentPenaltyYears: text(product?.prepaymentPenaltyYears),
    purchaseOptionPct: text(product?.purchaseOptionPct),
    validUntil: product?.validUntil ?? '',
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
  | 'minEmploymentMonths'
  | 'fixedRateYears'
  | 'referenceMargin'
  | 'prepaymentPenaltyPct'
  | 'prepaymentPenaltyYears'
  | 'purchaseOptionPct';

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
  fixedRateYears: [1, 30, true, false],
  referenceMargin: [0, 30, false, false],
  prepaymentPenaltyPct: [0, 20, false, false],
  prepaymentPenaltyYears: [1, 30, true, false],
  purchaseOptionPct: [0, 50, false, false],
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
  // add-comparador-credito: despues del periodo fijo, la referencia y su margen; la multa por años pide un porcentaje.
  if (values.fixedRateYears !== null && (draft.rateType !== 'FIXED' || draft.referenceRate === '' || values.referenceMargin === null)) {
    invalid.add('fixedRateYears');
  }
  if (values.referenceMargin !== null && draft.referenceRate === '') invalid.add('referenceRate');
  if (draft.referenceRate !== '' && values.referenceMargin === null && values.fixedRateYears !== null) invalid.add('referenceMargin');
  if (values.prepaymentPenaltyYears !== null && !(values.prepaymentPenaltyPct !== null && values.prepaymentPenaltyPct > 0)) {
    invalid.add('prepaymentPenaltyYears');
  }
  const leasing = draft.kind === 'LEASING';
  if (invalid.size > 0) return { body: null, invalid };
  return {
    body: {
      name: draft.name.trim(),
      currency: draft.currency,
      kind: draft.kind,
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
      fixedRateYears: draft.rateType === 'FIXED' ? values.fixedRateYears : null,
      referenceRate: draft.referenceRate === '' ? null : draft.referenceRate,
      referenceMargin: values.referenceMargin,
      transferIncluded: draft.transferIncluded,
      insurance: draft.insurance === '' ? null : draft.insurance,
      prepaymentPenaltyPct: values.prepaymentPenaltyPct,
      prepaymentPenaltyYears: values.prepaymentPenaltyYears,
      purchaseOptionPct: leasing ? values.purchaseOptionPct : null,
      validUntil: draft.validUntil === '' ? null : draft.validUntil,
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
  const format = useFormat('CRC');
  const [draft, setDraft] = useState<ProductDraft>(() => draftFrom(product, defaultCurrency));
  const [invalid, setInvalid] = useState<Set<string>>(new Set());
  const rateTypeOptions = useEnumOptions(RATE_TYPES, 'credit.rateType');
  const currencyOptions = useEnumOptions(LOAN_CURRENCIES, 'currency');
  const kindOptions = useEnumOptions(LOAN_PRODUCT_KINDS, 'credit.productKind');
  const referenceOptions = [
    { value: '', label: t('creditCompare.product.noReference') },
    ...REFERENCE_RATE_CODES.map((code) => ({ value: code, label: t('creditCompare.reference.' + code) })),
  ];
  const insuranceOptions = [
    { value: '', label: t('creditCompare.product.insuranceUndeclared') },
    ...INSURANCE_MODES.map((mode) => ({ value: mode, label: t('creditCompare.product.insurance.' + mode) })),
  ];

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
        <SelectField
          label={t('credit.product.kind')}
          hint={t('credit.product.kindHint')}
          options={kindOptions}
          required
          value={draft.kind}
          onChange={(event) => set('kind', event.target.value as LoanProductKind)}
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
      <fieldset className="m-fieldset">
        <legend>{t('creditCompare.product.comparisonTitle')}</legend>
        <p className="m-field__hint">{t('creditCompare.product.comparisonHint')}</p>
        <div className="m-form-grid">
          {draft.rateType === 'FIXED'
            ? numeric('fixedRateYears', t('creditCompare.product.fixedRateYears'), t('creditCompare.product.fixedRateYearsHint'))
            : null}
          <SelectField
            label={t('creditCompare.product.referenceRate')}
            hint={t('creditCompare.product.referenceRateHint')}
            options={referenceOptions}
            error={fieldError('referenceRate')}
            value={draft.referenceRate}
            onChange={(event) => set('referenceRate', event.target.value as ReferenceRateCode | '')}
          />
          {numeric('referenceMargin', t('creditCompare.product.referenceMargin'))}
          <SelectField
            label={t('creditCompare.product.insuranceLabel')}
            options={insuranceOptions}
            value={draft.insurance}
            onChange={(event) => set('insurance', event.target.value as InsuranceMode | '')}
          />
          {numeric('prepaymentPenaltyPct', t('creditCompare.product.prepaymentPenaltyPct'), t('creditCompare.product.prepaymentPenaltyPctHint'))}
          {numeric('prepaymentPenaltyYears', t('creditCompare.product.prepaymentPenaltyYears'), t('creditCompare.product.prepaymentPenaltyYearsHint'))}
          {draft.kind === 'LEASING' ? numeric('purchaseOptionPct', t('creditCompare.product.purchaseOptionPct')) : null}
          <TextField
            label={t('creditCompare.product.validUntil')}
            hint={t('creditCompare.product.validUntilHint')}
            type="date"
            value={draft.validUntil}
            onChange={(event) => set('validUntil', event.target.value)}
          />
        </div>
        <CheckboxField
          label={t('creditCompare.product.transferIncluded')}
          checked={draft.transferIncluded}
          onChange={(event) => set('transferIncluded', event.target.checked)}
        />
        <p className="m-field__hint">{t('creditCompare.product.transferIncludedHint')}</p>
        {product?.conditionsUpdatedAt ? (
          <p className="m-field__hint">{t('creditCompare.product.conditionsUpdatedAt', { date: format.date(product.conditionsUpdatedAt) })}</p>
        ) : null}
      </fieldset>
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

// ---------- Solicitud calificada, convenio y liquidaciones (add-estudio-crediticio D9 a D13) ----------

const LEAD_TONE: Record<LeadStatus, Tone | 'neutral'> = {
  PENDING: 'warning',
  NOT_QUALIFIED: 'neutral',
  ACCEPTED: 'success',
  REJECTED: 'error',
};

export function LeadStatusBadge({ status }: { status: LeadStatus }) {
  const { t } = useTranslation();
  return <Badge tone={LEAD_TONE[status]}>{t('credit.lead.status.' + status)}</Badge>;
}

/** Codigo MOT, calificacion y motivos de una solicitud, igual para el banco y el backoffice. */
export function LeadSummary({ lead }: { lead: Pick<CreditLead, 'motCode' | 'qualified' | 'reasons' | 'leadStatus'> }) {
  const { t } = useTranslation();
  return (
    <div className="m-stack">
      <p>
        {lead.motCode ? <strong>{t('credit.lead.code', { code: lead.motCode })}</strong> : null}{' '}
        <LeadStatusBadge status={lead.leadStatus} />
      </p>
      {lead.reasons.length > 0 ? (
        <div>
          <p className="m-text-muted">{t('credit.lead.reasonsTitle')}</p>
          <ul>
            {lead.reasons.map((reason) => (
              <li key={reason}>{t('credit.lead.reason.' + reason)}</li>
            ))}
          </ul>
        </div>
      ) : null}
    </div>
  );
}

/** Resumen del convenio de remuneracion del banco. */
export function AgreementSummary({ agreement }: { agreement: BankAgreement }) {
  const { t } = useTranslation();
  const format = useFormat('USD');
  const number = (value: number | null) => format.number(value ?? 0);
  return (
    <div className="m-stack">
      <p>
        <strong>{t('credit.settlement.mode.' + agreement.mode)}</strong>{' '}
        <Badge tone={agreement.payableNow ? 'success' : 'warning'}>
          {agreement.payableNow ? t('credit.agreement.payable') : t('credit.agreement.notPayable')}
        </Badge>
      </p>
      <p>
        {agreement.mode === 'PER_REQUEST'
          ? t('credit.agreement.summaryPerRequest', { fee: number(agreement.requestFee) })
          : t('credit.agreement.summaryPerDisbursement', {
              pct: number(agreement.disbursementPct),
              leasing: number(agreement.leasingPct),
              min: number(agreement.minFee),
              max: number(agreement.maxFee),
            })}
      </p>
      <p className="m-text-muted">
        {t('credit.agreement.window', { days: agreement.attributionDays, prior: agreement.priorContactDays })}
      </p>
    </div>
  );
}

export interface SettlementTableProps {
  settlements: FinancingSettlement[];
  selectedId: string | null;
  onSelect: (settlement: FinancingSettlement) => void;
  /** Muestra la columna del banco (backoffice). */
  showBank?: boolean;
}

export function SettlementStatusBadge({ settlement }: { settlement: Pick<FinancingSettlement, 'status'> }) {
  const { t } = useTranslation();
  return (
    <Badge tone={settlement.status === 'RECONCILED' ? 'success' : 'info'}>
      {t('credit.settlement.status.' + settlement.status)}
    </Badge>
  );
}

/** Liquidaciones mensuales en USD. */
export function SettlementTable({ settlements, selectedId, onSelect, showBank = false }: SettlementTableProps) {
  const { t } = useTranslation();
  const format = useFormat('USD');
  if (settlements.length === 0) return <p className="m-empty">{t('credit.settlement.empty')}</p>;
  return (
    <div className="m-table-wrap">
      <table className="m-table">
        <thead>
          <tr>
            <th scope="col">{t('credit.settlement.period')}</th>
            {showBank ? <th scope="col">{t('credit.settlement.bank')}</th> : null}
            <th scope="col">{t('credit.settlement.lines')}</th>
            <th scope="col">{t('credit.settlement.total')}</th>
            <th scope="col">{t('credit.settlement.statusLabel')}</th>
            <th scope="col">{t('credit.settlement.sentAt')}</th>
            <th scope="col">
              <span className="m-visually-hidden">{t('credit.settlement.detail')}</span>
            </th>
          </tr>
        </thead>
        <tbody>
          {settlements.map((settlement) => (
            <tr key={settlement.id}>
              <td>{settlement.period}</td>
              {showBank ? <td>{settlement.bankName}</td> : null}
              <td>{format.number(settlement.lineCount)}</td>
              <td>{usd(settlement.totalAmount)}</td>
              <td>
                <SettlementStatusBadge settlement={settlement} />
              </td>
              <td>{settlement.sentAt ? format.date(settlement.sentAt) : t('credit.settlement.notSent')}</td>
              <td>
                <Button variant="secondary" onClick={() => onSelect(settlement)}>
                  {selectedId === settlement.id ? t('credit.settlement.hide') : t('credit.settlement.detail')}
                </Button>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

function usd(value: number | null | undefined): string {
  if (value === null || value === undefined) return '';
  return 'USD ' + new Intl.NumberFormat('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(value);
}

/** Detalle por solicitud: codigo MOT, fecha, modalidad y monto. */
export function SettlementLines({ settlement }: { settlement: FinancingSettlement }) {
  const { t } = useTranslation();
  const format = useFormat('USD');
  if (settlement.lines.length === 0) return <p className="m-empty">{t('credit.settlement.empty')}</p>;
  return (
    <div className="m-stack">
      <div className="m-table-wrap">
        <table className="m-table">
          <thead>
            <tr>
              <th scope="col">{t('credit.settlement.columns.code')}</th>
              <th scope="col">{t('credit.settlement.columns.date')}</th>
              <th scope="col">{t('credit.settlement.columns.mode')}</th>
              <th scope="col">{t('credit.settlement.columns.kind')}</th>
              <th scope="col">{t('credit.settlement.columns.vehicle')}</th>
              <th scope="col">{t('credit.settlement.columns.base')}</th>
              <th scope="col">{t('credit.settlement.columns.gross')}</th>
              <th scope="col">{t('credit.settlement.columns.advance')}</th>
              <th scope="col">{t('credit.settlement.columns.amount')}</th>
            </tr>
          </thead>
          <tbody>
            {settlement.lines.map((line) => (
              <tr key={line.id}>
                <td>{line.motCode}</td>
                <td>{format.date(line.accruedAt)}</td>
                <td>{t('credit.settlement.mode.' + line.mode)}</td>
                <td>{t('credit.settlement.kind.' + line.kind)}</td>
                <td>{line.vehicleTitle}</td>
                <td>
                  {usd(line.baseUsd)}
                  {line.baseCurrency === 'CRC' && line.baseAmount !== null ? (
                    <>
                      <br />
                      <span className="m-text-muted">{format.price(line.baseAmount, 'CRC')}</span>
                    </>
                  ) : null}
                </td>
                <td>{usd(line.grossAmount)}</td>
                <td>{line.advanceDeducted > 0 ? usd(line.advanceDeducted) : ''}</td>
                <td>
                  <strong>{usd(line.amount)}</strong>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <p className="m-text-muted">{t('credit.settlement.exchangeNote')}</p>
    </div>
  );
}
