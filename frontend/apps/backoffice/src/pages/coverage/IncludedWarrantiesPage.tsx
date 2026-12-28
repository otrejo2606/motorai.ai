import { useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  INCLUDED_WARRANTY_STATUSES,
  includedWarrantyTone,
  useIncludedWarrantiesTray,
  useIncludedWarrantyAction,
  type BackofficeIncludedWarranty,
  type IncludedWarrantyStatus,
} from '@motoria/api';
import {
  Badge,
  Button,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  Pagination,
  SelectField,
  TextField,
  useEnumOptions,
  useFormat,
} from '@motoria/ui';
import { pageFrom } from '../params';
import { localToIso, optionalNumber } from './shared';
import './coverage.css';

/**
 * Garantias incluidas en la certificacion (design D11). La venta se registra aqui (correo del comprador y fecha): la
 * garantia se activa solo si la certificacion estaba vigente en la fecha de venta.
 */
export function IncludedWarrantiesPage() {
  const { t } = useTranslation();
  const [params, setParams] = useSearchParams();
  const statusParam = params.get('status') ?? '';
  const status = (INCLUDED_WARRANTY_STATUSES as readonly string[]).includes(statusParam)
    ? (statusParam as IncludedWarrantyStatus)
    : '';
  const page = pageFrom(params);
  const tray = useIncludedWarrantiesTray(status, page);
  const statusOptions = useEnumOptions(INCLUDED_WARRANTY_STATUSES, 'coverage.includedStatus');
  const items = tray.data?.items ?? [];
  return (
    <>
      <PageTitle subtitle={t('coverage.bo.includedIntro')}>{t('coverage.bo.includedTitle')}</PageTitle>
      <SelectField
        label={t('coverage.bo.status')}
        placeholder={t('coverage.bo.all')}
        options={statusOptions}
        value={status}
        onChange={(event) => setParams(event.target.value ? { status: event.target.value } : {})}
      />
      <ErrorAlert error={tray.error} />
      {tray.isLoading ? <Loading /> : null}
      {!tray.isLoading && items.length === 0 ? <EmptyState>{t('coverage.bo.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <table className="m-table">
          <thead>
            <tr>
              <th>{t('coverage.bo.status')}</th>
              <th>{t('coverage.bo.created')}</th>
              <th>{t('coverage.bo.premium')}</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {items.map((item) => (
              <Row key={item.included.id} item={item} />
            ))}
          </tbody>
        </table>
      ) : null}
      {tray.data && tray.data.total > tray.data.size ? (
        <Pagination
          page={page}
          size={tray.data.size}
          total={tray.data.total}
          onChange={(next) => setParams({ ...(status ? { status } : {}), page: String(next) })}
        />
      ) : null}
    </>
  );
}

function Row({ item }: { item: BackofficeIncludedWarranty }) {
  const { t } = useTranslation();
  const format = useFormat(item.included.currency);
  const action = useIncludedWarrantyAction(item.included.id);
  const [selling, setSelling] = useState(false);
  const [email, setEmail] = useState('');
  const [saleDate, setSaleDate] = useState('');
  const [mileage, setMileage] = useState('');
  const included = item.included;
  const sale = localToIso(saleDate);
  return (
    <tr>
      <td>
        <Badge tone={includedWarrantyTone(included.status)}>{t('coverage.includedStatus.' + included.status)}</Badge>
        <br />
        <span className="m-field__hint">
          {included.listingId}
          {included.certificationValidUntil ? ' · ' + format.date(included.certificationValidUntil) : ''}
          {included.closeReason ? ' · ' + included.closeReason : ''}
        </span>
      </td>
      <td>
        {format.date(included.createdAt)}
        <br />
        {format.price(included.surcharge)}
      </td>
      <td>
        {item.premiumStatus
          ? t('coverage.bo.premiumStatus', {
              status: item.premiumStatus,
              price: format.price(item.premiumAmount, item.premiumCurrency),
            })
          : '—'}
        {item.premiumDueAt ? (
          <>
            <br />
            <span className="m-field__hint">{format.date(item.premiumDueAt)}</span>
          </>
        ) : null}
      </td>
      <td>
        {included.status === 'ON_SALE' ? (
          selling ? (
            <div>
              <TextField label={t('coverage.bo.buyerEmail')} type="email" value={email} onChange={(event) => setEmail(event.target.value)} />
              <TextField label={t('coverage.bo.saleDate')} type="datetime-local" value={saleDate} onChange={(event) => setSaleDate(event.target.value)} />
              <TextField label={t('coverage.bo.mileage')} inputMode="numeric" value={mileage} onChange={(event) => setMileage(event.target.value)} />
              <Button
                loading={action.isPending}
                disabled={!email.trim() || !sale}
                onClick={() =>
                  action.mutate(
                    { kind: 'sale', sale: { buyerEmail: email.trim(), saleDate: sale ?? '', mileage: optionalNumber(mileage) } },
                    { onSuccess: () => setSelling(false) },
                  )
                }
              >
                {t('coverage.bo.registerSale')}
              </Button>
            </div>
          ) : (
            <Button onClick={() => setSelling(true)}>{t('coverage.bo.registerSale')}</Button>
          )
        ) : null}
        {item.premiumStatus === 'PENDING' ? (
          <Button variant="secondary" loading={action.isPending} onClick={() => action.mutate({ kind: 'premiumPaid' })}>
            {t('coverage.bo.premiumPaid')}
          </Button>
        ) : null}
        {included.status === 'AWAITING_CERTIFICATION' || included.status === 'ON_SALE' ? (
          <Button variant="secondary" loading={action.isPending} onClick={() => action.mutate({ kind: 'refresh' })}>
            {t('coverage.bo.refresh')}
          </Button>
        ) : null}
        <ErrorAlert error={action.error} />
      </td>
    </tr>
  );
}
