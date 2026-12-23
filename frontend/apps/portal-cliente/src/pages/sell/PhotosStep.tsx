import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import {
  acceptFor,
  useDeleteListingPhoto,
  useListing,
  usePhotoProtocol,
  vehicleFamily,
  useSetListingPhoto,
  useUploadFile,
  useUploadLimits,
  type ListingPhoto,
  type PhotoSlot,
  type PhotoSlotCode,
} from '@motoria/api';
import {
  Alert,
  Badge,
  Button,
  Card,
  ComboboxField,
  ErrorAlert,
  FileField,
  Loading,
  useErrorMessage,
} from '@motoria/ui';
import { appConfig, captureConfig } from '../../config';
import type { WizardProps } from './wizard';
import { ArGuide } from './capture/ArGuide';
import { GuidedCamera } from './capture/GuidedCamera';
import { PhotoCheckStatus } from './capture/PhotoCheckStatus';
import { SLOT_GUIDES } from './capture/slotGuides';
import { isImmersiveArSupported } from './capture/webxr';

type CaptureMode = 'idle' | 'camera' | 'ar';

function SlotCard({
  slot,
  listingId,
  photo,
  localPreview,
  onPreview,
  arAvailable,
}: {
  slot: PhotoSlot;
  listingId: string;
  photo: ListingPhoto | undefined;
  /** Vista previa local (URL de objeto del archivo elegido), nunca una URL privada del servidor. */
  localPreview: string | undefined;
  onPreview: (code: PhotoSlotCode, file: File | null) => void;
  arAvailable: boolean;
}) {
  const { t } = useTranslation();
  const limits = useUploadLimits();
  const upload = useUploadFile();
  const setPhoto = useSetListingPhoto();
  const removePhoto = useDeleteListingPhoto();
  const [mode, setMode] = useState<CaptureMode>('idle');
  const label = t('photoProtocol.slots.' + slot.code + '.label');
  const fallbackInstruction = t('photoProtocol.slots.' + slot.code + '.instruction');
  const busy = upload.isPending || setPhoto.isPending;
  const preview = localPreview ?? photo?.publicUrl ?? undefined;
  const offersAr = arAvailable && SLOT_GUIDES[slot.code].ar !== null;

  // Al adjuntar, el servidor valida el angulo en la misma solicitud y la respuesta ya trae el resultado (design D2).
  const onFile = (file: File) => {
    setMode('idle');
    // Un error anterior (p. ej. poca resolución) no debe quedar a la vista mientras se sube la foto nueva.
    setPhoto.reset();
    removePhoto.reset();
    upload.mutate(
      { file, kind: 'LISTING_PHOTO', photoSlot: slot.code },
      {
        onSuccess: (media) =>
          setPhoto.mutate(
            { listingId, slot: slot.code, mediaId: media.id },
            { onSuccess: () => onPreview(slot.code, file) },
          ),
      },
    );
  };

  const retryCheck = () => {
    if (photo?.mediaId) {
      setPhoto.mutate({ listingId, slot: slot.code, mediaId: photo.mediaId });
    }
  };

  return (
    <article className="m-card">
      <h3 className="m-card__title">
        {label}{' '}
        <Badge tone={slot.required ? 'warning' : 'neutral'}>
          {slot.required ? t('photoProtocol.required') : t('photoProtocol.optional')}
        </Badge>
      </h3>
      <p>{t(slot.instructionKey, { defaultValue: fallbackInstruction })}</p>
      {photo ? (
        <>
          {preview ? <img className="m-photo" src={preview} alt={label} /> : null}
          <PhotoCheckStatus photo={photo} onRetry={retryCheck} retrying={setPhoto.isPending} />
          <Button
            variant="secondary"
            loading={removePhoto.isPending}
            onClick={() =>
              removePhoto.mutate({ listingId, slot: slot.code }, { onSuccess: () => onPreview(slot.code, null) })
            }
          >
            {t('photoProtocol.remove')}
          </Button>
        </>
      ) : null}
      <div className="m-actions">
        <Button onClick={() => setMode('camera')} disabled={busy}>
          {photo ? t('capture.retake') : t('capture.open')}
        </Button>
        {offersAr ? (
          <Button variant="secondary" onClick={() => setMode('ar')} disabled={busy}>
            {t('capture.ar.start')}
          </Button>
        ) : null}
      </div>
      <FileField
        label={photo ? t('photoProtocol.replace') : t('photoProtocol.choose')}
        hint={t('photoProtocol.fileHint', { size: Math.round(limits.maxPhotoBytes / 1048576) })}
        accept={acceptFor('LISTING_PHOTO')}
        buttonLabel={t('photoProtocol.chooseButton')}
        disabled={busy}
        onFile={onFile}
      />
      {busy ? <Loading label={upload.isPending ? t('photoProtocol.uploading') : t('photoAngle.status.PENDING')} /> : null}
      <ErrorAlert error={upload.error ?? setPhoto.error ?? removePhoto.error} />
      {mode === 'camera' ? <GuidedCamera slot={slot.code} onCapture={onFile} onCancel={() => setMode('idle')} /> : null}
      {mode === 'ar' ? (
        <ArGuide slot={slot.code} onArrived={() => setMode('camera')} onExit={() => setMode('idle')} />
      ) : null}
    </article>
  );
}

/** La RA solo se ofrece con la bandera VITE_AR_ENABLED y si el navegador soporta immersive-ar (design D9). */
function useArAvailable(): boolean {
  const [available, setAvailable] = useState(false);
  useEffect(() => {
    if (!captureConfig.arEnabled) return undefined;
    let active = true;
    void isImmersiveArSupported().then((supported) => {
      if (active) setAvailable(supported);
    });
    return () => {
      active = false;
    };
  }, []);
  return available;
}

interface QueueFailure {
  slot: PhotoSlotCode;
  error: unknown;
}

/**
 * Cola de subida de la sesion encadenada y de la carga de varias fotos: sube una foto tras otra (archivo y despues la
 * asignacion al angulo, que valida el servidor) sin detener la camara. Lo que falla queda anotado con su angulo.
 */
function usePhotoQueue(listingId: string | undefined, onPreview: (code: PhotoSlotCode, file: File | null) => void) {
  const upload = useUploadFile();
  const setPhoto = useSetListingPhoto();
  const chain = useRef<Promise<void>>(Promise.resolve());
  const alive = useRef(true);
  useEffect(
    () => () => {
      alive.current = false;
    },
    [],
  );
  const [queued, setQueued] = useState<PhotoSlotCode[]>([]);
  const [failures, setFailures] = useState<QueueFailure[]>([]);
  const uploadAsync = upload.mutateAsync;
  const setPhotoAsync = setPhoto.mutateAsync;

  const enqueue = (slot: PhotoSlotCode, file: File) => {
    if (!listingId) return;
    setQueued((current) => [...current, slot]);
    setFailures((current) => current.filter((failure) => failure.slot !== slot));
    chain.current = chain.current.then(async () => {
      try {
        const media = await uploadAsync({ file, kind: 'LISTING_PHOTO', photoSlot: slot });
        await setPhotoAsync({ listingId, slot, mediaId: media.id });
        if (alive.current) onPreview(slot, file);
      } catch (error) {
        if (alive.current) setFailures((current) => [...current, { slot, error }]);
      } finally {
        if (alive.current) setQueued((current) => current.filter((_, index) => index !== current.indexOf(slot)));
      }
    });
  };

  return { enqueue, queued, failures };
}

interface BatchItem {
  id: string;
  file: File;
  url: string;
  slot: PhotoSlotCode | '';
}

/** Vista de escritorio o galeria: se usa cuando el dispositivo no es tactil o no tiene camara trasera a mano. */
function prefersCamera(): boolean {
  if (typeof window === 'undefined') return false;
  const coarse = typeof window.matchMedia === 'function' && window.matchMedia('(pointer: coarse)').matches;
  const touch = typeof navigator !== 'undefined' && navigator.maxTouchPoints > 0;
  return coarse || (touch && window.innerWidth < 900);
}

export function PhotosStep({ listingId, go }: WizardProps) {
  const { t } = useTranslation();
  const listing = useListing(listingId);
  // Las motos, los cuadraciclos y las casas rodantes tienen su propio protocolo de tomas (add-motos-cuadraciclos,
  // add-casas-rodantes).
  const protocol = usePhotoProtocol(appConfig.country, Boolean(listing.data), vehicleFamily(listing.data?.category));
  const arAvailable = useArAvailable();
  const [previews, setPreviews] = useState<Partial<Record<PhotoSlotCode, string>>>({});
  const created = useRef<string[]>([]);
  const errorMessage = useErrorMessage();
  const [session, setSession] = useState(false);
  const [skipped, setSkipped] = useState<PhotoSlotCode[]>([]);
  const [batch, setBatch] = useState<BatchItem[]>([]);
  const [camFirst] = useState(prefersCamera);
  const onPreview = (code: PhotoSlotCode, file: File | null) => {
    const url = file ? URL.createObjectURL(file) : null;
    if (url) created.current.push(url);
    setPreviews((current) => {
      const next = { ...current };
      if (url) next[code] = url;
      else delete next[code];
      return next;
    });
  };
  const queue = usePhotoQueue(listingId, onPreview);

  useEffect(
    () => () => {
      created.current.forEach((url) => URL.revokeObjectURL(url));
    },
    [],
  );

  if (!listingId) return null;
  if (protocol.isLoading || listing.isLoading) return <Loading />;
  if (!protocol.data) return <ErrorAlert error={protocol.error} />;
  if (!listing.data) return <ErrorAlert error={listing.error} />;

  // Las tomas ya guardadas vienen en el anuncio del dueno, incluidas las privadas (D9.1 punto 2).
  const photos = new Map<PhotoSlotCode, ListingPhoto>(listing.data.photos.map((photo) => [photo.slot, photo]));

  const missing = protocol.data.filter((slot) => slot.required && !photos.has(slot.code));
  // Una foto en MISMATCH o rechazada por el analista bloquea el envio a revision (LISTING_PHOTOS_TO_REPEAT).
  const toRepeat = listing.data.photos.filter((photo) => photo.mustBeRepeated === true);
  const slotLabel = (code: PhotoSlotCode) => t('photoProtocol.slots.' + code + '.label');

  // Sesion encadenada: primero las obligatorias pendientes y despues las opcionales, en el orden del protocolo. Una
  // toma ya tomada en esta sesion (subiendose) o dejada para despues no se vuelve a pedir.
  const required = protocol.data.filter((slot) => slot.required);
  const repeatSlots = new Set(toRepeat.map((photo) => photo.slot));
  const isPending = (code: PhotoSlotCode) =>
    (!photos.has(code) || repeatSlots.has(code)) && !queue.queued.includes(code) && !skipped.includes(code);
  const sessionOrder = [
    ...required.filter((slot) => isPending(slot.code)),
    ...protocol.data.filter((slot) => !slot.required && isPending(slot.code)),
  ].map((slot) => slot.code);
  const requiredDone = required.filter((slot) => !isPending(slot.code) && !skipped.includes(slot.code)).length;
  const startSession = () => {
    setSkipped([]);
    setSession(true);
  };
  const sessionSlot = session ? sessionOrder[0] : undefined;
  const sessionIsRequired = sessionSlot ? required.some((slot) => slot.code === sessionSlot) : false;
  const pendingToTake = protocol.data.filter(
    (slot) => (!photos.has(slot.code) || repeatSlots.has(slot.code)) && !queue.queued.includes(slot.code),
  );

  // Varias fotos de la galeria: a cada una se le asigna su angulo a mano (por defecto, los pendientes en orden).
  const addBatch = (files: File[]) => {
    const taken = new Set(batch.map((item) => item.slot));
    // Primero las obligatorias pendientes y despues las opcionales, como en la sesion con la camara.
    const free = [...pendingToTake.filter((slot) => slot.required), ...pendingToTake.filter((slot) => !slot.required)]
      .map((slot) => slot.code)
      .filter((code) => !taken.has(code));
    const items = files.map((file, index) => {
      const url = URL.createObjectURL(file);
      created.current.push(url);
      return { id: String(Date.now()) + '-' + String(index) + '-' + file.name, file, url, slot: free[index] ?? ('' as const) };
    });
    setBatch((current) => [...current, ...items]);
  };
  const batchSlots = batch.map((item) => item.slot).filter((slot) => slot !== '');
  const batchDuplicated = new Set(batchSlots).size !== batchSlots.length;
  const batchUnassigned = batch.some((item) => item.slot === '');
  const uploadBatch = () => {
    for (const item of batch) if (item.slot !== '') queue.enqueue(item.slot, item.file);
    setBatch([]);
  };
  const slotOptions = protocol.data.map((slot) => ({
    value: slot.code,
    label: slotLabel(slot.code) + (photos.has(slot.code) ? ' ' + t('sell.photos.batch.replaces') : ''),
  }));

  return (
    <>
      <Card title={t('sell.photos.title')}>
        <p>{t('sell.photos.body')}</p>
        <div className="m-photo-progress" aria-live="polite">
          <span className="m-photo-progress__count">
            {t('sell.photos.progress', { done: required.length - missing.length, total: required.length })}
          </span>
          {queue.queued.length > 0 ? <Loading label={t('sell.photos.uploadingCount', { count: queue.queued.length })} /> : null}
        </div>
        <div className="m-actions">
          <Button
            variant={camFirst ? 'primary' : 'secondary'}
            onClick={startSession}
            disabled={pendingToTake.length === 0}
          >
            {missing.length < required.length ? t('sell.photos.session.resume') : t('sell.photos.session.start')}
          </Button>
        </div>
        <p className="m-field__hint">{t('sell.photos.session.hint')}</p>
        <ul>
          <li>{t('sell.photos.tipGuide')}</li>
          <li>{t('sell.photos.tipLight')}</li>
          <li>{t('sell.photos.tipFrame')}</li>
          <li>{t('sell.photos.tipOdometer')}</li>
        </ul>
        <FileField
          label={t('sell.photos.batch.label')}
          hint={t('sell.photos.batch.hint')}
          accept={acceptFor('LISTING_PHOTO')}
          buttonLabel={t('sell.photos.batch.button')}
          multiple
          onFile={(file) => addBatch([file])}
          onFiles={addBatch}
        />
        {batch.length > 0 ? (
          <>
            <ul className="m-photo-batch">
              {batch.map((item) => (
                <li key={item.id} className="m-photo-batch__item">
                  <img className="m-photo-batch__thumb" src={item.url} alt={item.file.name} />
                  <div>
                    <ComboboxField
                      label={t('sell.photos.batch.angleOf', { name: item.file.name })}
                      placeholder={t('sell.photos.batch.chooseAngle')}
                      options={slotOptions}
                      value={item.slot}
                      onChange={(event) =>
                        setBatch((current) =>
                          current.map((other) =>
                            other.id === item.id ? { ...other, slot: event.target.value as PhotoSlotCode | '' } : other,
                          ),
                        )
                      }
                    />
                    <Button
                      variant="link"
                      onClick={() => setBatch((current) => current.filter((other) => other.id !== item.id))}
                    >
                      {t('sell.photos.batch.discard')}
                    </Button>
                  </div>
                </li>
              ))}
            </ul>
            {batchDuplicated ? <Alert tone="warning" title={t('sell.photos.batch.duplicated')} /> : null}
            {batchUnassigned ? <Alert tone="warning" title={t('sell.photos.batch.unassigned')} /> : null}
            <div className="m-actions">
              <Button onClick={uploadBatch} disabled={batchDuplicated || batchUnassigned}>
                {t('sell.photos.batch.upload', { count: batch.length })}
              </Button>
              <Button variant="secondary" onClick={() => setBatch([])}>
                {t('sell.photos.batch.clear')}
              </Button>
            </div>
          </>
        ) : null}
        {queue.failures.length > 0 ? (
          <Alert tone="error" title={t('sell.photos.failedTitle', { count: queue.failures.length })}>
            <ul>
              {queue.failures.map((failure) => (
                <li key={failure.slot}>
                  <strong>{slotLabel(failure.slot)}:</strong> {errorMessage(failure.error)}
                </li>
              ))}
            </ul>
          </Alert>
        ) : null}
      </Card>
      {sessionSlot ? (
        <GuidedCamera
          slot={sessionSlot}
          chain={
            sessionIsRequired
              ? t('capture.chain.counter', { current: Math.min(requiredDone + 1, required.length), total: required.length })
              : t('capture.chain.optional')
          }
          onCapture={(file) => queue.enqueue(sessionSlot, file)}
          onSkip={() => setSkipped((current) => [...current, sessionSlot])}
          onCancel={() => setSession(false)}
        />
      ) : null}
      {session && !sessionSlot ? (
        <Alert tone="success" title={t('sell.photos.session.done')}>
          <Button variant="secondary" onClick={() => setSession(false)}>
            {t('common.close')}
          </Button>
        </Alert>
      ) : null}
      <h2>{t('sell.photos.oneByOne')}</h2>
      <div className="m-grid">
        {protocol.data.map((slot) => (
          <SlotCard
            key={slot.code}
            slot={slot}
            listingId={listingId}
            photo={photos.get(slot.code)}
            localPreview={previews[slot.code]}
            onPreview={onPreview}
            arAvailable={arAvailable}
          />
        ))}
      </div>
      {missing.length > 0 ? (
        <Alert tone="warning" title={t('sell.photos.missingTitle', { count: missing.length })}>
          <p>{missing.map((slot) => t('photoProtocol.slots.' + slot.code + '.label')).join(', ')}</p>
        </Alert>
      ) : null}
      {toRepeat.length > 0 ? (
        <Alert tone="error" title={t('sell.photos.repeatTitle', { count: toRepeat.length })}>
          <p>{toRepeat.map((photo) => t('photoProtocol.slots.' + photo.slot + '.label')).join(', ')}</p>
        </Alert>
      ) : null}
      {missing.length === 0 && toRepeat.length === 0 ? <Alert tone="success" title={t('sell.photos.complete')} /> : null}
      <div className="m-actions">
        {/* Con las fotos completas y ninguna por repetir se consulta el registro por placa (add-consulta-credid-vehiculos). */}
        <Button onClick={() => go('equipment')} disabled={missing.length > 0 || toRepeat.length > 0}>
          {t('common.continue')}
        </Button>
        <Button variant="secondary" onClick={() => go('data')}>
          {t('common.back')}
        </Button>
      </div>
    </>
  );
}
