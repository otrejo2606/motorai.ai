import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  CATALOG_PENDING_STATUSES,
  CATALOG_VEHICLE_TYPES,
  useCatalogPending,
  useCatalogPendingListings,
  useDecideCatalogPending,
  type CatalogDecision,
  type CatalogPending,
  type CatalogPendingStatus,
  type CatalogVehicleType,
} from '@motoria/api';
import {
  Badge,
  Button,
  Card,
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
import { appConfig } from '../config';

/**
 * Bandeja de nombres pendientes del catalogo (add-catalogo-vehiculos, design D5): marcas, modelos y versiones que el
 * registro o el vendedor escribieron y no estan en el catalogo. El ADMIN aprueba (crea la entrada), asocia a una
 * existente o rechaza; cada decision guarda quien y cuando. Se ve el uso: cuantos y cuales anuncios usan el nombre.
 */
export function CatalogPendingPage() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const [status, setStatus] = useState<CatalogPendingStatus>('PENDING');
  const [page, setPage] = useState(0);
  const [selected, setSelected] = useState<CatalogPending | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const pending = useCatalogPending(status, page);
  const statusOptions = useEnumOptions(CATALOG_PENDING_STATUSES, 'catalog.pendingStatus');
  const items = pending.data?.items ?? [];

  return (
    <>
      <PageTitle subtitle={t('catalog.pending.subtitle')}>{t('catalog.pending.title')}</PageTitle>
      {notice ? (
        <p role="status" className="m-text-muted">
          {notice}
        </p>
      ) : null}
      <SelectField
        label={t('backoffice.columns.status')}
        options={statusOptions}
        value={status}
        onChange={(event) => {
          setStatus(event.target.value as CatalogPendingStatus);
          setPage(0);
          setSelected(null);
        }}
      />
      {pending.isLoading ? <Loading /> : null}
      <ErrorAlert error={pending.error} />
      {pending.data && items.length === 0 ? <EmptyState>{t('catalog.pending.empty')}</EmptyState> : null}
      {items.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <caption className="m-visually-hidden">{t('catalog.pending.title')}</caption>
            <thead>
              <tr>
                <th scope="col">{t('catalog.fields.level')}</th>
                <th scope="col">{t('catalog.pending.rawText')}</th>
                <th scope="col">{t('catalog.pending.proposedCode')}</th>
                <th scope="col">{t('catalog.fields.year')}</th>
                <th scope="col">{t('catalog.fields.origin')}</th>
                <th scope="col">{t('catalog.pending.usage')}</th>
                <th scope="col">{t('backoffice.columns.status')}</th>
                <th scope="col">{t('backoffice.columns.actions')}</th>
              </tr>
            </thead>
            <tbody>
              {items.map((item) => (
                <tr key={item.id}>
                  <td>{t('catalog.pendingLevel.' + item.level)}</td>
                  <td>
                    {item.rawText}
                    {item.parentCode ? <div className="m-text-muted">{item.parentCode}</div> : null}
                  </td>
                  <td>
                    <code>{item.proposedCode}</code>
                    {item.suggestedCode ? (
                      <div className="m-text-muted">{t('catalog.pending.suggested', { code: item.suggestedCode })}</div>
                    ) : null}
                  </td>
                  <td>{item.modelYear ?? '—'}</td>
                  <td>{t('catalog.pendingOrigin.' + item.origin)}</td>
                  <td>{t('catalog.pending.listings', { count: item.listingCount })}</td>
                  <td>
                    <Badge tone={item.status === 'PENDING' ? 'warning' : item.status === 'REJECTED' ? 'neutral' : 'success'}>
                      {t('catalog.pendingStatus.' + item.status)}
                    </Badge>
                    {item.decidedBy ? (
                      <div className="m-text-muted">
                        {t('catalog.pending.decidedBy', { by: item.decidedBy, date: format.date(item.decidedAt) })}
                        {item.resolvedCode ? ' → ' + item.resolvedCode : ''}
                      </div>
                    ) : null}
                  </td>
                  <td>
                    <Button variant="secondary" onClick={() => setSelected(item)}>
                      {item.status === 'PENDING' ? t('catalog.pending.decide') : t('catalog.pending.view')}
                    </Button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
      {pending.data && items.length > 0 ? (
        <Pagination page={pending.data.page} size={pending.data.size} total={pending.data.total} onChange={setPage} />
      ) : null}
      {selected ? (
        <DecisionCard
          key={selected.id}
          pending={selected}
          onDone={(message) => {
            setSelected(null);
            if (message) setNotice(message);
          }}
        />
      ) : null}
    </>
  );
}

function DecisionCard({ pending, onDone }: { pending: CatalogPending; onDone: (message: string | null) => void }) {
  const { t } = useTranslation();
  const decide = useDecideCatalogPending();
  const listings = useCatalogPendingListings(pending.id);
  const [decision, setDecision] = useState<CatalogDecision>('APPROVED');
  const [code, setCode] = useState(pending.suggestedCode ?? '');
  const [name, setName] = useState(pending.rawText);
  const [vehicleType, setVehicleType] = useState<CatalogVehicleType>('AUTOMOVIL');
  const [yearFrom, setYearFrom] = useState(pending.modelYear ? String(pending.modelYear) : '');
  const [note, setNote] = useState('');
  const open = pending.status === 'PENDING';
  const decisionOptions = [
    { value: 'APPROVED', label: t('catalog.decision.APPROVED') },
    { value: 'MAPPED', label: t('catalog.decision.MAPPED') },
    { value: 'REJECTED', label: t('catalog.decision.REJECTED') },
  ];
  const typeOptions = CATALOG_VEHICLE_TYPES.map((type) => ({ value: type, label: t('catalog.vehicleType.' + type) }));
  const year = yearFrom.trim() === '' ? undefined : Number(yearFrom.trim());

  return (
    <Card title={t('catalog.pending.decisionTitle', { text: pending.rawText })}>
      <p className="m-field__hint">{t('catalog.pending.decisionBody')}</p>
      <h3>{t('catalog.pending.usage')}</h3>
      {listings.isLoading ? <Loading /> : null}
      <ErrorAlert error={listings.error} />
      {listings.data && listings.data.length === 0 ? <p>{t('catalog.pending.noListings')}</p> : null}
      {listings.data && listings.data.length > 0 ? (
        <ul>
          {listings.data.map((id) => (
            <li key={id}>
              <code>{id}</code>
            </li>
          ))}
        </ul>
      ) : null}
      {open ? (
        <>
          <div className="m-form-grid">
            <SelectField
              label={t('catalog.pending.decision')}
              options={decisionOptions}
              value={decision}
              onChange={(event) => setDecision(event.target.value as CatalogDecision)}
            />
            {decision === 'MAPPED' ? (
              <TextField
                label={t('catalog.pending.mapTo')}
                hint={t('catalog.pending.mapToHint')}
                maxLength={160}
                value={code}
                onChange={(event) => setCode(event.target.value.toUpperCase())}
              />
            ) : null}
            {decision === 'APPROVED' ? (
              <TextField
                label={t('catalog.fields.name')}
                hint={t('catalog.pending.nameHint')}
                maxLength={120}
                value={name}
                onChange={(event) => setName(event.target.value)}
              />
            ) : null}
            {decision === 'APPROVED' && pending.level !== 'VERSION' ? (
              <SelectField
                label={t('catalog.fields.vehicleType')}
                options={typeOptions}
                value={vehicleType}
                onChange={(event) => setVehicleType(event.target.value as CatalogVehicleType)}
              />
            ) : null}
            {decision === 'APPROVED' && pending.level === 'VERSION' ? (
              <TextField
                label={t('catalog.fields.yearFrom')}
                inputMode="numeric"
                maxLength={4}
                value={yearFrom}
                onChange={(event) => setYearFrom(event.target.value)}
              />
            ) : null}
            <TextField
              label={t('catalog.pending.note')}
              maxLength={500}
              value={note}
              onChange={(event) => setNote(event.target.value)}
            />
          </div>
          <ErrorAlert error={decide.error} />
          <div className="m-actions">
            <Button
              loading={decide.isPending}
              disabled={decision === 'MAPPED' && code.trim() === ''}
              onClick={() =>
                decide.mutate(
                  {
                    id: pending.id,
                    body: {
                      decision,
                      code: decision === 'MAPPED' ? code.trim() : undefined,
                      name: decision === 'APPROVED' ? name.trim() || undefined : undefined,
                      vehicleType: decision === 'APPROVED' && pending.level !== 'VERSION' ? vehicleType : undefined,
                      yearFrom: decision === 'APPROVED' && pending.level === 'VERSION' ? year : undefined,
                      note: note.trim() || undefined,
                    },
                  },
                  { onSuccess: () => onDone(t('catalog.pending.decided')) },
                )
              }
            >
              {t('catalog.pending.confirm')}
            </Button>
            <Button variant="secondary" onClick={() => onDone(null)}>
              {t('catalog.admin.cancel')}
            </Button>
          </div>
        </>
      ) : (
        <div className="m-actions">
          <Button variant="secondary" onClick={() => onDone(null)}>
            {t('catalog.admin.cancel')}
          </Button>
        </div>
      )}
    </Card>
  );
}
