import { vehicleLabel } from '../bank/decisionForm';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  canWithdrawCredit,
  useMyCreditApplications,
  useWithdrawCreditApplication,
  type CreditApplication,
} from '@motoria/api';
import {
  Alert,
  Button,
  CapacityBadge,
  Card,
  CreditStatusBadge,
  Dialog,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../../config';
import './credit.css';

function WithdrawDialog({ application, onClose }: { application: CreditApplication | null; onClose: () => void }) {
  const { t } = useTranslation();
  const withdraw = useWithdrawCreditApplication();
  return (
    <Dialog
      open={application !== null}
      title={t('credit.applications.withdrawTitle')}
      onClose={onClose}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            {t('common.cancel')}
          </Button>
          <Button
            variant="danger"
            loading={withdraw.isPending}
            onClick={() => application && withdraw.mutate(application.id, { onSuccess: onClose })}
          >
            {t('credit.applications.withdrawConfirm')}
          </Button>
        </>
      }
    >
      <p>{t('credit.applications.withdrawBody')}</p>
      <ErrorAlert error={withdraw.error} />
    </Dialog>
  );
}

function ApplicationCard({ application, onWithdraw }: { application: CreditApplication; onWithdraw: () => void }) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const price = (value: number | null) => format.price(value, application.currency);
  // El título ya suele traer el año («Mitsubishi Outlander 2016»): no se repite.
  const vehicle = vehicleLabel(application.vehicleTitle, application.vehicleYear);
  const hasOffer =
    application.offeredAmount !== null || application.offeredRate !== null || application.offeredTermMonths !== null;
  return (
    <li>
      <Card
        title={application.bankName + ' · ' + application.productName}
        actions={
          canWithdrawCredit(application.status) ? (
            <Button variant="secondary" aria-haspopup="dialog" onClick={onWithdraw}>
              {t('credit.applications.withdraw')}
            </Button>
          ) : undefined
        }
      >
        <p className="m-credit-meta">
          <CreditStatusBadge status={application.status} /> <CapacityBadge result={application.capacity} />
        </p>
        <dl className="m-dl">
          <div className="m-dl__row">
            <dt>{t('credit.applications.vehicle')}</dt>
            <dd>
              <Link to={'/listings/' + encodeURIComponent(application.listingId)}>{vehicle}</Link>
            </dd>
          </div>
          <div className="m-dl__row">
            <dt>{t('credit.applications.price')}</dt>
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
        {application.status === 'PREAPPROVED' ? (
          <Alert tone="success" title={t('credit.applications.offerTitle')}>
            {hasOffer ? (
              <ul>
                {application.offeredAmount !== null ? (
                  <li>{t('credit.applications.offeredAmount', { amount: price(application.offeredAmount) })}</li>
                ) : null}
                {application.offeredRate !== null ? (
                  <li>{t('credit.applications.offeredRate', { rate: format.rate(application.offeredRate) })}</li>
                ) : null}
                {application.offeredTermMonths !== null ? (
                  <li>{t('credit.applications.offeredTerm', { count: application.offeredTermMonths })}</li>
                ) : null}
              </ul>
            ) : null}
            <p>{t('credit.applications.offerNote')}</p>
          </Alert>
        ) : null}
        {application.status === 'FORMALIZED' ? (
          <Alert tone="success" title={t('credit.applications.formalizedTitle')}>
            <ul>
              {application.formalizedOn ? (
                <li>{t('credit.applications.formalizedOn', { date: format.date(application.formalizedOn) })}</li>
              ) : null}
              {application.disbursedAmount !== null ? (
                <li>{t('credit.applications.disbursedAmount', { amount: price(application.disbursedAmount) })}</li>
              ) : null}
              {application.includesInsurance ? <li>{t('credit.applications.includesInsurance')}</li> : null}
            </ul>
          </Alert>
        ) : null}
        {application.status === 'CANCELLED' ? <p className="m-text-muted">{t('credit.applications.cancelledNote')}</p> : null}
        {application.bankNote ? (
          <div className="m-credit-note">
            <p className="m-credit-note__label">{t('credit.applications.bankNote')}</p>
            <p className="m-pre">{application.bankNote}</p>
          </div>
        ) : null}
      </Card>
    </li>
  );
}

/** Mis solicitudes de credito (add-estudio-crediticio): estado, respuesta del banco, formalizacion y retiro. */
export function MyCreditApplicationsPage() {
  const { t } = useTranslation();
  const applications = useMyCreditApplications();
  const [withdrawing, setWithdrawing] = useState<CreditApplication | null>(null);
  const items = applications.data ?? [];

  return (
    <>
      <PageTitle subtitle={t('credit.applications.subtitle')}>{t('credit.applications.title')}</PageTitle>
      <p>
        <Link to="/credit/profile">{t('credit.applications.goProfile')}</Link>
      </p>
      <p className="m-text-muted">{t('credit.notCic')}</p>
      {applications.isLoading ? <Loading /> : null}
      <ErrorAlert error={applications.error} />
      {applications.data && items.length === 0 ? (
        <>
          <EmptyState>{t('credit.applications.empty')}</EmptyState>
          <p>
            <Link className="m-btn m-btn--primary" to="/search">
              {t('credit.applications.goSearch')}
            </Link>
          </p>
        </>
      ) : null}
      {items.length > 0 ? (
        <ul className="m-credit-list">
          {items.map((application) => (
            <ApplicationCard key={application.id} application={application} onWithdraw={() => setWithdrawing(application)} />
          ))}
        </ul>
      ) : null}
      {withdrawing ? (
        <WithdrawDialog key={withdrawing.id} application={withdrawing} onClose={() => setWithdrawing(null)} />
      ) : null}
    </>
  );
}
