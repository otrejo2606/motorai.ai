import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { ApiError, DTC_IMPORT_CHUNK, useImportDtcCodes } from '@motoria/api';
import { Alert, Button, CheckboxField, Dialog, ErrorAlert, FileField } from '@motoria/ui';
import { chunk } from '../forms/referencePriceCsv';
import { parseDtcCsv, type DtcCsvError, type DtcCsvResult, type DtcCsvRow } from '../forms/dtcCodesCsv';

const SHOWN_ERRORS = 10;
const PREVIEW_ROWS = 5;
const SERVER_DETAIL = /^row (\d+): (.+)$/;

/**
 * Importacion del catalogo de codigos OBD desde un CSV (add-lectura-obd, solo ADMIN): vista previa con las filas
 * validas y los errores; con «reemplazar» se desactivan los codigos activos de la misma fuente que no vengan en el
 * archivo. Tandas de hasta 1000 filas; cada tanda es todo o nada.
 */
export function DtcImportDialog({ open, onClose, onDone }: { open: boolean; onClose: () => void; onDone: (message: string) => void }) {
  const { t } = useTranslation();
  const importCodes = useImportDtcCodes();
  const [fileName, setFileName] = useState<string | null>(null);
  const [parsed, setParsed] = useState<DtcCsvResult | null>(null);
  const [readFailed, setReadFailed] = useState(false);
  const [replace, setReplace] = useState(true);
  const [running, setRunning] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const [failedRows, setFailedRows] = useState<DtcCsvRow[]>([]);

  const rows = parsed?.rows ?? [];
  const rowErrors = parsed?.errors ?? [];
  const sources = Array.from(new Set(rows.map((row) => row.request.source)));
  const tooManySources = replace && sources.length > 1;
  const canImport = parsed !== null && parsed.fileError === null && rowErrors.length === 0 && rows.length > 0 && !tooManySources;

  const reset = () => {
    setParsed(null);
    setReadFailed(false);
    setError(null);
    setFailedRows([]);
  };

  const close = () => {
    if (running) return;
    reset();
    setFileName(null);
    onClose();
  };

  const readFile = (file: File) => {
    reset();
    setFileName(file.name);
    file
      .text()
      .then((text) => setParsed(parseDtcCsv(text)))
      .catch(() => setReadFailed(true));
  };

  const problemText = (problem: string) => t('obdCatalog.import.problems.' + problem, { defaultValue: problem });
  const rowErrorText = (item: DtcCsvError) =>
    t('obdCatalog.import.rowError', { row: item.row, problem: problemText(item.problem) + (item.column ? ' (' + item.column + ')' : '') });

  const run = async () => {
    if (!canImport) return;
    const batches = chunk(rows, DTC_IMPORT_CHUNK);
    const source = replace ? sources[0] : undefined;
    let created = 0;
    let updated = 0;
    let deactivated = 0;
    setRunning(true);
    setError(null);
    for (let index = 0; index < batches.length; index += 1) {
      try {
        const result = await importCodes.mutateAsync({
          rows: batches[index].map((row) => row.request),
          replaceSource: index === 0 ? source : undefined,
        });
        created += result.created;
        updated += result.updated;
        deactivated += result.deactivated;
      } catch (caught) {
        setRunning(false);
        setError(caught);
        setFailedRows(batches[index]);
        return;
      }
    }
    setRunning(false);
    reset();
    setFileName(null);
    onDone(t('obdCatalog.import.done', { created, updated, deactivated }));
  };

  const serverErrors =
    error instanceof ApiError && error.code === 'CATALOG_DTC_IMPORT_INVALID'
      ? error.details.flatMap((detail) => {
          const match = SERVER_DETAIL.exec(detail);
          if (!match) return [];
          const position = Number(match[1]);
          const row = failedRows[position - 1]?.row ?? position;
          return [t('obdCatalog.import.rowError', { row, problem: problemText(match[2]) })];
        })
      : [];

  const fileError = parsed?.fileError;
  return (
    <Dialog
      open={open}
      size="wide"
      title={t('obdCatalog.import.title')}
      onClose={close}
      footer={
        <>
          <Button variant="secondary" disabled={running} onClick={close}>
            {t('obdCatalog.cancel')}
          </Button>
          <Button disabled={!canImport} loading={running} onClick={() => void run()}>
            {t('obdCatalog.import.submit', { count: rows.length })}
          </Button>
        </>
      }
    >
      <p>{t('obdCatalog.import.columnsHelp')}</p>
      <p className="m-field__hint">{t('obdCatalog.import.formatHelp')}</p>
      <FileField label={t('obdCatalog.import.file')} accept=".csv,text/csv" disabled={running} hint={fileName ?? undefined} onFile={readFile} />
      <CheckboxField
        label={t('obdCatalog.import.replace')}
        checked={replace}
        disabled={running}
        onChange={(event) => setReplace(event.target.checked)}
      />
      <p className="m-field__hint">{t('obdCatalog.import.replaceHint')}</p>
      {readFailed ? <Alert tone="error">{t('obdCatalog.import.readFailed')}</Alert> : null}
      {fileError ? (
        <Alert tone="error">
          {t('obdCatalog.import.fileErrors.' + fileError.code, { columns: 'columns' in fileError ? fileError.columns.join(', ') : '' })}
        </Alert>
      ) : null}
      {parsed && !fileError ? (
        <>
          <p role="status">
            {t('obdCatalog.import.summary', { valid: rows.length, invalid: new Set(rowErrors.map((item) => item.row)).size })}
          </p>
          {sources.length > 0 ? <p>{t('obdCatalog.import.sources', { sources: sources.join(' · ') })}</p> : null}
          {tooManySources ? <Alert tone="warning">{t('obdCatalog.import.tooManySources')}</Alert> : null}
          {rows.length === 0 && rowErrors.length === 0 ? <Alert tone="warning">{t('obdCatalog.import.noRows')}</Alert> : null}
          {rowErrors.length > 0 ? (
            <Alert tone="error" title={t('obdCatalog.import.firstErrors')}>
              <ul>
                {rowErrors.slice(0, SHOWN_ERRORS).map((item, index) => (
                  <li key={index}>{rowErrorText(item)}</li>
                ))}
              </ul>
            </Alert>
          ) : null}
          {rows.length > 0 ? (
            <ul>
              {rows.slice(0, PREVIEW_ROWS).map((row) => (
                <li key={row.row}>
                  {row.request.protocol} · {row.request.make ?? t('obdCatalog.generic')} · <code>{row.request.code}</code> ·{' '}
                  {row.request.description}
                </li>
              ))}
            </ul>
          ) : null}
        </>
      ) : null}
      {serverErrors.length > 0 ? (
        <Alert tone="error" title={t('obdCatalog.import.serverErrors')}>
          <ul>
            {serverErrors.slice(0, SHOWN_ERRORS).map((text, index) => (
              <li key={index}>{text}</li>
            ))}
          </ul>
        </Alert>
      ) : (
        <ErrorAlert error={error} />
      )}
    </Dialog>
  );
}
