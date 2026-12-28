import { useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  CREDIT_APPLICATION_STATUSES,
  saveBlob,
  settlementCsvFilename,
  useBankCreditApplications,
  useMyBank,
  useMyBankAgreement,
  useMyBankSettlement,
  useMyBankSettlements,
  useSaveBankProduct,
  useSettlementCsv,
  type FinancingSettlement,
  type CreditApplicationStatus,
  type LoanProduct,
} from '@motoria/api';
import {
  Alert,
  Button,
  CapacityBadge,
  Card,
  AgreementSummary,
  CreditStatusBadge,
  EmptyState,
  ErrorAlert,
  LeadStatusBadge,
  LoanProductForm,
  LoanProductTable,
  Loading,
  PageTitle,
  Pagination,
  SelectField,
  SettlementLines,
  SettlementTable,
  useEnumOptions,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../../config';
import { vehicleLabel } from './decisionForm';
import '../credit/credit.css';

type Tab = 'applications' | 'products' | 'settlements';

function pageFrom(params: URLSearchParams): number {
  const value = Number(params.get('page') ?? '0');
  return Number.isInteger(value) && value > 0 ? value : 0;
}

function ApplicationsTab() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const [searchParams, setSearchParams] = useSearchParams();
  const requested = searchParams.get('status') ?? '';
  const status = (CREDIT_APPLICATION_STATUSES as readonly string[]).includes(requested)
    ? (requested as CreditApplicationStatus)
    : '';
  const page = pageFrom(searchParams);
  const applications = useBankCreditApplications(status, page);
  const statusOptions = useEnumOptions(CREDIT_APPLICATION_STATUSES, 'credit.status');
  const items = applications.data?.items ?? [];

  return (
    <>
      <SelectField
        label={t('credit.bank.status')}
        placeholder={t('credit.bank.all')}
        options={statusOptions}
        value={status}
        onChange={(event) => setSearchParams(event.target.value ? { status: event.target.value } : {})}
      />
      {applications.isLoading ? <Loading /> : null}
      <ErrorAlert error={applications.error} />
      {applications.data && items.length === 0 ? <EmptyState>{t('credit.bank.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <thead>
              <tr>
                <th scope="col">{t('credit.bank.codeColumn')}</th>
                <th scope="col">{t('credit.bank.columns.vehicle')}</th>
                <th scope="col">{t('credit.bank.columns.amount')}</th>
                <th scope="col">{t('credit.bank.columns.term')}</th>
                <th scope="col">{t('credit.bank.columns.payment')}</th>
                <th scope="col">{t('credit.bank.columns.capacity')}</th>
                <th scope="col">{t('credit.bank.columns.status')}</th>
                <th scope="col">{t('credit.bank.leadColumn')}</th>
                <th scope="col">{t('credit.bank.columns.sentAt')}</th>
                <th scope="col">
                  <span className="m-visually-hidden">{t('credit.bank.open')}</span>
                </th>
              </tr>
            </thead>
            <tbody>
              {items.map((application) => {
                const vehicle = vehicleLabel(application.vehicleTitle, application.vehicleYear);
                return (
                  <tr key={application.id}>
                    <td>{application.lead?.motCode ?? ''}</td>
                    <td>{vehicle}</td>
                    <td>{format.price(application.loanAmount, application.currency)}</td>
                    <td>{t('credit.months', { count: application.termMonths })}</td>
                    <td>{format.price(application.monthlyPayment, application.currency)}</td>
                    <td>
                      <CapacityBadge result={application.capacity} />
                    </td>
                    <td>
                      <CreditStatusBadge status={application.status} />
                    </td>
                    <td>{application.lead ? <LeadStatusBadge status={application.lead.leadStatus} /> : null}</td>
                    <td>{format.dateTime(application.sentAt)}</td>
                    <td>
                      <Link
                        className="m-btn m-btn--secondary"
                        to={'/bank/applications/' + encodeURIComponent(application.id)}
                        aria-label={t('credit.bank.openLabel', { vehicle })}
                      >
                        {t('credit.bank.open')}
                      </Link>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      ) : null}
      {applications.data && applications.data.total > applications.data.size ? (
        <Pagination
          page={applications.data.page}
          size={applications.data.size}
          total={applications.data.total}
          onChange={(next) => setSearchParams({ ...(status ? { status } : {}), page: String(next) })}
        />
      ) : null}
    </>
  );
}

function ProductsTab({ products }: { products: LoanProduct[] }) {
  const { t } = useTranslation();
  const save = useSaveBankProduct();
  // undefined: sin formulario; null: condicion nueva; un producto: edicion.
  const [editing, setEditing] = useState<LoanProduct | null | undefined>(undefined);

  return (
    <>
      <p className="m-text-muted">{t('credit.bank.productsIntro')}</p>
      {save.isSuccess && editing === undefined ? <Alert tone="success" title={t('credit.product.saved')} /> : null}
      {editing !== undefined ? (
        <Card title={editing ? t('credit.product.editTitle', { name: editing.name }) : t('credit.product.newTitle')}>
          <LoanProductForm
            key={editing?.id ?? 'new'}
            product={editing}
            saving={save.isPending}
            error={save.error}
            onSubmit={(body) => save.mutate({ id: editing?.id, body }, { onSuccess: () => setEditing(undefined) })}
            onCancel={() => {
              save.reset();
              setEditing(undefined);
            }}
          />
        </Card>
      ) : (
        <p>
          <Button
            onClick={() => {
              save.reset();
              setEditing(null);
            }}
          >
            {t('credit.product.add')}
          </Button>
        </p>
      )}
      <LoanProductTable
        products={products}
        onEdit={(product) => {
          save.reset();
          setEditing(product);
        }}
      />
    </>
  );
}

/** Convenio y liquidaciones mensuales del propio banco (add-estudio-crediticio D12 y D13). */
function SettlementsTab() {
  const { t } = useTranslation();
  const agreement = useMyBankAgreement();
  const settlements = useMyBankSettlements();
  const [selected, setSelected] = useState<string | null>(null);
  const detail = useMyBankSettlement(selected);
  const csv = useSettlementCsv('bank');

  const download = (settlement: FinancingSettlement) =>
    csv.mutate(settlement.id, { onSuccess: (blob) => saveBlob(blob, settlementCsvFilename(settlement)) });

  return (
    <>
      <Card title={t('credit.agreement.title')}>
        {agreement.isLoading ? <Loading /> : null}
        <ErrorAlert error={agreement.error} />
        {agreement.data ? <AgreementSummary agreement={agreement.data} /> : null}
        {agreement.data === null ? <p className="m-empty">{t('credit.agreement.none')}</p> : null}
      </Card>
      <Card title={t('credit.settlement.title')}>
        <p className="m-text-muted">{t('credit.settlement.intro')}</p>
        {settlements.isLoading ? <Loading /> : null}
        <ErrorAlert error={settlements.error} />
        {settlements.data ? (
          <SettlementTable
            settlements={settlements.data}
            selectedId={selected}
            onSelect={(settlement) => setSelected(selected === settlement.id ? null : settlement.id)}
          />
        ) : null}
      </Card>
      {selected ? (
        <Card
          title={detail.data ? t('credit.settlement.period') + ' ' + detail.data.period : t('credit.settlement.title')}
          actions={
            detail.data ? (
              <Button variant="secondary" loading={csv.isPending} onClick={() => detail.data && download(detail.data)}>
                {t('credit.settlement.csv')}
              </Button>
            ) : null
          }
        >
          {detail.isLoading ? <Loading /> : null}
          <ErrorAlert error={detail.error ?? csv.error} />
          {detail.data ? <SettlementLines settlement={detail.data} /> : null}
        </Card>
      ) : null}
    </>
  );
}

/** Portal del banco (rol BANK, add-estudio-crediticio): solicitudes recibidas y condiciones de credito. */
export function BankPortalPage() {
  const { t } = useTranslation();
  const bank = useMyBank();
  const [tab, setTab] = useState<Tab>('applications');

  if (bank.isLoading) return <Loading />;
  if (bank.error || !bank.data) return <ErrorAlert error={bank.error} />;

  const tabs: { value: Tab; label: string }[] = [
    { value: 'applications', label: t('credit.bank.tabApplications') },
    { value: 'products', label: t('credit.bank.tabProducts') },
    { value: 'settlements', label: t('credit.bank.tabSettlements') },
  ];

  return (
    <>
      <PageTitle subtitle={t('credit.bank.subtitle')}>{bank.data.name}</PageTitle>
      <Alert tone="info">
        <p>{t('credit.notCic')}</p>
      </Alert>
      <div className="m-tabs m-credit-tabs">
        {tabs.map((item) => (
          <button
            key={item.value}
            type="button"
            className={item.value === tab ? 'm-tab m-tab--on' : 'm-tab'}
            aria-pressed={item.value === tab}
            onClick={() => setTab(item.value)}
          >
            {item.label}
          </button>
        ))}
      </div>
      {tab === 'applications' ? <ApplicationsTab /> : null}
      {tab === 'products' ? <ProductsTab products={bank.data.products} /> : null}
      {tab === 'settlements' ? <SettlementsTab /> : null}
    </>
  );
}
