import { useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  ASSISTED_SALE_STATUSES,
  useAcceptAssistedSale,
  useAddAssistedSaleLead,
  useAssistedSale,
  useAssistedSales,
  useCancelAssistedSale,
  useCloseAssistedSale,
  useRetryAssistedSaleCharge,
  type AssistedSale,
  type AssistedSaleStatus,
} from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  Card,
  CheckboxField,
  ComboboxField,
  EmptyState,
  ErrorAlert,
  Loading,
  PageTitle,
  Pagination,
  SelectField,
  TextAreaField,
  TextField,
  useFormat,
} from '@motoria/ui';
import { pageFrom } from './params';

// Venta asistida «Cierre Seguro» (add-plan-maestro-comercial): solicitudes de los vendedores, compradores atribuidos
// y cierre. Solo el ADMIN registra el cierre y emite el cobro; nunca se cobra sin un cierre confirmado.

function useMoney() {
  const { i18n } = useTranslation();
  const locale = i18n.language === 'en' ? 'en-US' : 'es-CR';
  return (value: number | null | undefined, currency: string | null | undefined) =>
    value === null || value === undefined
      ? ''
      : new Intl.NumberFormat(locale, {
          style: 'currency',
          currency: currency || 'USD',
          minimumFractionDigits: Number.isInteger(value) ? 0 : 2,
          maximumFractionDigits: 2,
        }).format(value);
}

function statusTone(status: AssistedSaleStatus) {
  if (status === 'CLOSED') return 'success' as const;
  if (status === 'CANCELLED') return 'neutral' as const;
  return 'info' as const;
}

function today() {
  return new Date().toISOString().slice(0, 10);
}

export function AssistedSalesPage() {
  const { t } = useTranslation();
  const money = useMoney();
  const [searchParams, setSearchParams] = useSearchParams();
  const requested = searchParams.get('status') ?? '';
  const status = (ASSISTED_SALE_STATUSES as readonly string[]).includes(requested) ? (requested as AssistedSaleStatus) : '';
  const page = pageFrom(searchParams);
  const sales = useAssistedSales(status, page);
  const items = sales.data?.items ?? [];
  const statusOptions = ASSISTED_SALE_STATUSES.map((value) => ({
    value,
    label: t('commercial.assisted.statusShort.' + value),
  }));

  return (
    <>
      <PageTitle subtitle={t('commercial.bo.intro')}>{t('commercial.bo.title')}</PageTitle>
      <SelectField
        label={t('commercial.bo.status')}
        placeholder={t('commercial.bo.allStatuses')}
        options={statusOptions}
        value={status}
        onChange={(event) => setSearchParams(event.target.value ? { status: event.target.value } : {})}
      />
      <ErrorAlert error={sales.error} />
      {sales.isLoading ? <Loading /> : null}
      {!sales.isLoading && items.length === 0 ? <EmptyState>{t('commercial.bo.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <table className="m-table">
          <thead>
            <tr>
              <th>{t('commercial.bo.listing')}</th>
              <th>{t('commercial.bo.seller')}</th>
              <th>{t('commercial.bo.status')}</th>
              <th>{t('commercial.bo.leads')}</th>
              <th>{t('commercial.bo.commission')}</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {items.map((sale) => (
              <tr key={sale.id}>
                <td>
                  <strong>{sale.listingCode}</strong>
                  <br />
                  {sale.listingTitle}
                </td>
                <td>{t('commercial.bo.kind.' + sale.sellerKind)}</td>
                <td>
                  <Badge tone={statusTone(sale.status)}>{t('commercial.assisted.statusShort.' + sale.status)}</Badge>
                </td>
                <td>{sale.leadCount}</td>
                <td>{sale.commission !== null ? money(sale.commission, sale.currency) : '—'}</td>
                <td>
                  <Link className="m-btn m-btn--secondary" to={'/assisted-sales/' + encodeURIComponent(sale.id)}>
                    {t('commercial.bo.open')}
                  </Link>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      ) : null}
      {sales.data && sales.data.total > sales.data.size ? (
        <Pagination
          page={page}
          size={sales.data.size}
          total={sales.data.total}
          onChange={(next) => setSearchParams({ ...(status ? { status } : {}), page: String(next) })}
        />
      ) : null}
    </>
  );
}

function LeadForm({ sale }: { sale: AssistedSale }) {
  const { t } = useTranslation();
  const add = useAddAssistedSaleLead();
  const [name, setName] = useState('');
  const [phone, setPhone] = useState('');
  const [introducedOn, setIntroducedOn] = useState(today());
  const [priorContact, setPriorContact] = useState(false);
  const [note, setNote] = useState('');
  return (
    <form
      className="m-form"
      onSubmit={(event) => {
        event.preventDefault();
        add.mutate(
          { id: sale.id, lead: { name: name.trim(), phone: phone.trim(), introducedOn, priorContact, note: note.trim() || null } },
          {
            onSuccess: () => {
              setName('');
              setPhone('');
              setPriorContact(false);
              setNote('');
            },
          },
        );
      }}
    >
      <TextField label={t('commercial.bo.lead.name')} required maxLength={120} value={name} onChange={(event) => setName(event.target.value)} />
      <TextField
        label={t('commercial.bo.lead.phone')}
        required
        maxLength={30}
        inputMode="tel"
        value={phone}
        onChange={(event) => setPhone(event.target.value)}
      />
      <TextField
        label={t('commercial.bo.lead.introducedOn')}
        type="date"
        required
        max={today()}
        value={introducedOn}
        onChange={(event) => setIntroducedOn(event.target.value)}
      />
      <CheckboxField
        label={t('commercial.bo.lead.priorContact')}
        checked={priorContact}
        onChange={(event) => setPriorContact(event.target.checked)}
      />
      <TextField label={t('commercial.bo.lead.note')} maxLength={300} value={note} onChange={(event) => setNote(event.target.value)} />
      <ErrorAlert error={add.error} />
      <Button type="submit" variant="secondary" loading={add.isPending} disabled={!name.trim() || !phone.trim()}>
        {t('commercial.bo.lead.submit')}
      </Button>
    </form>
  );
}

function CloseForm({ sale }: { sale: AssistedSale }) {
  const { t } = useTranslation();
  const close = useCloseAssistedSale();
  const [finalPrice, setFinalPrice] = useState('');
  const [currency, setCurrency] = useState<'CRC' | 'USD'>('USD');
  const [evidence, setEvidence] = useState('');
  const [buyerLeadId, setBuyerLeadId] = useState('');
  const [closedOn, setClosedOn] = useState(today());
  const [priorFilePaid, setPriorFilePaid] = useState(false);
  const price = Number(finalPrice.replace(/[^0-9.]/g, ''));
  const leadOptions = (sale.leads ?? []).map((lead) => ({ value: lead.id, label: lead.name + ' · ' + lead.phone }));
  return (
    <form
      className="m-form"
      onSubmit={(event) => {
        event.preventDefault();
        close.mutate({
          id: sale.id,
          closing: { finalPrice: price, currency, evidence: evidence.trim(), buyerLeadId: buyerLeadId || null, closedOn, priorFilePaid },
        });
      }}
    >
      <Alert tone="warning">{t('commercial.bo.close.warning')}</Alert>
      <TextField
        label={t('commercial.bo.close.price')}
        required
        inputMode="decimal"
        value={finalPrice}
        onChange={(event) => setFinalPrice(event.target.value)}
      />
      <SelectField
        label={t('commercial.bo.close.currency')}
        options={[
          { value: 'USD', label: 'USD' },
          { value: 'CRC', label: 'CRC' },
        ]}
        value={currency}
        onChange={(event) => setCurrency(event.target.value as 'CRC' | 'USD')}
      />
      <ComboboxField
        label={t('commercial.bo.close.buyer')}
        placeholder={t('commercial.bo.close.noBuyer')}
        options={leadOptions}
        value={buyerLeadId}
        onChange={(event) => setBuyerLeadId(event.target.value)}
      />
      <TextField
        label={t('commercial.bo.close.closedOn')}
        type="date"
        required
        max={today()}
        value={closedOn}
        onChange={(event) => setClosedOn(event.target.value)}
      />
      <TextAreaField
        label={t('commercial.bo.close.evidence')}
        hint={t('commercial.bo.close.evidenceHint')}
        required
        maxLength={1000}
        rows={3}
        value={evidence}
        onChange={(event) => setEvidence(event.target.value)}
      />
      <CheckboxField
        label={t('commercial.bo.close.priorFilePaid')}
        checked={priorFilePaid}
        onChange={(event) => setPriorFilePaid(event.target.checked)}
      />
      <ErrorAlert error={close.error} />
      <Button type="submit" loading={close.isPending} disabled={!(price > 0) || !evidence.trim()}>
        {t('commercial.bo.close.submit')}
      </Button>
    </form>
  );
}

function CancelForm({ sale }: { sale: AssistedSale }) {
  const { t } = useTranslation();
  const cancel = useCancelAssistedSale();
  const [reason, setReason] = useState('');
  return (
    <form
      className="m-form"
      onSubmit={(event) => {
        event.preventDefault();
        cancel.mutate({ id: sale.id, reason: reason.trim() });
      }}
    >
      <TextAreaField
        label={t('commercial.assisted.cancel.reason')}
        required
        maxLength={300}
        rows={2}
        value={reason}
        onChange={(event) => setReason(event.target.value)}
      />
      <ErrorAlert error={cancel.error} />
      <Button type="submit" variant="secondary" loading={cancel.isPending} disabled={!reason.trim()}>
        {t('commercial.assisted.cancel.submit')}
      </Button>
    </form>
  );
}

export function AssistedSaleDetailPage({ isAdmin }: { isAdmin: boolean }) {
  const { t } = useTranslation();
  const { id } = useParams();
  const format = useFormat('USD');
  const money = useMoney();
  const sale = useAssistedSale(id);
  const accept = useAcceptAssistedSale();
  const retry = useRetryAssistedSaleCharge();

  if (sale.isLoading) return <Loading />;
  if (!sale.data) return <ErrorAlert error={sale.error} />;
  const data = sale.data;
  const open = data.status === 'REQUESTED' || data.status === 'ACTIVE';
  const leads = data.leads ?? [];

  return (
    <>
      <p>
        <Link to="/assisted-sales">{t('commercial.bo.back')}</Link>
      </p>
      <PageTitle subtitle={data.listingTitle}>{t('commercial.bo.detailTitle', { code: data.listingCode })}</PageTitle>
      <Card title={t('commercial.bo.summary')}>
        <dl className="m-dl">
          <dt>{t('commercial.bo.status')}</dt>
          <dd>
            <Badge tone={statusTone(data.status)}>{t('commercial.assisted.statusShort.' + data.status)}</Badge>
          </dd>
          <dt>{t('commercial.bo.seller')}</dt>
          <dd>{t('commercial.bo.kind.' + data.sellerKind)}</dd>
          <dt>{t('commercial.bo.terms')}</dt>
          <dd>
            {t('commercial.assisted.status.accepted', { version: data.termsVersion, date: format.date(data.termsAcceptedAt) })}
            <br />
            {t('commercial.bo.rate', {
              percent: Math.round(data.rate * 10000) / 100,
              min: money(data.minFee, data.currency),
              max: money(data.maxFee, data.currency),
              days: data.attributionDays,
            })}
          </dd>
          {data.status === 'CLOSED' ? (
            <>
              <dt>{t('commercial.bo.finalPrice')}</dt>
              <dd>
                {money(data.finalPrice, data.finalCurrency)}
                {data.finalCurrency !== data.currency ? ' (' + money(data.finalPriceFee, data.currency) + ')' : ''}
              </dd>
              <dt>{t('commercial.bo.commission')}</dt>
              <dd>
                {data.attributed ? money(data.commission, data.currency) : t('commercial.bo.notAttributed')}
                {data.creditApplied ? ' · ' + t('commercial.bo.creditApplied', { credit: money(data.credit, data.currency) }) : ''}
              </dd>
              <dt>{t('commercial.bo.charge')}</dt>
              <dd>{data.chargeStatus ? t('commercial.assisted.charge.' + data.chargeStatus) : '—'}</dd>
              <dt>{t('commercial.bo.close.evidence')}</dt>
              <dd>{data.evidence}</dd>
            </>
          ) : null}
          {data.status === 'CANCELLED' ? (
            <>
              <dt>{t('commercial.assisted.cancel.reason')}</dt>
              <dd>{data.cancelReason}</dd>
            </>
          ) : null}
        </dl>
        {data.status === 'REQUESTED' ? (
          <>
            <ErrorAlert error={accept.error} />
            <Button loading={accept.isPending} onClick={() => accept.mutate(data.id)}>
              {t('commercial.bo.accept')}
            </Button>
          </>
        ) : null}
        {isAdmin && data.status === 'CLOSED' && (data.chargeStatus === 'UNPAID' || data.chargeStatus === 'NO_PROVIDER') ? (
          <>
            <ErrorAlert error={retry.error} />
            <Button variant="secondary" loading={retry.isPending} onClick={() => retry.mutate(data.id)}>
              {t('commercial.bo.retryCharge')}
            </Button>
          </>
        ) : null}
      </Card>

      <Card title={t('commercial.bo.leadsTitle', { count: leads.length })}>
        {leads.length === 0 ? <p className="m-text-muted">{t('commercial.bo.noLeads')}</p> : null}
        {leads.length > 0 ? (
          <table className="m-table">
            <thead>
              <tr>
                <th>{t('commercial.bo.lead.name')}</th>
                <th>{t('commercial.bo.lead.phone')}</th>
                <th>{t('commercial.bo.lead.introducedOn')}</th>
                <th>{t('commercial.bo.lead.until')}</th>
              </tr>
            </thead>
            <tbody>
              {leads.map((lead) => (
                <tr key={lead.id}>
                  <td>
                    {lead.name}
                    {lead.priorContact ? (
                      <>
                        {' '}
                        <Badge tone="warning">{t('commercial.bo.lead.prior')}</Badge>
                      </>
                    ) : null}
                    {lead.note ? <span className="m-field__hint"> · {lead.note}</span> : null}
                  </td>
                  <td>{lead.phone}</td>
                  <td>{format.date(lead.introducedOn)}</td>
                  <td>{lead.attributableUntil ? format.date(lead.attributableUntil) : '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        ) : null}
        {data.status === 'ACTIVE' ? <LeadForm sale={data} /> : null}
        {data.status === 'REQUESTED' ? <p className="m-text-muted">{t('commercial.bo.acceptFirst')}</p> : null}
      </Card>

      {data.status === 'ACTIVE' ? (
        <Card title={t('commercial.bo.close.title')}>
          {isAdmin ? <CloseForm sale={data} /> : <p className="m-text-muted">{t('commercial.bo.close.adminOnly')}</p>}
        </Card>
      ) : null}

      {open ? (
        <Card title={t('commercial.bo.cancelTitle')}>
          <CancelForm sale={data} />
        </Card>
      ) : null}
    </>
  );
}
