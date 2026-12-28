import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { ApiError, CURRENCIES, REFERENCE_PRICE_IMPORT_CHUNK, useImportReferencePrices } from '@motoria/api';
import { Alert, Button, CheckboxField, Dialog, ErrorAlert, FileField, useFormat } from '@motoria/ui';
import { appConfig } from '../config';
import { chunk, parseReferencePriceCsv, type CsvParseResult, type CsvReferencePrice, type CsvRowError } from '../forms/referencePriceCsv';

/**
 * Importacion masiva de precios de referencia desde un CSV (ADMIN). El archivo se lee y valida aqui; la vista previa
 * muestra las filas validas, los errores y las fuentes, y la carga se envia en tandas de hasta 1000 filas, una tras
 * otra. Cada tanda es todo o nada en el backend; el reemplazo de la fuente viaja solo con la primera.
 */

const SHOWN_ERRORS = 10;
const PREVIEW_ROWS = 5;
const SERVER_DETAIL = /^row (\d+): (.+)$/;

/** Hoy en la fecha local, AAAA-MM-DD. */
function today(): string {
  const now = new Date();
  const pad = (value: number) => String(value).padStart(2, '0');
  return now.getFullYear() + '-' + pad(now.getMonth() + 1) + '-' + pad(now.getDate());
}

interface Failure {
  /** Precios cargados por las tandas anteriores a la que fallo. */
  created: number;
  /** Filas del archivo de la tanda que fallo, para traducir los numeros de fila del servidor. */
  rows: CsvReferencePrice[];
}

export function ReferencePriceImportDialog({
  open,
  onClose,
  onDone,
}: {
  open: boolean;
  onClose: () => void;
  onDone: (message: string) => void;
}) {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const importPrices = useImportReferencePrices();
  const [fileName, setFileName] = useState<string | null>(null);
  const [reading, setReading] = useState(false);
  const [readFailed, setReadFailed] = useState(false);
  const [parsed, setParsed] = useState<CsvParseResult | null>(null);
  const [replace, setReplace] = useState(true);
  const [progress, setProgress] = useState<{ current: number; total: number } | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [failure, setFailure] = useState<Failure | null>(null);

  const running = progress !== null;
  const rows = parsed?.rows ?? [];
  const rowErrors = parsed?.errors ?? [];
  const invalidRows = new Set(rowErrors.map((item) => item.row)).size;
  const sources = Array.from(new Set(rows.map((row) => row.request.sourceName)));
  const currencies = CURRENCIES.join(', ');
  const tooManySources = replace && sources.length > 1;
  const canImport = parsed !== null && parsed.fileError === null && rowErrors.length === 0 && rows.length > 0 && !tooManySources;

  const reset = () => {
    setParsed(null);
    setReadFailed(false);
    setError(null);
    setFailure(null);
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
    setReading(true);
    file
      .text()
      .then((text) => setParsed(parseReferencePriceCsv(text, { currencies: CURRENCIES, today: today() })))
      .catch(() => setReadFailed(true))
      .finally(() => setReading(false));
  };

  const problemText = (problem: string) => t('pricing.admin.referencePrices.import.problems.' + problem, { currencies, defaultValue: problem });
  const rowErrorText = (item: CsvRowError) =>
    item.column
      ? t('pricing.admin.referencePrices.import.rowErrorColumn', { row: item.row, column: item.column, problem: problemText(item.problem) })
      : t('pricing.admin.referencePrices.import.rowError', { row: item.row, problem: problemText(item.problem) });

  const runImport = async () => {
    if (!canImport) return;
    const batches = chunk(rows, REFERENCE_PRICE_IMPORT_CHUNK);
    const source = replace ? sources[0] : undefined;
    let created = 0;
    let deactivated = 0;
    setError(null);
    setFailure(null);
    for (let index = 0; index < batches.length; index += 1) {
      setProgress({ current: index + 1, total: batches.length });
      try {
        const result = await importPrices.mutateAsync({
          rows: batches[index].map((row) => row.request),
          replaceSource: index === 0 ? source : undefined,
        });
        created += result.created;
        deactivated += result.deactivated;
      } catch (caught) {
        setProgress(null);
        setError(caught);
        setFailure({ created, rows: batches[index] });
        return;
      }
    }
    setProgress(null);
    reset();
    setFileName(null);
    onDone(
      source !== undefined
        ? t('pricing.admin.referencePrices.import.done', { created, deactivated, source })
        : t('pricing.admin.referencePrices.import.doneNoReplace', { created }),
    );
  };

  // Detalles «row N: problema» del backend, con N dentro de la tanda: se traducen a la fila del archivo.
  const serverErrors =
    error instanceof ApiError && error.code === 'REFERENCE_PRICE_IMPORT_INVALID' && failure
      ? error.details.flatMap((detail) => {
          const match = SERVER_DETAIL.exec(detail);
          if (!match) return [];
          const position = Number(match[1]);
          const row = failure.rows[position - 1]?.row ?? position;
          return [t('pricing.admin.referencePrices.import.rowError', { row, problem: problemText(match[2]) })];
        })
      : [];

  const fileErrorText = () => {
    const fileError = parsed?.fileError;
    if (!fileError) return null;
    const columns = 'columns' in fileError ? fileError.columns.join(', ') : '';
    return t('pricing.admin.referencePrices.import.fileErrors.' + fileError.code, { columns });
  };

  return (
    <Dialog
      open={open}
      size="wide"
      title={t('pricing.admin.referencePrices.import.title')}
      onClose={close}
      footer={
        <>
          <Button variant="secondary" disabled={running} onClick={close}>
            {t('pricing.admin.cancel')}
          </Button>
          <Button disabled={!canImport} loading={running} onClick={() => void runImport()}>
            {t('pricing.admin.referencePrices.import.submit', { count: rows.length })}
          </Button>
        </>
      }
    >
      <p>{t('pricing.admin.referencePrices.import.columnsHelp')}</p>
      <p className="m-field__hint">{t('pricing.admin.referencePrices.import.formatHelp')}</p>
      <FileField
        label={t('pricing.admin.referencePrices.import.file')}
        accept=".csv,text/csv"
        disabled={running}
        hint={fileName ?? undefined}
        onFile={readFile}
      />
      <CheckboxField
        label={t('pricing.admin.referencePrices.import.replace')}
        checked={replace}
        disabled={running}
        onChange={(event) => setReplace(event.target.checked)}
      />
      <p className="m-field__hint">{t('pricing.admin.referencePrices.import.replaceHint')}</p>
      {reading ? <p role="status">{t('pricing.admin.referencePrices.import.reading')}</p> : null}
      {readFailed ? <Alert tone="error">{t('pricing.admin.referencePrices.import.readFailed')}</Alert> : null}
      {parsed?.fileError ? <Alert tone="error">{fileErrorText()}</Alert> : null}
      {parsed && parsed.fileError === null ? (
        <>
          <p role="status">
            {t('pricing.admin.referencePrices.import.summary', { valid: rows.length, invalid: invalidRows })}
          </p>
          {sources.length > 0 ? (
            <p>{t('pricing.admin.referencePrices.import.sources', { sources: sources.join(' · ') })}</p>
          ) : null}
          {rows.length === 0 && rowErrors.length === 0 ? (
            <Alert tone="warning">{t('pricing.admin.referencePrices.import.noRows')}</Alert>
          ) : null}
          {rowErrors.length > 0 ? (
            <Alert tone="error" title={t('pricing.admin.referencePrices.import.firstErrors')}>
              <ul>
                {rowErrors.slice(0, SHOWN_ERRORS).map((item, index) => (
                  <li key={index}>{rowErrorText(item)}</li>
                ))}
              </ul>
              {rowErrors.length > SHOWN_ERRORS ? (
                <p>{t('pricing.admin.referencePrices.import.moreErrors', { count: rowErrors.length - SHOWN_ERRORS })}</p>
              ) : null}
              <p>{t('pricing.admin.referencePrices.import.blockedErrors')}</p>
            </Alert>
          ) : null}
          {tooManySources ? (
            <Alert tone="warning">{t('pricing.admin.referencePrices.import.blockedSources', { count: sources.length })}</Alert>
          ) : null}
          {rows.length > 0 ? (
            <div className="m-table-wrap">
              <table className="m-table">
                <caption>{t('pricing.admin.referencePrices.import.preview')}</caption>
                <thead>
                  <tr>
                    <th scope="col">{t('pricing.admin.referencePrices.import.row')}</th>
                    <th scope="col">{t('fields.brand')}</th>
                    <th scope="col">{t('fields.model')}</th>
                    <th scope="col">{t('fields.year')}</th>
                    <th scope="col">{t('fields.mileage')}</th>
                    <th scope="col">{t('fields.price')}</th>
                    <th scope="col">{t('pricing.admin.referencePrices.sourceName')}</th>
                    <th scope="col">{t('pricing.admin.referencePrices.validity')}</th>
                  </tr>
                </thead>
                <tbody>
                  {rows.slice(0, PREVIEW_ROWS).map(({ row, request }) => (
                    <tr key={row}>
                      <td>{row}</td>
                      <td>{request.brand}</td>
                      <td>
                        {request.model}
                        {request.versionLabel ? ' ' + request.versionLabel : ''}
                      </td>
                      <td>{request.modelYear}</td>
                      <td>
                        {request.mileageMin !== undefined && request.mileageMax !== undefined
                          ? format.number(request.mileageMin) + ' – ' + format.number(request.mileageMax)
                          : '—'}
                      </td>
                      <td>{format.price(request.price, request.currency)}</td>
                      <td>
                        {request.sourceName} ({format.date(request.sourceDate)})
                      </td>
                      <td>
                        {format.date(request.validFrom)} – {format.date(request.validUntil)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ) : null}
        </>
      ) : null}
      {progress ? (
        <p role="status" aria-live="polite">
          {t('pricing.admin.referencePrices.import.progress', progress)}
        </p>
      ) : null}
      <ErrorAlert error={error} />
      {serverErrors.length > 0 ? (
        <Alert tone="error" title={t('pricing.admin.referencePrices.import.serverErrors')}>
          <ul>
            {serverErrors.slice(0, SHOWN_ERRORS).map((text, index) => (
              <li key={index}>{text}</li>
            ))}
          </ul>
          {serverErrors.length > SHOWN_ERRORS ? (
            <p>{t('pricing.admin.referencePrices.import.moreErrors', { count: serverErrors.length - SHOWN_ERRORS })}</p>
          ) : null}
        </Alert>
      ) : null}
      {failure && failure.created > 0 ? (
        <Alert tone="warning">{t('pricing.admin.referencePrices.import.partial', { created: failure.created })}</Alert>
      ) : null}
    </Dialog>
  );
}
