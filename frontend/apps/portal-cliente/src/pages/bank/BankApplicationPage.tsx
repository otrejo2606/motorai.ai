import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  CREDIT_IDENTITY_RANK,
  parseAmount,
  useBankCreditApplication,
  useDecideCreditApplication,
  type BankCreditApplication,
  type CreditDecision,
  type CreditDecisionRequest,
} from '@motoria/api';
import {
  Alert,
  Button,
  CapacityBadge,
  Card,
  CreditStatusBadge,
  ErrorAlert,
  Loading,
  PageTitle,
  TextAreaField,
  TextField,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../../config';
import '../credit/credit.css';

function DecisionForm({
  detail,
  decide,
}: {
  detail: BankCreditApplication;
  decide: ReturnType<typeof useDecideCreditApplication>;
}) {
  const { t } = useTranslation();
  const application = detail.application;
  const [rate, setRate] = useState(application.offeredRate !== null ? String(application.offeredRate) : '');
  const [term, setTerm] = useState(application.offeredTermMonths !== null ? String(application.offeredTermMonths) : '');
  const [amount, setAmount] = useState(application.offeredAmount !== null ? String(application.offeredAmount) : '');
  const [note, setNote] = useState(application.bankNote ?? '');

  const send = (decision: CreditDecision) => {
    const body: CreditDecisionRequest = { decision };
    if (note.trim() !== '') body.note = note.trim();
    if (decision === 'PREAPPROVED') {
      const offeredRate = rate.trim() === '' ? null : Number(rate.replace(',', '.'));
      const offeredTerm = term.trim() === '' ? null : Number(term);
      const offeredAmount = amount.trim() === '' ? null : parseAmount(amount);
      if (offeredRate !== null && Number.isFinite(offeredRate)) body.offeredRate = offeredRate;
      if (offeredTerm !== null && Number.isInteger(offeredTerm)) body.offeredTermMonths = offeredTerm;
      if (offeredAmount !== null) body.offeredAmount = offeredAmount;
    }
    decide.mutate({ id: application.id, body });
  };

  return (
    <form className="m-form" noValidate onSubmit={(event) => event.preventDefault()}>
      <p>{t('credit.bank.decisionIntro')}</p>
      <div className="m-form-grid">
        <TextField
          label={t('credit.bank.offeredRate')}
          hint={t('credit.bank.offerHint')}
          type="number"
          inputMode="decimal"
          min={0}
          max={60}
          step="any"
          value={rate}
          onChange={(event) => setRate(event.target.value)}
        />
        <TextField
          label={t('credit.bank.offeredTermMonths')}
          hint={t('credit.bank.offerHint')}
          type="number"
          inputMode="numeric"
          min={1}
          max={120}
          step={1}
          value={term}
          onChange={(event) => setTerm(event.target.value)}
        />
        <TextField
          label={t('credit.bank.offeredAmount') + ' (' + application.currency + ')'}
          hint={t('credit.bank.offerHint')}
          inputMode="decimal"
          autoComplete="off"
          value={amount}
          onChange={(event) => setAmount(event.target.value)}
        />
      </div>
      <TextAreaField
        label={t('credit.bank.note')}
        hint={t('credit.bank.noteHint')}
        maxLength={1000}
        rows={3}
        value={note}
        onChange={(event) => setNote(event.target.value)}
      />
      <ErrorAlert error={decide.error} />
      <div className="m-actions">
        <Button
          loading={decide.isPending && decide.variables?.body.decision === 'PREAPPROVED'}
          disabled={decide.isPending}
          onClick={() => send('PREAPPROVED')}
        >
          {t('credit.bank.preapprove')}
        </Button>
        <Button
          variant="danger"
          loading={decide.isPending && decide.variables?.body.decision === 'DECLINED'}
          disabled={decide.isPending}
          onClick={() => send('DECLINED')}
        >
          {t('credit.bank.decline')}
        </Button>
        {application.status !== 'IN_REVIEW' ? (
          <Button
            variant="secondary"
            loading={decide.isPending && decide.variables?.body.decision === 'IN_REVIEW'}
            disabled={decide.isPending}
            onClick={() => send('IN_REVIEW')}
          >
            {t('credit.bank.keepInReview')}
          </Button>
        ) : null}
      </div>
    </form>
  );
}

/** Detalle de una solicitud para el banco: datos del credito, presupuesto declarado, contacto y decision. */
export function BankApplicationPage() {
  const { id } = useParams();
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const query = useBankCreditApplication(id);
  const decide = useDecideCreditApplication();

  const back = (
    <p>
      <Link to="/bank">{t('credit.bank.back')}</Link>
    </p>
  );
  if (query.isLoading) return <Loading />;
  if (query.error || !query.data) {
    return (
      <>
        {back}
        <ErrorAlert error={query.error} />
      </>
    );
  }

  const detail = query.data;
  const application = detail.application;
  const price = (value: number | null) => format.price(value, application.currency);
  const vehicle = [application.vehicleTitle, application.vehicleYear].filter(Boolean).join(' ');
  const open = application.status !== 'DECLINED' && application.status !== 'WITHDRAWN';

  return (
    <>
      {back}
      <PageTitle subtitle={application.productName}>{vehicle}</PageTitle>
      <p className="m-credit-meta">
        <CreditStatusBadge status={application.status} /> <CapacityBadge result={application.capacity} />
      </p>
      <Alert tone="info">
        <p>{t('credit.notCic')}</p>
      </Alert>
      <div className="m-grid">
        <Card title={t('credit.bank.requestTitle')}>
          <dl className="m-dl">
            <div className="m-dl__row">
              <dt>{t('credit.bank.vehiclePrice')}</dt>
              <dd>{price(application.vehiclePrice)}</dd>
            </div>
            <div className="m-dl__row">
              <dt>{t('credit.option.downPayment')}</dt>
              <dd>{price(application.downPayment)}</dd>
            </div>
            <div className="m-dl__row">
              <dt>{t('credit.option.loanAmount')}</dt>
              <dd>{price(application.loanAmount)}</dd>
            </div>
            <div className="m-dl__row">
              <dt>{t('credit.option.term')}</dt>
              <dd>{t('credit.months', { count: application.termMonths })}</dd>
            </div>
            <div className="m-dl__row">
              <dt>{t('credit.applications.rate')}</dt>
              <dd>{format.rate(application.annualRate)}</dd>
            </div>
            <div className="m-dl__row">
              <dt>{t('credit.applications.monthlyPayment')}</dt>
              <dd>
                <strong>{price(application.monthlyPayment)}</strong>
              </dd>
            </div>
            <div className="m-dl__row">
              <dt>{t('credit.bank.product')}</dt>
              <dd>{application.productName}</dd>
            </div>
            <div className="m-dl__row">
              <dt>{t('credit.applications.sentAt')}</dt>
              <dd>{format.dateTime(application.sentAt)}</dd>
            </div>
            {application.decidedAt ? (
              <div className="m-dl__row">
                <dt>{t('credit.applications.decidedAt')}</dt>
                <dd>{format.dateTime(application.decidedAt)}</dd>
              </div>
            ) : null}
          </dl>
        </Card>

        <Card title={t('credit.bank.budgetTitle')}>
          <dl className="m-dl">
            <div className="m-dl__row">
              <dt>{t('credit.bank.monthlyIncome')}</dt>
              <dd>{price(detail.monthlyIncome)}</dd>
            </div>
            <div className="m-dl__row">
              <dt>{t('credit.bank.monthlyExpenses')}</dt>
              <dd>{price(detail.monthlyExpenses)}</dd>
            </div>
            <div className="m-dl__row">
              <dt>{t('credit.bank.monthlyDebtPayments')}</dt>
              <dd>{price(detail.monthlyDebtPayments)}</dd>
            </div>
            <div className="m-dl__row">
              <dt>{t('credit.bank.employmentType')}</dt>
              <dd>{t('credit.employmentType.' + detail.employmentType)}</dd>
            </div>
            <div className="m-dl__row">
              <dt>{t('credit.bank.employmentMonths')}</dt>
              <dd>{t('credit.months', { count: detail.employmentMonths })}</dd>
            </div>
            <div className="m-dl__row">
              <dt>{t('credit.bank.identityVerified')}</dt>
              <dd>{detail.identityRank >= CREDIT_IDENTITY_RANK ? t('common.yes') : t('common.no')}</dd>
            </div>
            {application.debtRatioPct !== null ? (
              <div className="m-dl__row">
                <dt>{t('credit.bank.debtRatio')}</dt>
                <dd>{format.rate(application.debtRatioPct)}</dd>
              </div>
            ) : null}
            {detail.freeAfterPct !== null ? (
              <div className="m-dl__row">
                <dt>{t('credit.bank.freeAfter')}</dt>
                <dd>{format.rate(detail.freeAfterPct)}</dd>
              </div>
            ) : null}
          </dl>
          <p className="m-text-muted">{t('credit.bank.budgetNote')}</p>
        </Card>

        <Card title={t('credit.bank.contactTitle')}>
          {detail.buyer ? (
            <dl className="m-dl">
              {detail.buyer.fullName ? (
                <div className="m-dl__row">
                  <dt>{t('fields.fullName')}</dt>
                  <dd>{detail.buyer.fullName}</dd>
                </div>
              ) : null}
              {detail.buyer.email ? (
                <div className="m-dl__row">
                  <dt>{t('fields.email')}</dt>
                  <dd>
                    <a href={'mailto:' + detail.buyer.email}>{detail.buyer.email}</a>
                  </dd>
                </div>
              ) : null}
              {detail.buyer.phone ? (
                <div className="m-dl__row">
                  <dt>{t('fields.phone')}</dt>
                  <dd>
                    <a href={'tel:' + detail.buyer.phone}>{detail.buyer.phone}</a>
                  </dd>
                </div>
              ) : null}
            </dl>
          ) : (
            <p className="m-empty">{t('credit.bank.noContact')}</p>
          )}
        </Card>
      </div>

      <Card title={t('credit.bank.decisionTitle')}>
        {decide.isSuccess ? <Alert tone="success" title={t('credit.bank.decided')} /> : null}
        {open ? (
          <DecisionForm key={application.id} detail={detail} decide={decide} />
        ) : (
          <>
            <p>{t('credit.bank.closed')}</p>
            {application.bankNote ? <p className="m-pre">{application.bankNote}</p> : null}
          </>
        )}
      </Card>
    </>
  );
}
