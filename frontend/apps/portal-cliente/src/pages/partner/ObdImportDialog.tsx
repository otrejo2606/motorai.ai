import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  OBD_CODE_STATUSES,
  OBD_PROTOCOLS,
  OBD_REPORT_ACCEPT,
  OBD_REPORT_MAX_BYTES,
  obdImportLines,
  readFileBase64,
  useConfirmObdReport,
  usePreviewObdReport,
  type CaptureSession,
  type ObdCodeStatus,
  type ObdPreview,
  type ObdPreviewCode,
  type ObdProtocol,
  type ObdReportInput,
  type Uuid,
} from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  CheckboxField,
  Dialog,
  ErrorAlert,
  FileField,
  ObdSeverityBadge,
  SelectField,
  TextAreaField,
  useEnumOptions,
  useFormat,
} from '@motoria/ui';

/**
 * «Importar reporte del escaner» (add-lectura-obd): el taller sube el archivo de cualquier escaner (PDF, CSV, TXT o
 * una foto) o pega el texto; Motoria lo lee y muestra una vista previa con la descripcion del catalogo, la gravedad y
 * el origen de cada codigo. Nada se guarda hasta que el taller confirma; puede corregir el estado y el protocolo y
 * quitar lineas. Sin codigos, se guarda solo con la confirmacion explicita.
 */
export function ObdImportDialog({
  inspectionId,
  open,
  onClose,
  onDone,
}: {
  inspectionId: Uuid;
  open: boolean;
  onClose: () => void;
  onDone: (session: CaptureSession) => void;
}) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const previewReport = usePreviewObdReport();
  const confirmReport = useConfirmObdReport();
  const statusOptions = useEnumOptions(OBD_CODE_STATUSES, 'obd.status');
  const protocolOptions = useEnumOptions(OBD_PROTOCOLS, 'obd.protocol');
  const [file, setFile] = useState<File | null>(null);
  const [fileTooLarge, setFileTooLarge] = useState(false);
  const [text, setText] = useState('');
  const [input, setInput] = useState<ObdReportInput | null>(null);
  const [preview, setPreview] = useState<ObdPreview | null>(null);
  const [codes, setCodes] = useState<ObdPreviewCode[]>([]);
  const [noCodesConfirmed, setNoCodesConfirmed] = useState(false);
  const busy = previewReport.isPending || confirmReport.isPending;
  const maxMb = Math.round(OBD_REPORT_MAX_BYTES / (1024 * 1024));

  const reset = () => {
    setFile(null);
    setFileTooLarge(false);
    setText('');
    setInput(null);
    setPreview(null);
    setCodes([]);
    setNoCodesConfirmed(false);
    previewReport.reset();
    confirmReport.reset();
  };

  const close = () => {
    if (busy) return;
    reset();
    onClose();
  };

  const read = async (protocol?: ObdProtocol) => {
    let body: ObdReportInput;
    if (input && protocol) {
      body = { ...input, protocol };
    } else if (file) {
      body = { fileName: file.name, contentBase64: await readFileBase64(file), protocol };
    } else {
      body = { text, protocol };
    }
    setInput(body);
    try {
      const result = await previewReport.mutateAsync({ inspectionId, body });
      setPreview(result);
      setCodes(result.codes);
      setNoCodesConfirmed(false);
    } catch {
      // El error queda en previewReport.error.
    }
  };

  const confirm = async () => {
    if (!input || !preview) return;
    try {
      const session = await confirmReport.mutateAsync({
        inspectionId,
        body: { report: { ...input, protocol: preview.protocol }, codes: obdImportLines(codes), noCodes: codes.length === 0 },
      });
      reset();
      onDone(session);
    } catch {
      // El error queda en confirmReport.error.
    }
  };

  const setStatus = (code: string, status: ObdCodeStatus) =>
    setCodes((current) => current.map((item) => (item.code === code ? { ...item, status } : item)));
  const remove = (code: string) => setCodes((current) => current.filter((item) => item.code !== code));

  const canRead = !busy && !fileTooLarge && (file !== null || text.trim() !== '');
  const canConfirm = preview !== null && !busy && (codes.length > 0 || noCodesConfirmed);

  return (
    <Dialog
      open={open}
      size="wide"
      title={t('obd.import.title')}
      onClose={close}
      footer={
        <>
          <Button variant="secondary" disabled={busy} onClick={close}>
            {t('obd.import.cancel')}
          </Button>
          {preview ? (
            <Button disabled={!canConfirm} loading={confirmReport.isPending} onClick={() => void confirm()}>
              {codes.length > 0 ? t('obd.import.confirm', { count: codes.length }) : t('obd.import.confirmEmpty')}
            </Button>
          ) : (
            <Button disabled={!canRead} loading={previewReport.isPending} onClick={() => void read()}>
              {t('obd.import.read')}
            </Button>
          )}
        </>
      }
    >
      {!preview ? (
        <>
          <p>{t('obd.import.help')}</p>
          <FileField
            label={t('obd.import.file')}
            accept={OBD_REPORT_ACCEPT}
            hint={file ? file.name : t('obd.import.fileHint', { size: maxMb })}
            disabled={busy}
            onFile={(selected) => {
              setFile(selected);
              setFileTooLarge(selected.size > OBD_REPORT_MAX_BYTES);
            }}
          />
          {fileTooLarge ? <Alert tone="error">{t('obd.import.fileTooLarge', { size: maxMb })}</Alert> : null}
          <TextAreaField
            label={t('obd.import.paste')}
            rows={6}
            maxLength={200000}
            disabled={busy || file !== null}
            value={text}
            onChange={(event) => setText(event.target.value)}
          />
          {file ? (
            <Button variant="link" onClick={() => { setFile(null); setFileTooLarge(false); }}>
              {t('obd.import.clearFile')}
            </Button>
          ) : null}
          {previewReport.isPending ? <p role="status">{t('obd.import.reading')}</p> : null}
        </>
      ) : (
        <>
          <SelectField
            label={t('obd.import.protocol')}
            options={protocolOptions}
            value={preview.protocol}
            disabled={busy}
            hint={t('obd.import.protocolHint', { protocol: t('obd.protocol.' + preview.suggestedProtocol) })}
            onChange={(event) => void read(event.target.value as ObdProtocol)}
          />
          {preview.aiUsed && !preview.aiError ? <Alert tone="info">{t('obd.import.aiUsed')}</Alert> : null}
          {preview.aiError ? <Alert tone="warning">{t('obd.import.aiFailed')}</Alert> : null}
          {preview.vinMatch === 'MISMATCH' ? (
            <Alert tone="warning">{t('obd.import.vinMismatch', { detected: preview.detectedVin, expected: preview.expectedVin })}</Alert>
          ) : null}
          {preview.vinMatch === 'MATCH' ? <Alert tone="success">{t('obd.import.vinMatch')}</Alert> : null}
          {preview.kmMatch === 'MISMATCH' ? (
            <Alert tone="warning">
              {t('obd.import.kmMismatch', {
                detected: format.number(preview.detectedKm ?? 0),
                expected: format.number(preview.expectedKm ?? 0),
              })}
            </Alert>
          ) : null}
          {codes.length === 0 ? (
            <>
              <Alert tone="info">{t('obd.import.noCodes')}</Alert>
              <CheckboxField
                label={t('obd.import.confirmNoCodes')}
                checked={noCodesConfirmed}
                onChange={(event) => setNoCodesConfirmed(event.target.checked)}
              />
            </>
          ) : (
            <div className="m-table-wrap">
              <table className="m-table">
                <thead>
                  <tr>
                    <th scope="col">{t('obd.table.code')}</th>
                    <th scope="col">{t('obd.table.description')}</th>
                    <th scope="col">{t('obd.table.severity')}</th>
                    <th scope="col">{t('obd.table.status')}</th>
                    <th scope="col">{t('obd.table.origin')}</th>
                    <th scope="col">
                      <span className="m-visually-hidden">{t('obd.import.remove')}</span>
                    </th>
                  </tr>
                </thead>
                <tbody>
                  {codes.map((code) => (
                    <tr key={code.code}>
                      <td>
                        <strong>{code.code}</strong>
                        {code.faultByte ? '-' + code.faultByte : ''}
                        {code.system ? <div className="m-field__hint">{t('obd.system.' + code.system)}</div> : null}
                      </td>
                      <td>
                        {code.description ? (
                          <div>
                            {code.description} <span className="m-field__hint">({code.source})</span>
                          </div>
                        ) : (
                          <div>{code.manufacturerSpecific ? t('obd.table.manufacturerNoDescription') : t('obd.table.noDescription')}</div>
                        )}
                        {code.scannerDescription ? (
                          <div className="m-field__hint">
                            {t('obd.import.scannerDescription')}: {code.scannerDescription}
                          </div>
                        ) : null}
                      </td>
                      <td>
                        <ObdSeverityBadge severity={code.severity} />{' '}
                        {code.critical ? <Badge tone="error">{t('obd.suspendsSeal')}</Badge> : null}
                      </td>
                      <td>
                        <SelectField
                          label={t('obd.table.status')}
                          options={statusOptions}
                          value={code.status}
                          disabled={busy}
                          onChange={(event) => setStatus(code.code, event.target.value as ObdCodeStatus)}
                        />
                      </td>
                      <td>
                        <Badge tone={code.origin === 'AI' ? 'info' : 'neutral'}>{t('obd.origin.' + code.origin)}</Badge>
                      </td>
                      <td>
                        <Button variant="link" disabled={busy} onClick={() => remove(code.code)}>
                          {t('obd.import.remove')}
                        </Button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
          {codes.some((code) => code.status === 'UNKNOWN') ? <p className="m-field__hint">{t('obd.import.unknownStatusNote')}</p> : null}
          <p className="m-field__hint">{t('obd.import.replaceNote')}</p>
          <p className="m-field__hint">{t('obd.disclaimer')}</p>
        </>
      )}
      <ErrorAlert error={previewReport.error ?? confirmReport.error} />
    </Dialog>
  );
}
