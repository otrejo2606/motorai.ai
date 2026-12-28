import { useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  DTC_SEVERITIES,
  OBD_PROTOCOLS,
  useAdminCatalogMakes,
  useDtcCodes,
  useDtcSources,
  useUpdateDtcCode,
  type DtcCodeView,
  type DtcSeverity,
  type ObdProtocol,
} from '@motoria/api';
import {
  Badge,
  Button,
  Card,
  CheckboxField,
  ComboboxField,
  EmptyState,
  ErrorAlert,
  Loading,
  ObdSeverityBadge,
  PageTitle,
  Pagination,
  SelectField,
  TextField,
  useEnumOptions,
} from '@motoria/ui';
import { DtcImportDialog } from './DtcImportDialog';

const GENERIC = '-';

/**
 * Catalogo de codigos de falla OBD (add-lectura-obd): cuelga de la marca del catalogo de vehiculos (OBD-I y OBD-II
 * del fabricante) mas los genericos OBD-II. Filtros por marca, protocolo, fuente y texto; edicion puntual de la
 * descripcion y la gravedad (nada se borra: se desactiva) e importacion por CSV, solo ADMIN.
 */
export function DtcCodesPage() {
  const { t } = useTranslation();
  const [params, setParams] = useSearchParams();
  const make = params.get('make') ?? '';
  const [q, setQ] = useState('');
  const [protocol, setProtocol] = useState<ObdProtocol | ''>('');
  const [source, setSource] = useState('');
  const [activeOnly, setActiveOnly] = useState(true);
  const [page, setPage] = useState(0);
  const [importOpen, setImportOpen] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const makes = useAdminCatalogMakes(false);
  const sources = useDtcSources();
  const codes = useDtcCodes({ q, make, protocol, source, active: activeOnly ? true : undefined, page });
  const protocolOptions = useEnumOptions(OBD_PROTOCOLS, 'obd.protocol');

  const setMake = (value: string) => {
    const next = new URLSearchParams(params);
    if (value) next.set('make', value);
    else next.delete('make');
    setParams(next, { replace: true });
    setPage(0);
  };

  const makeOptions = [
    { value: GENERIC, label: t('obdCatalog.genericOnly') },
    ...(makes.data ?? []).map((item) => ({ value: item.code, label: item.name })),
  ];

  return (
    <>
      <PageTitle subtitle={t('obdCatalog.subtitle')}>{t('obdCatalog.title')}</PageTitle>
      {notice ? (
        <p role="status" className="m-text-muted">
          {notice}
        </p>
      ) : null}
      <div className="m-actions">
        <Button onClick={() => setImportOpen(true)}>{t('obdCatalog.import.open')}</Button>
      </div>
      <div className="m-form-grid">
        <TextField
          label={t('obdCatalog.search')}
          value={q}
          maxLength={60}
          onChange={(event) => {
            setQ(event.target.value);
            setPage(0);
          }}
        />
        <ComboboxField
          label={t('obdCatalog.make')}
          placeholder={t('obdCatalog.allMakes')}
          options={makeOptions}
          value={make}
          onChange={(event) => setMake(event.target.value)}
        />
        <SelectField
          label={t('obdCatalog.protocol')}
          placeholder={t('obdCatalog.allProtocols')}
          options={protocolOptions}
          value={protocol}
          onChange={(event) => {
            setProtocol(event.target.value as ObdProtocol | '');
            setPage(0);
          }}
        />
        <ComboboxField
          label={t('obdCatalog.source')}
          placeholder={t('obdCatalog.allSources')}
          options={(sources.data ?? []).map((value) => ({ value, label: value }))}
          value={source}
          onChange={(event) => {
            setSource(event.target.value);
            setPage(0);
          }}
        />
      </div>
      <CheckboxField label={t('obdCatalog.activeOnly')} checked={activeOnly} onChange={(event) => setActiveOnly(event.target.checked)} />
      <ErrorAlert error={codes.error ?? makes.error} />
      {codes.isLoading ? <Loading /> : null}
      {codes.data ? (
        <Card title={t('obdCatalog.results', { count: codes.data.total })}>
          {codes.data.items.length === 0 ? <EmptyState>{t('obdCatalog.empty')}</EmptyState> : <DtcTable rows={codes.data.items} onNotice={setNotice} />}
          <Pagination page={codes.data.page} size={codes.data.size} total={codes.data.total} onChange={setPage} />
        </Card>
      ) : null}
      <DtcImportDialog
        open={importOpen}
        onClose={() => setImportOpen(false)}
        onDone={(message) => {
          setImportOpen(false);
          setNotice(message);
        }}
      />
    </>
  );
}

function DtcTable({ rows, onNotice }: { rows: DtcCodeView[]; onNotice: (message: string) => void }) {
  const { t } = useTranslation();
  const update = useUpdateDtcCode();
  const severityOptions = useEnumOptions(DTC_SEVERITIES, 'obd.severity');
  const [editing, setEditing] = useState<string | null>(null);
  const [description, setDescription] = useState('');
  const [severity, setSeverity] = useState<DtcSeverity | ''>('');

  const save = (row: DtcCodeView, active: boolean) =>
    update.mutate(
      { id: row.id, body: { description: description.trim() || row.description, severity: severity || null, active } },
      {
        onSuccess: () => {
          setEditing(null);
          onNotice(t('obdCatalog.saved', { code: row.code }));
        },
      },
    );

  return (
    <>
      <ErrorAlert error={update.error} />
      <div className="m-table-wrap">
        <table className="m-table">
          <thead>
            <tr>
              <th scope="col">{t('obd.table.code')}</th>
              <th scope="col">{t('obdCatalog.protocol')}</th>
              <th scope="col">{t('obdCatalog.make')}</th>
              <th scope="col">{t('obdCatalog.years')}</th>
              <th scope="col">{t('obd.table.system')}</th>
              <th scope="col">{t('obd.table.description')}</th>
              <th scope="col">{t('obd.table.severity')}</th>
              <th scope="col">{t('obdCatalog.source')}</th>
              <th scope="col">{t('backoffice.columns.actions')}</th>
            </tr>
          </thead>
          <tbody>
            {rows.map((row) => (
              <tr key={row.id}>
                <td>
                  <code>{row.code}</code>
                </td>
                <td>{t('obd.protocol.' + row.protocol)}</td>
                <td>{row.makeCode ? row.makeName ?? row.makeCode : t('obdCatalog.generic')}</td>
                <td>
                  {row.yearFrom || row.yearTo ? (row.yearFrom ?? '…') + '–' + (row.yearTo ?? '…') : t('obdCatalog.allYears')}
                </td>
                <td>{row.system ? t('obd.system.' + row.system) : '-'}</td>
                <td>
                  {editing === row.id ? (
                    <TextField
                      label={t('obd.table.description')}
                      maxLength={300}
                      value={description}
                      onChange={(event) => setDescription(event.target.value)}
                    />
                  ) : (
                    row.description
                  )}
                </td>
                <td>
                  {editing === row.id ? (
                    <SelectField
                      label={t('obd.table.severity')}
                      placeholder={t('obdCatalog.severityByRule')}
                      options={severityOptions}
                      value={severity}
                      onChange={(event) => setSeverity(event.target.value as DtcSeverity | '')}
                    />
                  ) : row.severity ? (
                    <ObdSeverityBadge severity={row.severity} />
                  ) : (
                    <span className="m-text-muted">{t('obdCatalog.severityByRule')}</span>
                  )}
                </td>
                <td>
                  {row.source}{' '}
                  {!row.active ? <Badge tone="neutral">{t('obdCatalog.inactive')}</Badge> : null}
                </td>
                <td>
                  <div className="m-actions">
                    {editing === row.id ? (
                      <>
                        <Button loading={update.isPending} disabled={description.trim() === ''} onClick={() => save(row, row.active)}>
                          {t('common.save')}
                        </Button>
                        <Button variant="secondary" onClick={() => setEditing(null)}>
                          {t('obdCatalog.cancel')}
                        </Button>
                      </>
                    ) : (
                      <>
                        <Button
                          variant="secondary"
                          onClick={() => {
                            setEditing(row.id);
                            setDescription(row.description);
                            setSeverity(row.severity ?? '');
                          }}
                        >
                          {t('obdCatalog.edit')}
                        </Button>
                        <Button
                          variant="secondary"
                          loading={update.isPending && update.variables?.id === row.id}
                          onClick={() =>
                            update.mutate(
                              { id: row.id, body: { description: row.description, severity: row.severity, active: !row.active } },
                              { onSuccess: () => onNotice(t('obdCatalog.saved', { code: row.code })) },
                            )
                          }
                        >
                          {row.active ? t('obdCatalog.deactivate') : t('obdCatalog.reactivate')}
                        </Button>
                      </>
                    )}
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </>
  );
}
