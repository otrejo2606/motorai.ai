import { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  ADVISOR_REQUEST_STATUSES,
  RESERVATION_STATUSES,
  parseRuleList,
  useAdvisorRequests,
  useCheckChassisVin,
  useDecideDeposit,
  useHandleAdvisorRequest,
  useHighEndReservations,
  useHighEndRules,
  useHighEndSegmentDetail,
  useHighEndSegments,
  useOverrideSegment,
  useRecordAppraisal,
  useRecordHighEndInspection,
  useReviewCollection,
  useReviewCollectionDocument,
  useUpdateHighEndRules,
  type AdvisorRequestStatus,
  type BackofficeSegment,
  type CollectionDocument,
  type CollectionDocumentStatus,
  type HighEndInspectionKind,
  type HighEndReservation,
  type HighEndRules,
  type InspectionItemOutcome,
  type ReservationStatus,
  type SegmentFilter,
} from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  Card,
  CheckboxField,
  Dialog,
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
import './highEnd.css';

// Backoffice de «Gama alta y colección» (add-gama-alta-coleccion): anuncios con el motivo por el que entraron y la
// decisión manual, aprobación de colección, chasis y VIN, documentos, valoración por especialista, inspección
// extendida o de especialista, reglas (ADMIN), depósitos de reserva (devolver o aplicar, ADMIN) y solicitudes al asesor.

const TABS = ['segments', 'documents', 'deposits', 'advisor', 'rules'] as const;
type Tab = (typeof TABS)[number];
const FILTERS = ['all', 'highEnd', 'collectionPending', 'collectionApproved', 'overridden'] as const;
type FilterKey = (typeof FILTERS)[number];

function filterOf(key: FilterKey, page: number): SegmentFilter {
  switch (key) {
    case 'highEnd':
      return { highEnd: true, page };
    case 'collectionPending':
      return { collection: 'PENDING', page };
    case 'collectionApproved':
      return { collection: 'APPROVED', page };
    case 'overridden':
      return { overridden: true, page };
    default:
      return { page };
  }
}

/** Lista de puntos de inspección: «!» al inicio es un hallazgo leve, «x» una falla; lo demás, OK. */
export function parseInspectionItems(text: string): { label: string; outcome: InspectionItemOutcome }[] {
  return text
    .split('\n')
    .map((line) => line.trim())
    .filter(Boolean)
    .slice(0, 40)
    .map((line) => {
      if (line.startsWith('!')) return { label: line.slice(1).trim(), outcome: 'WARN' as const };
      if (/^x\s/i.test(line)) return { label: line.slice(1).trim(), outcome: 'FAIL' as const };
      return { label: line.replace(/^[✓-]\s*/, ''), outcome: 'OK' as const };
    })
    .filter((item) => item.label.length > 0);
}

function Segments() {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const [filter, setFilter] = useState<FilterKey>('all');
  const [page, setPage] = useState(0);
  const [open, setOpen] = useState<string | null>(null);
  const list = useHighEndSegments(filterOf(filter, page));
  return (
    <>
      <div className="m-bo-he__filters" role="group">
        {FILTERS.map((key) => (
          <button
            key={key}
            type="button"
            aria-pressed={filter === key}
            className={'m-chip' + (filter === key ? ' m-chip--on' : '')}
            onClick={() => {
              setFilter(key);
              setPage(0);
            }}
          >
            {t('highEnd.backoffice.filter.' + key)}
          </button>
        ))}
      </div>
      {list.isLoading ? <Loading /> : null}
      <ErrorAlert error={list.error} />
      {list.data && list.data.items.length === 0 ? <EmptyState>{t('highEnd.list.empty')}</EmptyState> : null}
      {list.data && list.data.items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <thead>
              <tr>
                <th>{t('highEnd.backoffice.columns.listing')}</th>
                <th>{t('highEnd.backoffice.columns.segment')}</th>
                <th>{t('highEnd.backoffice.columns.reasons')}</th>
                <th>{t('highEnd.backoffice.columns.collection')}</th>
                <th>{t('highEnd.backoffice.columns.options')}</th>
                <th>{t('highEnd.backoffice.columns.actions')}</th>
              </tr>
            </thead>
            <tbody>
              {list.data.items.map((item) => (
                <tr key={item.listingId}>
                  <td>
                    <strong>{item.name ?? item.listingId}</strong>
                    <br />
                    <small>
                      {[item.publicCode, item.modelYear, item.price != null ? format.price(item.price, item.currency) : null]
                        .filter(Boolean)
                        .join(' · ')}
                    </small>
                  </td>
                  <td>
                    {item.highEnd ? (
                      <Badge tone="success">{t('highEnd.backoffice.yes')}</Badge>
                    ) : item.override === 'EXCLUDE' ? (
                      <Badge tone="warning">{t('highEnd.backoffice.excluded')}</Badge>
                    ) : (
                      <Badge tone="neutral">{t('highEnd.backoffice.no')}</Badge>
                    )}
                  </td>
                  <td>
                    {item.reasons.map((reason) => t('highEnd.backoffice.reason.' + reason)).join(', ')}
                    {item.matchedRule ? (
                      <>
                        <br />
                        <small>{item.matchedRule}</small>
                      </>
                    ) : null}
                  </td>
                  <td>{item.collectionStatus !== 'NONE' ? t('highEnd.sell.status.' + item.collectionStatus, { note: '' }) : '—'}</td>
                  <td>
                    {[
                      item.priceOnRequest ? t('highEnd.sell.priceOnRequest') : null,
                      item.verifiedBuyersOnly ? t('highEnd.sell.verifiedOnly') : null,
                    ]
                      .filter(Boolean)
                      .join(' · ') || '—'}
                  </td>
                  <td>
                    <Button variant="secondary" onClick={() => setOpen(item.listingId)}>
                      {t('highEnd.backoffice.open')}
                    </Button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
      {list.data ? <Pagination page={page} size={20} total={list.data.total} onChange={setPage} /> : null}
      {open ? <SegmentDialog listingId={open} onClose={() => setOpen(null)} /> : null}
    </>
  );
}

function SegmentDialog({ listingId, onClose }: { listingId: string; onClose: () => void }) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const detail = useHighEndSegmentDetail(listingId);
  const data = detail.data;
  return (
    <Dialog open size="wide" title={data?.segment.name ?? t('highEnd.backoffice.title')} onClose={onClose}>
      {detail.isLoading ? <Loading /> : null}
      <ErrorAlert error={detail.error} />
      {data ? (
        <div className="m-bo-he__detail">
          <OverrideForm segment={data.segment} />
          {data.segment.collectionStatus !== 'NONE' ? <CollectionReview segment={data.segment} /> : null}
          {data.profile ? (
            <Card title={t('highEnd.detail.originality')}>
              <dl className="m-bo-he__kv">
                <dt>{t('highEnd.detail.engine')}</dt>
                <dd>{data.profile.engineDescription ?? '—'}</dd>
                <dt>{t('highEnd.detail.gearbox')}</dt>
                <dd>{data.profile.gearboxDescription ?? '—'}</dd>
                <dt>{t('highEnd.detail.restorationLevel')}</dt>
                <dd>{t('highEnd.restoration.' + data.profile.restorationLevel)}</dd>
                <dt>{t('highEnd.detail.chassisVin')}</dt>
                <dd>{t('highEnd.detail.chassisVinStatus.' + data.profile.chassisVinStatus)}</dd>
              </dl>
              {data.profile.ownerStory ? <p className="m-bo-he__story">{data.profile.ownerStory}</p> : null}
              <ChassisVin listingId={listingId} />
            </Card>
          ) : null}
          {data.documents.length ? (
            <Card title={t('highEnd.detail.documentation')}>
              {data.documents.map((document) => (
                <DocumentRow key={document.id} document={document} />
              ))}
            </Card>
          ) : null}
          <Card title={t('highEnd.backoffice.appraisal.history')}>
            {data.appraisals.map((appraisal) => (
              <p key={appraisal.id}>
                {format.price(appraisal.amount, appraisal.currency)} ({format.price(appraisal.rangeMin, appraisal.currency)} –{' '}
                {format.price(appraisal.rangeMax, appraisal.currency)}) · {appraisal.partnerName} · {format.date(appraisal.appraisedOn)}
              </p>
            ))}
            <AppraisalForm listingId={listingId} currency={data.segment.currency === 'USD' ? 'USD' : 'CRC'} />
          </Card>
          <Card title={t('highEnd.backoffice.inspection.history')}>
            {data.inspections.map((inspection) => (
              <p key={inspection.id}>
                {t('highEnd.backoffice.inspection.' + inspection.kind)} · {inspection.partnerName} ·{' '}
                {format.date(inspection.inspectedOn)} · {inspection.pointsChecked} ·{' '}
                {inspection.current ? t('highEnd.backoffice.inspection.current') : t('highEnd.backoffice.inspection.expired')}
              </p>
            ))}
            <InspectionForm listingId={listingId} collection={data.segment.collectionStatus !== 'NONE'} />
          </Card>
        </div>
      ) : null}
    </Dialog>
  );
}

function OverrideForm({ segment }: { segment: BackofficeSegment }) {
  const { t } = useTranslation();
  const override = useOverrideSegment();
  const [reason, setReason] = useState('');
  const send = (decision: 'INCLUDE' | 'EXCLUDE' | null) =>
    override.mutate({ listingId: segment.listingId, override: decision, reason: decision ? reason.trim() : null });
  return (
    <Card title={t('highEnd.backoffice.override.title')}>
      <p>
        {t('highEnd.backoffice.columns.reasons')}:{' '}
        {segment.reasons.map((reason) => t('highEnd.backoffice.reason.' + reason)).join(', ') || '—'}
        {segment.matchedRule ? ' (' + segment.matchedRule + ')' : ''}
      </p>
      {segment.override ? (
        <p>
          {t('highEnd.backoffice.override.current', {
            decision: t('highEnd.backoffice.override.' + segment.override),
            by: segment.overrideBy ?? '',
            reason: segment.overrideReason ?? '',
          })}
        </p>
      ) : null}
      <TextField label={t('highEnd.backoffice.override.reason')} value={reason} maxLength={300} onChange={(event) => setReason(event.target.value)} />
      <div className="m-actions">
        <Button disabled={!reason.trim()} loading={override.isPending} onClick={() => send('INCLUDE')}>
          {t('highEnd.backoffice.override.include')}
        </Button>
        <Button variant="danger" disabled={!reason.trim()} loading={override.isPending} onClick={() => send('EXCLUDE')}>
          {t('highEnd.backoffice.override.exclude')}
        </Button>
        {segment.override ? (
          <Button variant="secondary" loading={override.isPending} onClick={() => send(null)}>
            {t('highEnd.backoffice.override.clear')}
          </Button>
        ) : null}
      </div>
      <ErrorAlert error={override.error} />
    </Card>
  );
}

function CollectionReview({ segment }: { segment: BackofficeSegment }) {
  const { t } = useTranslation();
  const review = useReviewCollection();
  const [note, setNote] = useState(segment.collectionNote ?? '');
  return (
    <Card title={t('highEnd.backoffice.collection.title')}>
      <p>{t('highEnd.sell.status.' + segment.collectionStatus, { note: segment.collectionNote ?? '' })}</p>
      <TextField label={t('highEnd.backoffice.collection.note')} value={note} maxLength={500} onChange={(event) => setNote(event.target.value)} />
      <div className="m-actions">
        <Button loading={review.isPending} onClick={() => review.mutate({ listingId: segment.listingId, approve: true, note: note.trim() || null })}>
          {t('highEnd.backoffice.collection.approve')}
        </Button>
        <Button
          variant="danger"
          disabled={!note.trim()}
          loading={review.isPending}
          onClick={() => review.mutate({ listingId: segment.listingId, approve: false, note: note.trim() })}
        >
          {t('highEnd.backoffice.collection.reject')}
        </Button>
      </div>
      <ErrorAlert error={review.error} />
    </Card>
  );
}

function ChassisVin({ listingId }: { listingId: string }) {
  const { t } = useTranslation();
  const check = useCheckChassisVin();
  return (
    <div className="m-actions">
      <span>{t('highEnd.backoffice.collection.chassisVin')}:</span>
      <Button variant="secondary" loading={check.isPending} onClick={() => check.mutate({ listingId, result: 'MATCHES' })}>
        {t('highEnd.backoffice.collection.matches')}
      </Button>
      <Button variant="danger" loading={check.isPending} onClick={() => check.mutate({ listingId, result: 'MISMATCH' })}>
        {t('highEnd.backoffice.collection.mismatch')}
      </Button>
      <ErrorAlert error={check.error} />
    </div>
  );
}

function DocumentRow({ document }: { document: CollectionDocument }) {
  const { t } = useTranslation();
  const review = useReviewCollectionDocument();
  const [note, setNote] = useState('');
  const decide = (status: CollectionDocumentStatus) =>
    review.mutate({ documentId: document.id, status, note: note.trim() || null });
  return (
    <div className="m-bo-he__doc">
      <p>
        <strong>{document.title}</strong> · {t('highEnd.documentKind.' + document.kind)} ·{' '}
        {t('highEnd.detail.documentStatus.' + document.status)}
        {document.reviewNote ? ' · ' + document.reviewNote : ''}
      </p>
      <div className="m-actions">
        <TextField label={t('highEnd.backoffice.documents.note')} value={note} maxLength={300} onChange={(event) => setNote(event.target.value)} />
        <Button variant="secondary" loading={review.isPending} onClick={() => decide('VERIFIED')}>
          {t('highEnd.backoffice.documents.verify')}
        </Button>
        <Button variant="secondary" loading={review.isPending} onClick={() => decide('INCLUDED')}>
          {t('highEnd.backoffice.documents.include')}
        </Button>
        <Button variant="danger" disabled={!note.trim()} loading={review.isPending} onClick={() => decide('REJECTED')}>
          {t('highEnd.backoffice.documents.reject')}
        </Button>
      </div>
      <ErrorAlert error={review.error} />
    </div>
  );
}

const today = () => new Date().toISOString().slice(0, 10);

function AppraisalForm({ listingId, currency: initialCurrency }: { listingId: string; currency: 'CRC' | 'USD' }) {
  const { t } = useTranslation();
  const record = useRecordAppraisal();
  const [amount, setAmount] = useState('');
  const [min, setMin] = useState('');
  const [max, setMax] = useState('');
  const [currency, setCurrency] = useState<'CRC' | 'USD'>(initialCurrency);
  const [date, setDate] = useState(today());
  const [partnerName, setPartnerName] = useState('');
  const [notes, setNotes] = useState('');
  const num = (value: string) => Number(value.replace(/[^\d.]/g, ''));
  return (
    <form
      className="m-bo-he__form"
      onSubmit={(event) => {
        event.preventDefault();
        record.mutate({
          listingId,
          body: {
            amount: num(amount),
            rangeMin: num(min),
            rangeMax: num(max),
            currency,
            appraisedOn: date,
            partnerName: partnerName.trim() || null,
            notes: notes.trim() || null,
          },
        });
      }}
    >
      <h3>{t('highEnd.backoffice.appraisal.title')}</h3>
      <div className="m-bo-he__grid">
        <TextField label={t('highEnd.backoffice.appraisal.amount')} inputMode="numeric" required value={amount} onChange={(event) => setAmount(event.target.value)} />
        <TextField label={t('highEnd.backoffice.appraisal.rangeMin')} inputMode="numeric" required value={min} onChange={(event) => setMin(event.target.value)} />
        <TextField label={t('highEnd.backoffice.appraisal.rangeMax')} inputMode="numeric" required value={max} onChange={(event) => setMax(event.target.value)} />
        <SelectField
          label={t('highEnd.backoffice.appraisal.currency')}
          options={[
            { value: 'CRC', label: 'CRC' },
            { value: 'USD', label: 'USD' },
          ]}
          value={currency}
          onChange={(event) => setCurrency(event.target.value as 'CRC' | 'USD')}
        />
        <TextField label={t('highEnd.backoffice.appraisal.date')} type="date" required value={date} max={today()} onChange={(event) => setDate(event.target.value)} />
        <TextField label={t('highEnd.backoffice.appraisal.partnerName')} required value={partnerName} maxLength={160} onChange={(event) => setPartnerName(event.target.value)} />
      </div>
      <TextAreaField label={t('highEnd.backoffice.appraisal.notes')} rows={2} value={notes} maxLength={1000} onChange={(event) => setNotes(event.target.value)} />
      <Button type="submit" loading={record.isPending}>
        {t('highEnd.backoffice.appraisal.save')}
      </Button>
      <ErrorAlert error={record.error} />
    </form>
  );
}

function InspectionForm({ listingId, collection }: { listingId: string; collection: boolean }) {
  const { t } = useTranslation();
  const record = useRecordHighEndInspection();
  const [kind, setKind] = useState<HighEndInspectionKind>(collection ? 'SPECIALIST' : 'EXTENDED');
  const [date, setDate] = useState(today());
  const [points, setPoints] = useState('');
  const [partnerName, setPartnerName] = useState('');
  const [summary, setSummary] = useState('');
  const [items, setItems] = useState('');
  return (
    <form
      className="m-bo-he__form"
      onSubmit={(event) => {
        event.preventDefault();
        record.mutate({
          listingId,
          body: {
            kind,
            inspectedOn: date,
            pointsChecked: Number.parseInt(points, 10) || 0,
            partnerName: partnerName.trim() || null,
            summary: summary.trim() || null,
            items: parseInspectionItems(items),
          },
        });
      }}
    >
      <h3>{t('highEnd.backoffice.inspection.title')}</h3>
      <div className="m-bo-he__grid">
        <SelectField
          label={t('highEnd.backoffice.inspection.kind')}
          options={(['EXTENDED', 'SPECIALIST'] as const).map((value) => ({ value, label: t('highEnd.backoffice.inspection.' + value) }))}
          value={kind}
          onChange={(event) => setKind(event.target.value as HighEndInspectionKind)}
        />
        <TextField label={t('highEnd.backoffice.inspection.date')} type="date" required value={date} max={today()} onChange={(event) => setDate(event.target.value)} />
        <TextField label={t('highEnd.backoffice.inspection.points')} inputMode="numeric" required value={points} onChange={(event) => setPoints(event.target.value.replace(/\D/g, ''))} />
        <TextField label={t('highEnd.backoffice.inspection.partnerName')} required value={partnerName} maxLength={160} onChange={(event) => setPartnerName(event.target.value)} />
      </div>
      <TextAreaField label={t('highEnd.backoffice.inspection.summary')} rows={2} value={summary} maxLength={1000} onChange={(event) => setSummary(event.target.value)} />
      <TextAreaField label={t('highEnd.backoffice.inspection.items')} rows={5} value={items} onChange={(event) => setItems(event.target.value)} />
      <Button type="submit" loading={record.isPending}>
        {t('highEnd.backoffice.inspection.save')}
      </Button>
      <ErrorAlert error={record.error} />
    </form>
  );
}

function PendingDocuments() {
  const { t } = useTranslation();
  const list = useHighEndSegments({ collection: 'PENDING' });
  const [open, setOpen] = useState<string | null>(null);
  if (list.isLoading) return <Loading />;
  return (
    <>
      <h2>{t('highEnd.backoffice.documents.title')}</h2>
      <ErrorAlert error={list.error} />
      {list.data && list.data.items.length === 0 ? <EmptyState>{t('highEnd.backoffice.documents.empty')}</EmptyState> : null}
      <ul className="m-bo-he__list">
        {list.data?.items.map((item) => (
          <li key={item.listingId}>
            <span>
              <strong>{item.name}</strong> {item.publicCode ? '· ' + item.publicCode : ''}
            </span>
            <Button variant="secondary" onClick={() => setOpen(item.listingId)}>
              {t('highEnd.backoffice.open')}
            </Button>
          </li>
        ))}
      </ul>
      {open ? <SegmentDialog listingId={open} onClose={() => setOpen(null)} /> : null}
    </>
  );
}

function Deposits({ isAdmin }: { isAdmin: boolean }) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const [status, setStatus] = useState<ReservationStatus | ''>('');
  const [page, setPage] = useState(0);
  const [deciding, setDeciding] = useState<{ reservation: HighEndReservation; decision: 'refund' | 'apply' } | null>(null);
  const list = useHighEndReservations(status || null, page);
  return (
    <>
      <SelectField
        label={t('highEnd.backoffice.deposits.title')}
        placeholder={t('highEnd.backoffice.filter.all')}
        options={RESERVATION_STATUSES.map((value) => ({ value, label: t('highEnd.backoffice.deposits.status.' + value) }))}
        value={status}
        onChange={(event) => {
          setStatus(event.target.value as ReservationStatus | '');
          setPage(0);
        }}
      />
      {list.isLoading ? <Loading /> : null}
      <ErrorAlert error={list.error} />
      {list.data && list.data.items.length === 0 ? <EmptyState>{t('highEnd.backoffice.deposits.empty')}</EmptyState> : null}
      {list.data && list.data.items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <tbody>
              {list.data.items.map((item) => (
                <tr key={item.id}>
                  <td>
                    <strong>{item.listingName}</strong>
                    <br />
                    <small>{item.publicCode}</small>
                  </td>
                  <td>{format.price(item.amount, item.currency)}</td>
                  <td>
                    {t('highEnd.backoffice.deposits.status.' + item.status)}
                    {item.reservedUntil ? (
                      <>
                        <br />
                        <small>{t('highEnd.backoffice.deposits.until', { date: format.dateTime(item.reservedUntil) })}</small>
                      </>
                    ) : null}
                    {item.decisionReason ? (
                      <>
                        <br />
                        <small>{item.decisionReason}</small>
                      </>
                    ) : null}
                  </td>
                  <td>
                    {isAdmin && (item.status === 'ACTIVE' || item.status === 'EXPIRED') ? (
                      <div className="m-actions">
                        <Button variant="secondary" onClick={() => setDeciding({ reservation: item, decision: 'refund' })}>
                          {t('highEnd.backoffice.deposits.refund')}
                        </Button>
                        <Button variant="secondary" onClick={() => setDeciding({ reservation: item, decision: 'apply' })}>
                          {t('highEnd.backoffice.deposits.apply')}
                        </Button>
                      </div>
                    ) : null}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
      {list.data ? <Pagination page={page} size={20} total={list.data.total} onChange={setPage} /> : null}
      {deciding ? <DepositDialog {...deciding} onClose={() => setDeciding(null)} /> : null}
    </>
  );
}

function DepositDialog({
  reservation,
  decision,
  onClose,
}: {
  reservation: HighEndReservation;
  decision: 'refund' | 'apply';
  onClose: () => void;
}) {
  const { t } = useTranslation();
  const decide = useDecideDeposit();
  const [reason, setReason] = useState('');
  return (
    <Dialog
      open
      title={t('highEnd.backoffice.deposits.' + decision)}
      onClose={onClose}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            {t('common.cancel')}
          </Button>
          <Button
            disabled={!reason.trim()}
            loading={decide.isPending}
            onClick={() =>
              decide.mutate({ reservationId: reservation.id, decision, reason: reason.trim() }, { onSuccess: onClose })
            }
          >
            {t('highEnd.backoffice.deposits.' + decision)}
          </Button>
        </>
      }
    >
      <p>
        {reservation.listingName} · {reservation.publicCode}
      </p>
      <TextAreaField
        label={t('highEnd.backoffice.deposits.reason')}
        required
        rows={3}
        value={reason}
        maxLength={500}
        onChange={(event) => setReason(event.target.value)}
      />
      <ErrorAlert error={decide.error} />
    </Dialog>
  );
}

function Advisor() {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const [status, setStatus] = useState<AdvisorRequestStatus>('OPEN');
  const [page, setPage] = useState(0);
  const list = useAdvisorRequests(status, page);
  const handle = useHandleAdvisorRequest();
  return (
    <>
      <Alert tone="info">{t('highEnd.backoffice.advisor.assistedSale')}</Alert>
      <SelectField
        label={t('highEnd.backoffice.advisor.title')}
        options={ADVISOR_REQUEST_STATUSES.map((value) => ({ value, label: t('highEnd.backoffice.advisor.status.' + value) }))}
        value={status}
        onChange={(event) => {
          setStatus(event.target.value as AdvisorRequestStatus);
          setPage(0);
        }}
      />
      {list.isLoading ? <Loading /> : null}
      <ErrorAlert error={list.error ?? handle.error} />
      {list.data && list.data.items.length === 0 ? <EmptyState>{t('highEnd.backoffice.advisor.empty')}</EmptyState> : null}
      <ul className="m-bo-he__list">
        {list.data?.items.map((item) => (
          <li key={item.id}>
            <span>
              <strong>{t('highEnd.backoffice.advisor.kind.' + item.kind)}</strong> · {item.listingName} ·{' '}
              {item.publicCode} · {format.dateTime(item.createdAt)}
              {item.message ? (
                <>
                  <br />
                  <small>{item.message}</small>
                </>
              ) : null}
            </span>
            {item.status === 'OPEN' ? (
              <span className="m-actions">
                <Button variant="secondary" loading={handle.isPending} onClick={() => handle.mutate({ requestId: item.id, status: 'CONTACTED', note: null })}>
                  {t('highEnd.backoffice.advisor.contacted')}
                </Button>
                <Button variant="secondary" loading={handle.isPending} onClick={() => handle.mutate({ requestId: item.id, status: 'CLOSED', note: null })}>
                  {t('highEnd.backoffice.advisor.close')}
                </Button>
              </span>
            ) : (
              <small>{t('highEnd.backoffice.advisor.status.' + item.status)}</small>
            )}
          </li>
        ))}
      </ul>
      {list.data ? <Pagination page={page} size={20} total={list.data.total} onChange={setPage} /> : null}
    </>
  );
}

interface RulesDraft {
  premiumMakes: string;
  modelRules: string;
  versionKeywords: string;
  priceRuleEnabled: boolean;
  priceThresholdCrc: string;
  collectionMinAgeYears: string;
  depositAmountCrc: string;
  depositAmountUsd: string;
  reservationDays: string;
  inspectionValidDays: string;
  legalNote: string;
}

function draftOf(rules: HighEndRules): RulesDraft {
  return {
    premiumMakes: rules.premiumMakes.join('\n'),
    modelRules: rules.modelRules.join('\n'),
    versionKeywords: rules.versionKeywords.join('\n'),
    priceRuleEnabled: rules.priceRuleEnabled,
    priceThresholdCrc: String(rules.priceThresholdCrc),
    collectionMinAgeYears: String(rules.collectionMinAgeYears),
    depositAmountCrc: String(rules.depositAmountCrc),
    depositAmountUsd: String(rules.depositAmountUsd),
    reservationDays: String(rules.reservationDays),
    inspectionValidDays: String(rules.inspectionValidDays),
    legalNote: rules.legalNote ?? '',
  };
}

function Rules({ isAdmin }: { isAdmin: boolean }) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const rules = useHighEndRules();
  const update = useUpdateHighEndRules();
  const [draft, setDraft] = useState<RulesDraft | null>(null);
  useEffect(() => {
    if (rules.data) setDraft(draftOf(rules.data));
  }, [rules.data]);
  if (rules.isLoading || !draft) return rules.error ? <ErrorAlert error={rules.error} /> : <Loading />;
  const set = (patch: Partial<RulesDraft>) => setDraft((current) => (current ? { ...current, ...patch } : current));
  const num = (value: string) => Number(value.replace(/[^\d.]/g, '')) || 0;
  return (
    <form
      className="m-bo-he__form"
      onSubmit={(event) => {
        event.preventDefault();
        update.mutate({
          premiumMakes: parseRuleList(draft.premiumMakes),
          modelRules: parseRuleList(draft.modelRules),
          versionKeywords: parseRuleList(draft.versionKeywords),
          priceRuleEnabled: draft.priceRuleEnabled,
          priceThresholdCrc: num(draft.priceThresholdCrc),
          collectionMinAgeYears: num(draft.collectionMinAgeYears),
          depositAmountCrc: num(draft.depositAmountCrc),
          depositAmountUsd: num(draft.depositAmountUsd),
          reservationDays: num(draft.reservationDays),
          inspectionValidDays: num(draft.inspectionValidDays),
          legalNote: draft.legalNote.trim() || null,
        });
      }}
    >
      <h2>{t('highEnd.backoffice.rules.title')}</h2>
      <p>{t('highEnd.backoffice.rules.intro')}</p>
      <fieldset disabled={!isAdmin} className="m-bo-he__fieldset">
        <div className="m-bo-he__grid m-bo-he__grid--3">
          <TextAreaField label={t('highEnd.backoffice.rules.premiumMakes')} rows={10} value={draft.premiumMakes} onChange={(event) => set({ premiumMakes: event.target.value })} />
          <TextAreaField label={t('highEnd.backoffice.rules.modelRules')} rows={10} value={draft.modelRules} onChange={(event) => set({ modelRules: event.target.value })} />
          <TextAreaField label={t('highEnd.backoffice.rules.versionKeywords')} rows={10} value={draft.versionKeywords} onChange={(event) => set({ versionKeywords: event.target.value })} />
        </div>
        <CheckboxField label={t('highEnd.backoffice.rules.priceRuleEnabled')} checked={draft.priceRuleEnabled} onChange={(event) => set({ priceRuleEnabled: event.target.checked })} />
        <div className="m-bo-he__grid">
          <TextField
            label={t('highEnd.backoffice.rules.priceThresholdCrc')}
            inputMode="numeric"
            value={draft.priceThresholdCrc}
            hint={rules.data?.usdCrcRate ? t('highEnd.backoffice.rules.usdRate', { rate: rules.data.usdCrcRate }) : undefined}
            onChange={(event) => set({ priceThresholdCrc: event.target.value })}
          />
          <TextField label={t('highEnd.backoffice.rules.collectionMinAgeYears')} inputMode="numeric" value={draft.collectionMinAgeYears} onChange={(event) => set({ collectionMinAgeYears: event.target.value })} />
          <TextField label={t('highEnd.backoffice.rules.depositAmountCrc')} inputMode="numeric" value={draft.depositAmountCrc} onChange={(event) => set({ depositAmountCrc: event.target.value })} />
          <TextField label={t('highEnd.backoffice.rules.depositAmountUsd')} inputMode="numeric" value={draft.depositAmountUsd} onChange={(event) => set({ depositAmountUsd: event.target.value })} />
          <TextField label={t('highEnd.backoffice.rules.reservationDays')} inputMode="numeric" value={draft.reservationDays} onChange={(event) => set({ reservationDays: event.target.value })} />
          <TextField label={t('highEnd.backoffice.rules.inspectionValidDays')} inputMode="numeric" value={draft.inspectionValidDays} onChange={(event) => set({ inspectionValidDays: event.target.value })} />
        </div>
        <TextAreaField label={t('highEnd.backoffice.rules.legalNote')} rows={3} maxLength={1000} value={draft.legalNote} onChange={(event) => set({ legalNote: event.target.value })} />
        {isAdmin ? (
          <Button type="submit" loading={update.isPending}>
            {t('highEnd.backoffice.rules.save')}
          </Button>
        ) : null}
      </fieldset>
      {update.isSuccess ? <Alert tone="success">{t('highEnd.backoffice.rules.saved')}</Alert> : null}
      <ErrorAlert error={update.error} />
      {rules.data?.updatedAt ? (
        <p className="m-field__hint">
          {t('highEnd.backoffice.rules.updated', { date: format.dateTime(rules.data.updatedAt), by: rules.data.updatedBy ?? '' })}
        </p>
      ) : null}
    </form>
  );
}

export function HighEndAdminPage({ isAdmin }: { isAdmin: boolean }) {
  const { t } = useTranslation();
  const [params, setParams] = useSearchParams();
  const tab: Tab = (TABS as readonly string[]).includes(params.get('tab') ?? '') ? (params.get('tab') as Tab) : 'segments';
  return (
    <>
      <PageTitle>{t('highEnd.backoffice.title')}</PageTitle>
      <nav className="m-tabs" role="tablist">
        {TABS.map((item) => (
          <button
            key={item}
            type="button"
            role="tab"
            aria-selected={tab === item}
            className={'m-tab' + (tab === item ? ' m-tab--on' : '')}
            onClick={() => setParams({ tab: item })}
          >
            {t('highEnd.backoffice.tabs.' + item)}
          </button>
        ))}
      </nav>
      <div className="m-bo-he">
        {tab === 'segments' ? <Segments /> : null}
        {tab === 'documents' ? <PendingDocuments /> : null}
        {tab === 'deposits' ? <Deposits isAdmin={isAdmin} /> : null}
        {tab === 'advisor' ? <Advisor /> : null}
        {tab === 'rules' ? <Rules isAdmin={isAdmin} /> : null}
      </div>
    </>
  );
}

