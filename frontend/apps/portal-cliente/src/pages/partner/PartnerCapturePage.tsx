import { useEffect, useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  CHECKLIST_OUTCOMES,
  OBD_CODE_STATUSES,
  acceptFor,
  useCapturePhoto,
  useCaptureSession,
  useCompleteCapture,
  useSaveChecklist,
  useUploadFile,
  useUploadLimits,
  type ChecklistOutcome,
  type ObdCodeStatus,
  type PhotoSlotCode,
} from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  Card,
  ErrorAlert,
  FileField,
  Loading,
  ObdSeverityBadge,
  PageTitle,
  SelectField,
  TextField,
  useEnumOptions,
} from '@motoria/ui';
import {
  isValidObdCode,
  mergeChecklistResults,
  mergeObdLines,
  obdLinesToSave,
  type ChecklistEntry,
  type ObdLine,
} from './checklistForm';
import { ObdImportDialog } from './ObdImportDialog';
import { InspectionTiveReference } from './InspectionTiveReference';

interface Position {
  latitude: number;
  longitude: number;
  accuracyMeters: number;
}

/** Ubicacion del dispositivo; null si el navegador no la da (la foto se guarda sin sello de aliado). */
function currentPosition(): Promise<Position | null> {
  return new Promise((resolve) => {
    if (!navigator.geolocation) {
      resolve(null);
      return;
    }
    navigator.geolocation.getCurrentPosition(
      (position) =>
        resolve({
          latitude: position.coords.latitude,
          longitude: position.coords.longitude,
          accuracyMeters: Math.round(position.coords.accuracy),
        }),
      () => resolve(null),
      { enableHighAccuracy: true, timeout: 15000, maximumAge: 0 },
    );
  });
}

/**
 * Captura certificada en el aliado (red-aliados "Captura certificada en el aliado"): cada foto del protocolo con la
 * ubicacion del dispositivo, la revision mecanica con codigos OBD y el cierre de la captura.
 */
export function PartnerCapturePage() {
  const { inspectionId } = useParams();
  const { t, i18n } = useTranslation();
  const limits = useUploadLimits();
  const session = useCaptureSession(inspectionId);
  const upload = useUploadFile();
  const capture = useCapturePhoto();
  const saveChecklist = useSaveChecklist();
  const complete = useCompleteCapture();
  const outcomeOptions = useEnumOptions(CHECKLIST_OUTCOMES, 'checklistOutcome');
  const obdStatusOptions = useEnumOptions(OBD_CODE_STATUSES, 'obd.status');
  const [importOpen, setImportOpen] = useState(false);
  const [imported, setImported] = useState(false);
  const [busySlot, setBusySlot] = useState<PhotoSlotCode | null>(null);
  const [locationMissing, setLocationMissing] = useState(false);
  const [results, setResults] = useState<Record<string, ChecklistEntry>>({});
  const [obd, setObd] = useState<ObdLine[]>([]);
  // Campos que el aliado ya edito: al refrescar la sesion (p. ej. tras subir una foto) no se pisan con los del servidor.
  const dirtyItems = useRef<Set<string>>(new Set());
  const obdDirty = useRef(false);

  useEffect(() => {
    dirtyItems.current = new Set();
    obdDirty.current = false;
  }, [inspectionId]);

  useEffect(() => {
    if (!session.data) return;
    const { checklistItems, checklistResults, obdCodes } = session.data;
    setResults((current) => mergeChecklistResults(checklistItems, checklistResults, current, dirtyItems.current));
    setObd((current) => mergeObdLines(obdCodes, current, obdDirty.current));
  }, [session.data]);

  const updateResult = (code: string, patch: Partial<ChecklistEntry>) => {
    dirtyItems.current.add(code);
    setResults((current) => ({
      ...current,
      [code]: { result: current[code]?.result ?? '', notes: current[code]?.notes ?? '', ...patch },
    }));
  };

  const updateObd = (update: (current: ObdLine[]) => ObdLine[]) => {
    obdDirty.current = true;
    setObd(update);
  };

  if (session.isLoading) return <Loading />;
  if (!session.data) return <ErrorAlert error={session.error} />;
  const data = session.data;
  const capturing = data.status === 'CAPTURING';
  const id = data.inspectionId;

  const takePhoto = async (slot: PhotoSlotCode, file: File) => {
    setBusySlot(slot);
    try {
      const position = await currentPosition();
      setLocationMissing(position === null);
      const media = await upload.mutateAsync({ file, kind: 'INSPECTION_PHOTO', photoSlot: slot });
      await capture.mutateAsync({
        inspectionId: id,
        slot,
        body: {
          mediaId: media.id,
          latitude: position?.latitude,
          longitude: position?.longitude,
          accuracyMeters: position?.accuracyMeters,
          capturedAt: new Date().toISOString(),
        },
      });
    } catch {
      // El error queda en upload.error o capture.error y se muestra arriba.
    } finally {
      setBusySlot(null);
    }
  };

  const obdValid = obd.every((line) => line.code.trim() === '' || isValidObdCode(line.code));

  const submitChecklist = () => {
    const items = Object.entries(results)
      .filter(([, value]) => value.result !== '')
      .map(([code, value]) => ({
        code,
        result: value.result as ChecklistOutcome,
        notes: value.notes.trim() || undefined,
      }));
    saveChecklist.mutate({
      inspectionId: id,
      body: {
        items,
        obdCodes: obdLinesToSave(obd),
      },
    });
  };

  const vehicle = [data.brand, data.model, data.year].filter(Boolean).join(' ');
  const maxMb = Math.round(limits.maxPhotoBytes / (1024 * 1024));

  return (
    <>
      <p>
        <Link to="/partner">{t('partnerPortal.back')}</Link>
      </p>
      <PageTitle subtitle={t('partnerPortal.vehicle', { vehicle: vehicle || '-' })}>
        {t('partnerPortal.captureTitle', { plate: data.plate })}
      </PageTitle>
      {!capturing ? (
        <Alert tone="info" title={t('partnerPortal.notCapturing', { status: t('inspectionStatus.' + data.status) })} />
      ) : (
        <Alert tone="info" title={t('partnerPortal.locationNote')} />
      )}
      {locationMissing ? <Alert tone="warning" title={t('errors.GEOLOCATION_UNAVAILABLE')} /> : null}
      <ErrorAlert error={upload.error ?? capture.error ?? saveChecklist.error ?? complete.error} />

      <div className="m-grid">
        {[...data.slots]
          .sort((a, b) => a.order - b.order)
          .map((slot) => {
            const captured = data.photos.find((photo) => photo.slot === slot.code);
            const instructionKey = slot.instructionKey;
            return (
              <Card key={slot.code} title={t('photoProtocol.slots.' + slot.code + '.label')}>
                <p>
                  <Badge tone={slot.required ? 'warning' : 'neutral'}>
                    {slot.required ? t('photoProtocol.required') : t('photoProtocol.optional')}
                  </Badge>{' '}
                  {captured ? <Badge tone="success">{t('partnerPortal.captured')}</Badge> : null}
                  {captured && captured.outsideGeofence ? (
                    <Badge tone="error">{t('partnerPortal.outside', { meters: captured.distanceMeters ?? 0 })}</Badge>
                  ) : null}
                  {captured && captured.locationMissing ? <Badge tone="warning">{t('partnerPortal.noLocation')}</Badge> : null}
                </p>
                <p>{i18n.exists(instructionKey) ? t(instructionKey) : t('photoProtocol.missingInstruction')}</p>
                {capturing ? (
                  <FileField
                    label={captured ? t('partnerPortal.retake') : t('partnerPortal.take')}
                    accept={acceptFor('INSPECTION_PHOTO')}
                    capture="environment"
                    hint={t('photoProtocol.fileHint', { size: maxMb })}
                    disabled={busySlot !== null}
                    onFile={(file) => void takePhoto(slot.code, file)}
                  />
                ) : null}
                {busySlot === slot.code ? <Loading label={t('photoProtocol.uploading')} /> : null}
              </Card>
            );
          })}
      </div>

      {data.mechanicalCheckOffered && capturing ? (
        <Card title={t('partnerPortal.checklistTitle')}>
          <div className="m-form-grid">
            {data.checklistItems.map((item) => (
              <div key={item.code}>
                <SelectField
                  label={(i18n.exists(item.labelKey) ? t(item.labelKey) : item.code) + (item.required ? ' *' : '')}
                  placeholder={t('common.select')}
                  options={outcomeOptions}
                  value={results[item.code]?.result ?? ''}
                  onChange={(event) => updateResult(item.code, { result: event.target.value as ChecklistOutcome | '' })}
                />
                <TextField
                  label={t('fields.notes')}
                  maxLength={500}
                  value={results[item.code]?.notes ?? ''}
                  onChange={(event) => updateResult(item.code, { notes: event.target.value })}
                />
              </div>
            ))}
          </div>
          <InspectionTiveReference inspectionId={id} />
          <h3>{t('partnerPortal.obdTitle')}</h3>
          <p>{t('obd.import.intro')}</p>
          <div className="m-actions">
            <Button variant="secondary" onClick={() => setImportOpen(true)}>
              {t('obd.import.open')}
            </Button>
          </div>
          {data.obdReport ? (
            <p className="m-field__hint">
              {data.obdReport.noCodes
                ? t('obd.import.lastReportNoCodes', { file: data.obdReport.fileName ?? t('obd.import.pastedText') })
                : t('obd.import.lastReport', { file: data.obdReport.fileName ?? t('obd.import.pastedText'), count: data.obdReport.codeCount })}
            </p>
          ) : null}
          {imported ? <Alert tone="success" title={t('obd.import.done')} /> : null}
          {obd.map((line, index) => (
            <div key={index} className="m-form-grid">
              <TextField
                label={t('partnerPortal.obdCode')}
                value={line.code}
                maxLength={10}
                error={line.code.trim() !== '' && !isValidObdCode(line.code) ? t('validation.obdCode') : undefined}
                hint={
                  line.stored && line.stored.code === line.code
                    ? (line.stored.description ?? t('obd.table.noDescription')) +
                      (line.stored.origin && line.stored.origin !== 'MANUAL' ? ' · ' + t('obd.origin.' + line.stored.origin) : '')
                    : undefined
                }
                onChange={(event) =>
                  updateObd((lines) =>
                    lines.map((current, position) => (position === index ? { ...current, code: event.target.value } : current)),
                  )
                }
              />
              <TextField
                label={t('partnerPortal.obdDescription')}
                value={line.description}
                maxLength={300}
                onChange={(event) =>
                  updateObd((lines) =>
                    lines.map((current, position) => (position === index ? { ...current, description: event.target.value } : current)),
                  )
                }
              />
              <SelectField
                label={t('obd.table.status')}
                options={obdStatusOptions}
                value={line.status}
                onChange={(event) =>
                  updateObd((lines) =>
                    lines.map((current, position) =>
                      position === index ? { ...current, status: event.target.value as ObdCodeStatus } : current,
                    ),
                  )
                }
              />
              {line.stored && line.stored.code === line.code ? <ObdSeverityBadge severity={line.stored.severity} /> : null}
              <Button variant="link" onClick={() => updateObd((lines) => lines.filter((_, position) => position !== index))}>
                {t('partnerPortal.removeObd')}
              </Button>
            </div>
          ))}
          <div className="m-actions">
            <Button variant="secondary" onClick={() => updateObd((lines) => [...lines, { code: '', description: '', status: 'ACTIVE' }])}>
              {t('partnerPortal.addObd')}
            </Button>
            <Button disabled={!obdValid} loading={saveChecklist.isPending} onClick={submitChecklist}>
              {t('partnerPortal.saveChecklist')}
            </Button>
          </div>
          {saveChecklist.isSuccess ? <Alert tone="success" title={t('partnerPortal.checklistSaved')} /> : null}
          <ObdImportDialog
            inspectionId={id}
            open={importOpen}
            onClose={() => setImportOpen(false)}
            onDone={(saved) => {
              // La sesion que devuelve el servidor ya trae los codigos confirmados: se muestran tal cual.
              obdDirty.current = false;
              setObd(mergeObdLines(saved.obdCodes, [], false));
              setImportOpen(false);
              setImported(true);
            }}
          />
        </Card>
      ) : null}

      {capturing ? (
        <div className="m-actions">
          <Button loading={complete.isPending} onClick={() => complete.mutate(id)}>
            {t('partnerPortal.complete')}
          </Button>
        </div>
      ) : null}
      {complete.isSuccess ? <Alert tone="success" title={t('partnerPortal.completed')} /> : null}
    </>
  );
}
