import { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  DEALER_CSV_COLUMNS,
  DEALER_CSV_MAX_BYTES,
  DEALER_CSV_MAX_ROWS,
  csvDataRowCount,
  dealerCsvTemplateBlob,
  useDealerImport,
} from '@motoria/api';
import { Alert, Badge, Button, Card, ErrorAlert, FileField, PageTitle, useDetailLabel } from '@motoria/ui';
import './market.css';

const TEMPLATE_NAME = 'motoria-plantilla-anuncios.csv';

/** Enlace de descarga de la plantilla, generada en el navegador (sin pedirla al servidor). */
function TemplateLink() {
  const { t } = useTranslation();
  const url = useMemo(() => URL.createObjectURL(dealerCsvTemplateBlob()), []);
  useEffect(() => () => URL.revokeObjectURL(url), [url]);
  return (
    <a className="m-btn m-btn--secondary" href={url} download={TEMPLATE_NAME}>
      {t('market.dealerImport.template')}
    </a>
  );
}

/**
 * Carga masiva por CSV para agencias (add-captacion-mercado, design D6): cada fila crea un borrador; las fotos y la
 * consulta registral se completan despues anuncio por anuncio.
 */
export function DealerImportPage() {
  const { t } = useTranslation();
  const detailLabel = useDetailLabel();
  const upload = useDealerImport();
  const [file, setFile] = useState<{ name: string; text: string } | null>(null);
  const [localError, setLocalError] = useState<string | null>(null);
  const report = upload.data;

  const onFile = (selected: File) => {
    upload.reset();
    setFile(null);
    if (selected.size > DEALER_CSV_MAX_BYTES) {
      setLocalError(t('errors.IMPORT_CSV_TOO_LARGE'));
      return;
    }
    void selected.text().then((text) => {
      if (csvDataRowCount(text) === 0) {
        setLocalError(t('errors.IMPORT_CSV_INVALID'));
        return;
      }
      if (csvDataRowCount(text) > DEALER_CSV_MAX_ROWS) {
        setLocalError(t('errors.IMPORT_CSV_TOO_LARGE'));
        return;
      }
      setLocalError(null);
      setFile({ name: selected.name, text });
    });
  };

  return (
    <>
      <p>
        <Link to="/my-listings">{t('promote.back')}</Link>
      </p>
      <PageTitle subtitle={t('market.dealerImport.subtitle')}>{t('market.dealerImport.title')}</PageTitle>
      <Card title={t('market.dealerImport.howTitle')}>
        <p>{t('market.dealerImport.how', { rows: DEALER_CSV_MAX_ROWS })}</p>
        <p>
          {t('market.dealerImport.columns')} <code className="m-code">{DEALER_CSV_COLUMNS.join(',')}</code>
        </p>
        <ul>
          <li>{t('market.dealerImport.hintCurrency')}</li>
          <li>{t('market.dealerImport.hintProvince')}</li>
          <li>{t('market.dealerImport.hintCanton')}</li>
          <li>{t('market.dealerImport.hintTransmission')}</li>
          <li>{t('market.dealerImport.hintNegotiable')}</li>
        </ul>
        <div className="m-actions">
          <TemplateLink />
        </div>
      </Card>

      <Card title={t('market.dealerImport.uploadTitle')}>
        <FileField label={t('market.dealerImport.file')} accept=".csv,text/csv" hint={t('market.dealerImport.fileHint')} onFile={onFile} />
        {localError ? <Alert tone="error" title={localError} /> : null}
        {file ? (
          <p>{t('market.dealerImport.ready', { name: file.name, count: csvDataRowCount(file.text) })}</p>
        ) : null}
        <div className="m-actions">
          <Button disabled={!file} loading={upload.isPending} onClick={() => file && upload.mutate(file.text)}>
            {t('market.dealerImport.upload')}
          </Button>
        </div>
        <ErrorAlert error={upload.error} />
      </Card>

      {report ? (
        <section aria-labelledby="import-report" aria-live="polite">
          <h2 id="import-report">{t('market.dealerImport.reportTitle')}</h2>
          <p>
            {t('market.dealerImport.summary', {
              rows: t('market.dealerImport.summaryRows', { count: report.total }),
              created: t('market.dealerImport.summaryCreated', { count: report.created }),
              failed: t('market.dealerImport.summaryFailed', { count: report.failed }),
            })}
          </p>
          <div className="m-table-wrap">
            <table className="m-table">
              <caption className="m-visually-hidden">{t('market.dealerImport.reportTitle')}</caption>
              <thead>
                <tr>
                  <th scope="col">{t('market.dealerImport.columnsHead.row')}</th>
                  <th scope="col">{t('market.dealerImport.columnsHead.plate')}</th>
                  <th scope="col">{t('market.dealerImport.columnsHead.status')}</th>
                  <th scope="col">{t('market.dealerImport.columnsHead.detail')}</th>
                </tr>
              </thead>
              <tbody>
                {report.rows.map((row) => (
                  <tr key={row.row} className={row.status === 'FAILED' ? 'm-row-warning' : undefined}>
                    <td>{row.row}</td>
                    <td>{row.plate ?? '—'}</td>
                    <td>
                      <Badge tone={row.status === 'CREATED' ? 'success' : 'error'}>
                        {t('market.dealerImport.rowStatus.' + row.status)}
                      </Badge>
                    </td>
                    <td>
                      {row.status === 'CREATED' && row.listingId ? (
                        <span>{t('market.dealerImport.draftCreated')}</span>
                      ) : null}
                      {row.status === 'CREATED' && row.warnings && row.warnings.length > 0 ? (
                        <ul className="m-import-warnings" data-testid="import-row-warnings">
                          {row.warnings.map((warning) => (
                            <li key={warning}>
                              {t('market.dealerImport.warning.' + warning, { defaultValue: t('market.dealerImport.warning.OTHER') })}
                            </li>
                          ))}
                        </ul>
                      ) : null}
                      {row.status === 'FAILED' ? (
                        <span data-testid="import-row-error">
                          {row.field && row.reason
                            ? t('market.dealerImport.rowError', {
                                row: row.row,
                                field: row.field,
                                reason: t('market.dealerImport.reason.' + row.reason, {
                                  value: row.value ?? '',
                                  context: row.value ? 'value' : undefined,
                                  defaultValue: t('market.dealerImport.failed'),
                                }),
                              }) +
                              ' ' +
                              t('market.dealerImport.fieldHelp.' + row.field, { defaultValue: '' })
                            : ((row.errorCode ? detailLabel(row.errorCode) : null) ?? row.message ?? t('market.dealerImport.failed'))}
                        </span>
                      ) : null}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <p>
            <Link to="/my-listings">{t('market.dealerImport.goMyListings')}</Link>
          </p>
        </section>
      ) : null}
    </>
  );
}
