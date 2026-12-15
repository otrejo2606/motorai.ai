import { useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  CREDIT_APPLICATION_STATUSES,
  useBankCreditApplications,
  useMyBank,
  useSaveBankProduct,
  type CreditApplicationStatus,
  type LoanProduct,
} from '@motoria/api';
import {
  Alert,
  Button,
  CapacityBadge,
  Card,
  CreditStatusBadge,
  EmptyState,
  ErrorAlert,
  LoanProductForm,
  LoanProductTable,
  Loading,
  PageTitle,
  Pagination,
  SelectField,
  useEnumOptions,
  useFormat,
} from '@motoria/ui';
import { appConfig } from '../../config';
import '../credit/credit.css';

type Tab = 'applications' | 'products';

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
                <th scope="col">{t('credit.bank.columns.vehicle')}</th>
                <th scope="col">{t('credit.bank.columns.amount')}</th>
                <th scope="col">{t('credit.bank.columns.term')}</th>
                <th scope="col">{t('credit.bank.columns.payment')}</th>
                <th scope="col">{t('credit.bank.columns.capacity')}</th>
                <th scope="col">{t('credit.bank.columns.status')}</th>
                <th scope="col">{t('credit.bank.columns.sentAt')}</th>
                <th scope="col">
                  <span className="m-visually-hidden">{t('credit.bank.open')}</span>
                </th>
              </tr>
            </thead>
            <tbody>
              {items.map((application) => {
                const vehicle = [application.vehicleTitle, application.vehicleYear].filter(Boolean).join(' ');
                return (
                  <tr key={application.id}>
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
      {tab === 'applications' ? <ApplicationsTab /> : <ProductsTab products={bank.data.products} />}
    </>
  );
}
