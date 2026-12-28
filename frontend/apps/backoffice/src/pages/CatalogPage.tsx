import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  CATALOG_CSV_HEADER,
  CATALOG_DRIVE_TYPES,
  CATALOG_FUEL_TYPES,
  CATALOG_TRANSMISSIONS,
  CATALOG_VEHICLE_TYPES,
  useAdminCatalogMakes,
  useAdminCatalogModels,
  useAdminCatalogVersions,
  useCreateCatalogMake,
  useCreateCatalogModel,
  useCreateCatalogVersion,
  useImportCatalogVersions,
  useRenameCatalogEntry,
  useSetCatalogEntryActive,
  type CatalogImportReport,
  type CatalogLevel,
  type CatalogMake,
  type CatalogSource,
  type CatalogVehicleType,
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
  PageTitle,
  SelectField,
  TextAreaField,
  TextField,
} from '@motoria/ui';
import { parseAmount } from '../forms/amounts';
import { MakeLogoCell } from './MakeLogoCell';

/**
 * Catalogo de marcas, modelos y versiones (add-catalogo-vehiculos, design D7). Solo ADMIN: crear, cambiar el nombre (el
 * codigo no cambia), desactivar o reactivar (nada se borra) e importar versiones por CSV con informe por linea. Los
 * nombres de marca y modelo no se traducen.
 */

interface Row {
  code: string;
  name: string;
  detail: string;
  source: CatalogSource;
  active: boolean;
  /** add-logos-marcas: solo en las marcas, para la columna del logo. */
  make?: CatalogMake;
}

/** Entero opcional leido sin quitar caracteres: undefined si esta vacio, null si no es un entero valido. */
function integerOf(value: string): number | undefined | null {
  const read = parseAmount(value, { decimals: false });
  if (read === null) return undefined;
  return read.ok ? read.value : null;
}

export function CatalogPage() {
  const { t } = useTranslation();
  const [activeOnly, setActiveOnly] = useState(false);
  const [make, setMake] = useState<string | null>(null);
  const [model, setModel] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const makes = useAdminCatalogMakes(activeOnly);
  const models = useAdminCatalogModels(make, activeOnly);
  const versions = useAdminCatalogVersions(model, activeOnly);

  const makeRows: Row[] = (makes.data ?? []).map((item) => ({
    code: item.code,
    name: item.name,
    detail: item.vehicleTypes.map((type) => t('catalog.vehicleType.' + type)).join(', '),
    source: item.source,
    active: item.active,
    make: item,
  }));
  const modelRows: Row[] = (models.data ?? []).map((item) => ({
    code: item.code,
    name: item.name,
    detail: item.vehicleType ? t('catalog.vehicleType.' + item.vehicleType) : '',
    source: item.source,
    active: item.active,
  }));
  const versionRows: Row[] = (versions.data ?? []).map((item) => ({
    code: item.code,
    name: item.name,
    detail: item.yearFrom + (item.yearTo !== null ? '-' + item.yearTo : '+'),
    source: item.source,
    active: item.active,
  }));

  return (
    <>
      <PageTitle subtitle={t('catalog.admin.subtitle')}>{t('catalog.admin.title')}</PageTitle>
      {notice ? (
        <p role="status" className="m-text-muted">
          {notice}
        </p>
      ) : null}
      <CheckboxField
        label={t('catalog.admin.activeOnly')}
        checked={activeOnly}
        onChange={(event) => setActiveOnly(event.target.checked)}
      />
      <div className="m-form-grid">
        <ComboboxField
          label={t('catalog.fields.make')}
          placeholder={t('combobox.placeholder')}
          options={makeRows.map((row) => ({ value: row.code, label: row.name }))}
          value={make ?? ''}
          onChange={(event) => {
            setMake(event.target.value || null);
            setModel(null);
          }}
        />
        <ComboboxField
          label={t('catalog.fields.model')}
          placeholder={t('combobox.placeholder')}
          options={modelRows.map((row) => ({ value: row.code, label: row.name }))}
          value={model ?? ''}
          disabled={!make}
          disabledHint={t('combobox.makeFirst')}
          onChange={(event) => setModel(event.target.value || null)}
        />
      </div>
      {makes.isLoading ? <Loading /> : null}
      <ErrorAlert error={makes.error ?? models.error ?? versions.error} />

      <EntryTable level="makes" title={t('catalog.admin.makes')} rows={makeRows} onNotice={setNotice} />
      <NewMakeForm onNotice={setNotice} />
      {make ? (
        <>
          {/* key: al cambiar de marca o de modelo los formularios empiezan de cero; nada pendiente pasa a otro contexto. */}
          <EntryTable
            key={'models-' + make}
            level="models"
            title={t('catalog.admin.modelsOf', { make })}
            rows={modelRows}
            onNotice={setNotice}
          />
          <NewModelForm key={make} makeCode={make} onNotice={setNotice} />
        </>
      ) : null}
      {model ? (
        <>
          <EntryTable
            key={'versions-' + model}
            level="versions"
            title={t('catalog.admin.versionsOf', { model })}
            rows={versionRows}
            onNotice={setNotice}
          />
          <NewVersionForm key={model} modelCode={model} onNotice={setNotice} />
        </>
      ) : null}
      <ImportVersionsForm onNotice={setNotice} />
    </>
  );
}

function EntryTable({
  level,
  title,
  rows,
  onNotice,
}: {
  level: CatalogLevel;
  title: string;
  rows: Row[];
  onNotice: (notice: string) => void;
}) {
  const { t } = useTranslation();
  const rename = useRenameCatalogEntry();
  const setActive = useSetCatalogEntryActive();
  const [editing, setEditing] = useState<string | null>(null);
  const [name, setName] = useState('');

  return (
    <Card title={title}>
      <ErrorAlert error={rename.error ?? setActive.error} />
      {level === 'makes' ? <p className="m-field__hint">{t('catalog.logo.hint')}</p> : null}
      {rows.length === 0 ? <EmptyState>{t('catalog.admin.empty')}</EmptyState> : null}
      {rows.length > 0 ? (
        <div className="m-table-wrap">
          <table className="m-table">
            <caption className="m-visually-hidden">{title}</caption>
            <thead>
              <tr>
                <th scope="col">{t('catalog.fields.code')}</th>
                <th scope="col">{t('catalog.fields.name')}</th>
                {level === 'makes' ? <th scope="col">{t('catalog.logo.column')}</th> : null}
                <th scope="col">{t('catalog.fields.detail')}</th>
                <th scope="col">{t('catalog.fields.source')}</th>
                <th scope="col">{t('backoffice.columns.status')}</th>
                <th scope="col">{t('backoffice.columns.actions')}</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((row) => (
                <tr key={row.code}>
                  <td>
                    <code>{row.code}</code>
                  </td>
                  <td>
                    {editing === row.code ? (
                      <TextField
                        label={t('catalog.admin.newName')}
                        maxLength={120}
                        value={name}
                        onChange={(event) => setName(event.target.value)}
                      />
                    ) : (
                      row.name
                    )}
                  </td>
                  {level === 'makes' ? (
                    <td>{row.make ? <MakeLogoCell make={row.make} onNotice={onNotice} /> : null}</td>
                  ) : null}
                  <td>{row.detail}</td>
                  <td>{t('catalog.source.' + row.source)}</td>
                  <td>
                    <Badge tone={row.active ? 'success' : 'neutral'}>
                      {row.active ? t('catalog.admin.active') : t('catalog.admin.inactive')}
                    </Badge>
                  </td>
                  <td>
                    <div className="m-actions">
                      {editing === row.code ? (
                        <>
                          <Button
                            loading={rename.isPending}
                            disabled={name.trim() === ''}
                            onClick={() =>
                              rename.mutate(
                                { level, code: row.code, name: name.trim() },
                                {
                                  onSuccess: () => {
                                    setEditing(null);
                                    onNotice(t('catalog.admin.renamed'));
                                  },
                                },
                              )
                            }
                          >
                            {t('common.save')}
                          </Button>
                          <Button variant="secondary" onClick={() => setEditing(null)}>
                            {t('catalog.admin.cancel')}
                          </Button>
                        </>
                      ) : (
                        <Button
                          variant="secondary"
                          onClick={() => {
                            setEditing(row.code);
                            setName(row.name);
                          }}
                        >
                          {t('catalog.admin.rename')}
                        </Button>
                      )}
                      <Button
                        variant="secondary"
                        loading={setActive.isPending && setActive.variables?.code === row.code}
                        onClick={() =>
                          setActive.mutate(
                            { level, code: row.code, active: !row.active },
                            {
                              onSuccess: () =>
                                onNotice(row.active ? t('catalog.admin.deactivated') : t('catalog.admin.reactivated')),
                            },
                          )
                        }
                      >
                        {row.active ? t('catalog.admin.deactivate') : t('catalog.admin.reactivate')}
                      </Button>
                      {level === 'makes' ? (
                        <Link className="m-btn m-btn--secondary" to={'/catalog/obd-codes?make=' + encodeURIComponent(row.code)}>
                          {t('obdCatalog.viewForMake')}
                        </Link>
                      ) : null}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : null}
    </Card>
  );
}

function useVehicleTypeOptions() {
  const { t } = useTranslation();
  return CATALOG_VEHICLE_TYPES.map((type) => ({ value: type, label: t('catalog.vehicleType.' + type) }));
}

function NewMakeForm({ onNotice }: { onNotice: (notice: string) => void }) {
  const { t } = useTranslation();
  const create = useCreateCatalogMake();
  const [name, setName] = useState('');
  const [types, setTypes] = useState<CatalogVehicleType[]>(['AUTOMOVIL']);
  return (
    <Card title={t('catalog.admin.newMake')}>
      <TextField label={t('catalog.fields.name')} maxLength={80} value={name} onChange={(event) => setName(event.target.value)} />
      <fieldset className="m-choice">
        <legend className="m-choice__legend">{t('catalog.fields.vehicleTypes')}</legend>
        {CATALOG_VEHICLE_TYPES.map((type) => (
          <CheckboxField
            key={type}
            label={t('catalog.vehicleType.' + type)}
            checked={types.includes(type)}
            onChange={(event) =>
              setTypes(event.target.checked ? [...types, type] : types.filter((item) => item !== type))
            }
          />
        ))}
      </fieldset>
      <ErrorAlert error={create.error} />
      <div className="m-actions">
        <Button
          loading={create.isPending}
          disabled={name.trim() === '' || types.length === 0}
          onClick={() =>
            create.mutate(
              { name: name.trim(), vehicleTypes: types },
              {
                onSuccess: (created) => {
                  setName('');
                  onNotice(t('catalog.admin.created', { code: created.code }));
                },
              },
            )
          }
        >
          {t('catalog.admin.create')}
        </Button>
      </div>
    </Card>
  );
}

function NewModelForm({ makeCode, onNotice }: { makeCode: string; onNotice: (notice: string) => void }) {
  const { t } = useTranslation();
  const create = useCreateCatalogModel();
  const typeOptions = useVehicleTypeOptions();
  const [name, setName] = useState('');
  const [type, setType] = useState<CatalogVehicleType>('AUTOMOVIL');
  return (
    <Card title={t('catalog.admin.newModel', { make: makeCode })}>
      <div className="m-form-grid">
        <TextField label={t('catalog.fields.name')} maxLength={120} value={name} onChange={(event) => setName(event.target.value)} />
        <SelectField
          label={t('catalog.fields.vehicleType')}
          options={typeOptions}
          value={type}
          onChange={(event) => setType(event.target.value as CatalogVehicleType)}
        />
      </div>
      <ErrorAlert error={create.error} />
      <div className="m-actions">
        <Button
          loading={create.isPending}
          disabled={name.trim() === ''}
          onClick={() =>
            create.mutate(
              { makeCode, name: name.trim(), vehicleType: type },
              {
                onSuccess: (created) => {
                  setName('');
                  onNotice(t('catalog.admin.created', { code: created.code }));
                },
              },
            )
          }
        >
          {t('catalog.admin.create')}
        </Button>
      </div>
    </Card>
  );
}

function NewVersionForm({ modelCode, onNotice }: { modelCode: string; onNotice: (notice: string) => void }) {
  const { t } = useTranslation();
  const create = useCreateCatalogVersion();
  const [name, setName] = useState('');
  const [yearFrom, setYearFrom] = useState('');
  const [yearTo, setYearTo] = useState('');
  const [fuelType, setFuelType] = useState('');
  const [driveType, setDriveType] = useState('');
  const [transmission, setTransmission] = useState('');
  const [displacement, setDisplacement] = useState('');
  const [doors, setDoors] = useState('');
  const [bodyType, setBodyType] = useState('');
  const from = integerOf(yearFrom);
  const to = integerOf(yearTo);
  const displacementCc = integerOf(displacement);
  const doorCount = integerOf(doors);
  const yearOk = (year: number | undefined | null) => year == null || (year >= 1950 && year <= 2100);
  const numberError = (value: number | undefined | null, ok = true) =>
    value === null ? t('validation.integer') : ok ? undefined : t('validation.outOfRange');
  const invalid =
    name.trim() === '' ||
    from == null ||
    !yearOk(from) ||
    to === null ||
    !yearOk(to) ||
    (to !== undefined && from !== undefined && from !== null && to < from) ||
    displacementCc === null ||
    doorCount === null;
  const options = (values: readonly string[], prefix: string) =>
    values.map((value) => ({ value, label: t(prefix + value) }));
  return (
    <Card title={t('catalog.admin.newVersion', { model: modelCode })}>
      <div className="m-form-grid">
        <TextField label={t('catalog.fields.name')} maxLength={120} value={name} onChange={(event) => setName(event.target.value)} />
        <TextField
          label={t('catalog.fields.yearFrom')}
          inputMode="numeric"
          maxLength={4}
          value={yearFrom}
          error={numberError(from, yearOk(from))}
          onChange={(event) => setYearFrom(event.target.value)}
        />
        <TextField
          label={t('catalog.fields.yearTo')}
          hint={t('catalog.admin.yearToHint')}
          inputMode="numeric"
          maxLength={4}
          value={yearTo}
          error={
            numberError(to, yearOk(to)) ??
            (typeof to === 'number' && typeof from === 'number' && to < from ? t('validation.rangeInvalid') : undefined)
          }
          onChange={(event) => setYearTo(event.target.value)}
        />
        <TextField label={t('catalog.fields.bodyType')} maxLength={30} value={bodyType} onChange={(event) => setBodyType(event.target.value)} />
        <SelectField label={t('catalog.fields.fuelType')} placeholder={t('common.select')} options={options(CATALOG_FUEL_TYPES, 'catalog.fuelType.')} value={fuelType} onChange={(event) => setFuelType(event.target.value)} />
        <SelectField label={t('catalog.fields.driveType')} placeholder={t('common.select')} options={options(CATALOG_DRIVE_TYPES, 'catalog.driveType.')} value={driveType} onChange={(event) => setDriveType(event.target.value)} />
        <SelectField label={t('catalog.fields.transmission')} placeholder={t('common.select')} options={options(CATALOG_TRANSMISSIONS, 'catalog.transmission.')} value={transmission} onChange={(event) => setTransmission(event.target.value)} />
        <TextField
          label={t('catalog.fields.displacementCc')}
          inputMode="numeric"
          value={displacement}
          error={numberError(displacementCc)}
          onChange={(event) => setDisplacement(event.target.value)}
        />
        <TextField
          label={t('catalog.fields.doors')}
          inputMode="numeric"
          maxLength={1}
          value={doors}
          error={numberError(doorCount)}
          onChange={(event) => setDoors(event.target.value)}
        />
      </div>
      <ErrorAlert error={create.error} />
      <div className="m-actions">
        <Button
          loading={create.isPending}
          disabled={invalid}
          onClick={() => {
            if (invalid || from == null) return;
            create.mutate(
              {
                modelCode,
                name: name.trim(),
                yearFrom: from,
                yearTo: to ?? undefined,
                bodyType: bodyType.trim() || undefined,
                fuelType: fuelType || undefined,
                driveType: driveType || undefined,
                transmission: transmission || undefined,
                displacementCc: displacementCc ?? undefined,
                doors: doorCount ?? undefined,
              },
              {
                onSuccess: (created) => {
                  setName('');
                  onNotice(t('catalog.admin.created', { code: created.code }));
                },
              },
            );
          }}
        >
          {t('catalog.admin.create')}
        </Button>
      </div>
    </Card>
  );
}

function ImportVersionsForm({ onNotice }: { onNotice: (notice: string) => void }) {
  const { t } = useTranslation();
  const importer = useImportCatalogVersions();
  const [csv, setCsv] = useState('');
  const [report, setReport] = useState<CatalogImportReport | null>(null);
  const run = (dryRun: boolean) =>
    importer.mutate(
      { csv, dryRun },
      {
        onSuccess: (result) => {
          setReport(result);
          if (!result.dryRun) onNotice(t('catalog.import.done', { created: result.created }));
        },
      },
    );
  return (
    <Card title={t('catalog.import.title')}>
      <p>{t('catalog.import.body')}</p>
      <p className="m-field__hint">
        <code>{CATALOG_CSV_HEADER}</code>
      </p>
      <label className="m-field__hint" htmlFor="catalog-csv-file">
        {t('catalog.import.file')}
      </label>
      <input
        id="catalog-csv-file"
        type="file"
        accept=".csv,text/csv"
        onChange={(event) => {
          const file = event.target.files?.[0];
          if (file) void file.text().then(setCsv);
        }}
      />
      <TextAreaField label={t('catalog.import.text')} rows={8} value={csv} onChange={(event) => setCsv(event.target.value)} />
      <ErrorAlert error={importer.error} />
      <div className="m-actions">
        <Button variant="secondary" loading={importer.isPending} disabled={csv.trim() === ''} onClick={() => run(true)}>
          {t('catalog.import.check')}
        </Button>
        <Button loading={importer.isPending} disabled={csv.trim() === ''} onClick={() => run(false)}>
          {t('catalog.import.load')}
        </Button>
      </div>
      {report ? (
        <div role="status">
          <p>
            {t(report.dryRun ? 'catalog.import.summaryDryRun' : 'catalog.import.summary', {
              rows: report.rows,
              created: report.created,
              skipped: report.skipped,
              errors: report.errors.length,
            })}
          </p>
          {report.errors.length > 0 ? (
            <div className="m-table-wrap">
              <table className="m-table">
                <caption className="m-visually-hidden">{t('catalog.import.errors')}</caption>
                <thead>
                  <tr>
                    <th scope="col">{t('catalog.import.line')}</th>
                    <th scope="col">{t('catalog.import.field')}</th>
                    <th scope="col">{t('catalog.import.problem')}</th>
                  </tr>
                </thead>
                <tbody>
                  {report.errors.map((error, index) => (
                    <tr key={error.line + '-' + index}>
                      <td>{error.line}</td>
                      <td>{error.field ?? '—'}</td>
                      <td>
                        {t('catalog.importError.' + error.code)}: {error.message}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ) : null}
        </div>
      ) : null}
    </Card>
  );
}
