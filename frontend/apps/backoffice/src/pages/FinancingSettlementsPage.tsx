import { useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  previousPeriod,
  saveBlob,
  settlementCsvFilename,
  useAdminBanks,
  useAdminSettlement,
  useAdminSettlements,
  useGenerateSettlements,
  useReconcileSettlement,
  useSettlementCsv,
  type FinancingSettlement,
} from '@motoria/api';
import {
  Alert,
  Button,
  Card,
  ComboboxField,
  ErrorAlert,
  Loading,
  PageTitle,
  SettlementLines,
  SettlementStatusBadge,
  SettlementTable,
  TextAreaField,
  TextField,
  useFormat,
} from '@motoria/ui';

const PERIOD = /^\d{4}-(0[1-9]|1[0-2])$/;

/** Conciliar el pago del banco es una decision de dinero: solo ADMIN (el backend responde 403 al BACKOFFICE). */
function SettlementDetail({ id, isAdmin }: { id: string; isAdmin: boolean }) {
  const { t } = useTranslation();
  const format = useFormat('USD');
  const detail = useAdminSettlement(id);
  const csv = useSettlementCsv('admin');
  const reconcile = useReconcileSettlement();
  const [note, setNote] = useState('');
  const settlement = detail.data;

  const download = (value: FinancingSettlement) =>
    csv.mutate(value.id, { onSuccess: (blob) => saveBlob(blob, settlementCsvFilename(value)) });

  return (
    <Card
      title={settlement ? (settlement.bankName ?? '') + ' · ' + settlement.period : t('credit.settlement.title')}
      actions={
        settlement ? (
          <Button variant="secondary" loading={csv.isPending} onClick={() => download(settlement)}>
            {t('credit.settlement.csv')}
          </Button>
        ) : null
      }
    >
      {detail.isLoading ? <Loading /> : null}
      <ErrorAlert error={detail.error ?? csv.error} />
      {settlement ? (
        <>
          <p>
            <SettlementStatusBadge settlement={settlement} />{' '}
            <span className="m-text-muted">
              {t('credit.settlement.generatedAt')}: {format.dateTime(settlement.generatedAt)} ·{' '}
              {settlement.sentAt
                ? t('credit.settlement.sentAt') + ': ' + format.dateTime(settlement.sentAt)
                : t('credit.settlement.notSent')}
            </span>
          </p>
          {settlement.reconciledAt ? (
            <p>
              {t('credit.settlement.reconciledAt', {
                date: format.date(settlement.reconciledAt),
                by: settlement.reconciledBy ?? '',
              })}
            </p>
          ) : null}
          {settlement.reconcileNote ? <p className="m-pre">{settlement.reconcileNote}</p> : null}
          <SettlementLines settlement={settlement} />
          {settlement.status === 'ISSUED' && isAdmin ? (
            <form
              className="m-form"
              noValidate
              onSubmit={(event) => {
                event.preventDefault();
                reconcile.mutate({ id: settlement.id, note: note.trim() || undefined });
              }}
            >
              <TextAreaField
                label={t('credit.settlement.reconcileNote')}
                maxLength={1000}
                rows={2}
                value={note}
                onChange={(event) => setNote(event.target.value)}
              />
              <ErrorAlert error={reconcile.error} />
              <div className="m-actions">
                <Button type="submit" loading={reconcile.isPending}>
                  {t('credit.settlement.reconcile')}
                </Button>
              </div>
            </form>
          ) : null}
          {reconcile.isSuccess ? <Alert tone="success" title={t('credit.settlement.reconciled')} /> : null}
        </>
      ) : null}
    </Card>
  );
}

function GenerateForm() {
  const { t } = useTranslation();
  const generate = useGenerateSettlements();
  const [period, setPeriod] = useState(previousPeriod());
  const valid = PERIOD.test(period);
  return (
    <Card title={t('credit.settlement.generate')}>
      <p className="m-text-muted">{t('credit.settlement.generateHint')}</p>
      <form
        className="m-form"
        noValidate
        onSubmit={(event) => {
          event.preventDefault();
          if (valid) generate.mutate(period);
        }}
      >
        <TextField
          label={t('credit.settlement.generatePeriod')}
          inputMode="numeric"
          maxLength={7}
          error={period !== '' && !valid ? t('errors.SETTLEMENT_PERIOD_INVALID') : undefined}
          value={period}
          onChange={(event) => setPeriod(event.target.value.trim())}
        />
        <ErrorAlert error={generate.error} />
        {generate.isSuccess ? (
          <Alert tone="success" title={t('credit.settlement.generated', { count: generate.data.length })} />
        ) : null}
        <div className="m-actions">
          <Button type="submit" variant="secondary" loading={generate.isPending} disabled={!valid}>
            {t('credit.settlement.generate')}
          </Button>
        </div>
      </form>
    </Card>
  );
}

/**
 * Liquidaciones mensuales de financiamiento (add-estudio-crediticio D13): por banco, con detalle por solicitud,
 * exportacion CSV y conciliacion. OmniaBrain recibe cada liquidacion como settlement.ready y emite la factura.
 */
export function FinancingSettlementsPage({ isAdmin }: { isAdmin: boolean }) {
  const { t } = useTranslation();
  const [searchParams, setSearchParams] = useSearchParams();
  const requestedPeriod = searchParams.get('period') ?? '';
  const period = PERIOD.test(requestedPeriod) ? requestedPeriod : '';
  const bankId = searchParams.get('bank') ?? '';
  const [periodText, setPeriodText] = useState(period);
  const [selected, setSelected] = useState<string | null>(null);
  const banks = useAdminBanks();
  const settlements = useAdminSettlements(period, bankId);
  const bankOptions = (banks.data ?? []).map((bank) => ({ value: bank.id, label: bank.name }));

  const apply = (nextPeriod: string, nextBank: string) => {
    const params: Record<string, string> = {};
    if (PERIOD.test(nextPeriod)) params.period = nextPeriod;
    if (nextBank) params.bank = nextBank;
    setSearchParams(params);
    setSelected(null);
  };

  return (
    <>
      <PageTitle subtitle={t('credit.settlement.intro')}>{t('backoffice.nav.financingSettlements')}</PageTitle>
      <form
        className="m-form m-form-grid"
        noValidate
        onSubmit={(event) => {
          event.preventDefault();
          apply(periodText, bankId);
        }}
      >
        <TextField
          label={t('credit.settlement.filterPeriod')}
          inputMode="numeric"
          maxLength={7}
          value={periodText}
          onChange={(event) => setPeriodText(event.target.value.trim())}
          onBlur={() => apply(periodText, bankId)}
        />
        <ComboboxField
          label={t('credit.settlement.bank')}
          placeholder={t('credit.settlement.allBanks')}
          options={bankOptions}
          value={bankId}
          onChange={(event) => apply(periodText, event.target.value)}
        />
      </form>
      {settlements.isLoading ? <Loading /> : null}
      <ErrorAlert error={settlements.error} />
      {settlements.data ? (
        <SettlementTable
          settlements={settlements.data}
          selectedId={selected}
          showBank
          onSelect={(settlement) => setSelected(selected === settlement.id ? null : settlement.id)}
        />
      ) : null}
      {selected ? <SettlementDetail key={selected} id={selected} isAdmin={isAdmin} /> : null}
      {isAdmin ? <GenerateForm /> : null}
    </>
  );
}
