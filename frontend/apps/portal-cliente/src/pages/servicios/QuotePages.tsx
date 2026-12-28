import { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import {
  acceptFor,
  bestQuote,
  useAcceptQuote,
  useCancelQuoteRequest,
  useInspectionDamages,
  useMyQuoteRequest,
  useRequestQuote,
  useServiceInfo,
  useUploadFile,
  type PartnerQuoteView,
  type ServiceSlot,
  type Uuid,
} from '@motoria/api';
import { Alert, Badge, Button, ErrorAlert, FileField, Loading, TextAreaField, useBreadcrumbs, useBuyerLocation, useSignIn } from '@motoria/ui';
import { usePageMeta } from '../../seo';
import { PlacePicker } from './PlacePicker';
import { RatingLabel, SlotPicker, VehicleHero, useGoToCheckout, useServiceVehicleRef, useServicesFormat } from './servicesUi';
import './servicios.css';

// Latonería y pintura (add-servicios-carro): el cliente sube de 3 a 6 fotos del daño y lo describe; la solicitud va a
// los talleres aliados más cercanos a su cantón. Desde un informe de inspección IA propio, «Cotizar este arreglo» trae
// el daño y sus fotos. Después compara precio, plazo y garantía y agenda con uno, pagando en línea.

interface UploadedPhoto {
  id: Uuid;
  preview: string;
}

const MAX_PHOTOS = 6;
const MIN_PHOTOS = 3;

export function QuoteRequestPage() {
  const { t } = useTranslation();
  const auth = useAuth();
  const signIn = useSignIn();
  const [params] = useSearchParams();
  const inspectionId = params.get('inspeccion');
  const [vehicle, setVehicle] = useServiceVehicleRef();
  const info = useServiceInfo();
  const { code } = useBuyerLocation();
  const damages = useInspectionDamages(inspectionId, auth.isAuthenticated);
  const upload = useUploadFile();
  const request = useRequestQuote();
  const format = useServicesFormat();
  const [photos, setPhotos] = useState<UploadedPhoto[]>([]);
  const [description, setDescription] = useState('');
  const [place, setPlace] = useState<string | null>(code);
  const [findingId, setFindingId] = useState<string | null>(params.get('hallazgo'));
  usePageMeta({ title: t('carServices.quote.title') + ' | Motoria', description: t('carServices.seo.description') });
  useEffect(() => () => photos.forEach((photo) => URL.revokeObjectURL(photo.preview)), [photos]);
  const damage = damages.data?.find((item) => item.findingId === findingId) ?? null;
  useEffect(() => {
    if (!findingId && damages.data && damages.data.length > 0) setFindingId(damages.data[0]!.findingId);
  }, [damages.data, findingId]);
  const totalPhotos = photos.length + (damage?.photos.length ?? 0);
  const navigate = useNavigate();
  // Varias fotos de una vez: se suben en orden y solo hasta completar el máximo; si una falla, las demás siguen.
  const addPhotos = async (files: File[]) => {
    const room = Math.max(0, MAX_PHOTOS - totalPhotos);
    for (const file of files.slice(0, room)) {
      try {
        const media = await upload.mutateAsync({ file, kind: 'SERVICE_PHOTO' });
        setPhotos((list) => [...list, { id: media.id, preview: URL.createObjectURL(file) }]);
      } catch {
        // El error queda en upload.error y se muestra bajo las fotos.
      }
    }
  };
  const minimum = damage ? 1 : MIN_PHOTOS;
  const label = (value: string, group: string) => {
    const key = group + '.' + value;
    const text = t(key);
    return text === key ? value : text;
  };
  if (!auth.isAuthenticated) {
    return (
      <div className="m-svc m-svc--narrow">
        <h1>{t('carServices.quote.title')}</h1>
        <p className="m-svc-muted">{t('carServices.quote.subtitle', { hours: info.data?.quoteResponseHours ?? 24 })}</p>
        <Button onClick={() => signIn()}>{t('carServices.quote.signIn')}</Button>
      </div>
    );
  }
  return (
    <div className="m-svc m-svc--narrow">
      <header className="m-svc__head">
        <h1>{t('carServices.quote.title')}</h1>
        <p className="m-svc-muted">{t('carServices.quote.subtitle', { hours: info.data?.quoteResponseHours ?? 24 })}</p>
      </header>
      <VehicleHero vehicle={vehicle} onChange={setVehicle} />
      {damages.data && damages.data.length > 0 ? (
        <fieldset className="m-svc-box m-svc-fieldset">
          <legend>{t('carServices.quote.fromInspection')}</legend>
          <p className="m-svc-muted m-svc-small">{t('carServices.quote.fromInspectionHint')}</p>
          {damages.data.map((item) => (
            <label key={item.findingId} className="m-svc-damage">
              <input type="radio" name="damage" checked={item.findingId === findingId} onChange={() => setFindingId(item.findingId)} />
              <span>
                <b>{t('carServices.quote.damage', { panel: label(item.panel, 'panel'), type: label(item.damageType, 'damageType') })}</b>
                {item.costMin !== null && item.costMax !== null ? (
                  <small> · {t('carServices.quote.estimate', { min: format.price(item.costMin), max: format.price(item.costMax) })}</small>
                ) : null}
              </span>
              <span className="m-svc-thumbs">
                {item.photos.map((photo) => (photo.url ? <img key={photo.mediaId} src={photo.url} alt="" /> : null))}
              </span>
            </label>
          ))}
        </fieldset>
      ) : null}
      <section className="m-svc-box">
        <h2>{t('carServices.quote.photos')}</h2>
        <p className="m-svc-muted m-svc-small">{t('carServices.quote.photosHint')}</p>
        <div className="m-svc-thumbs m-svc-thumbs--big">
          {photos.map((photo) => (
            <figure key={photo.id}>
              <img src={photo.preview} alt="" />
              <button type="button" className="m-btn m-btn--link" onClick={() => setPhotos((list) => list.filter((item) => item.id !== photo.id))}>
                {t('carServices.quote.removePhoto')}
              </button>
            </figure>
          ))}
        </div>
        <p className="m-svc-small">{t('carServices.quote.photoCount', { count: totalPhotos })}</p>
        {totalPhotos < MAX_PHOTOS ? (
          <FileField
            label={upload.isPending ? t('carServices.quote.uploading') : t('carServices.quote.addPhoto')}
            accept={acceptFor('SERVICE_PHOTO')}
            multiple
            buttonLabel={t('carServices.quote.choosePhotos')}
            disabled={upload.isPending}
            onFile={() => undefined}
            onFiles={(files) => void addPhotos(files)}
          />
        ) : null}
        {upload.error ? <ErrorAlert error={upload.error} /> : null}
      </section>
      <section className="m-svc-box">
        <TextAreaField
          label={t('carServices.quote.description')}
          hint={t('carServices.quote.descriptionHint')}
          value={description}
          maxLength={1000}
          onChange={(event) => setDescription(event.target.value)}
        />
        <PlacePicker label={t('carServices.quote.place')} hint={t('carServices.quote.placeHint')} value={place} onChange={setPlace} />
        <p className="m-svc-muted m-svc-small">{t('carServices.quote.privacy')}</p>
        {request.error ? <ErrorAlert error={request.error} /> : null}
        {request.data ? (
          <Alert tone="success">
            {t('carServices.quote.sent', { code: request.data.code, count: request.data.sent })}{' '}
            <Link to={'/mis-servicios/cotizaciones/' + encodeURIComponent(request.data.id)}>{t('carServices.mine.compare')}</Link>
          </Alert>
        ) : (
          <Button
            disabled={totalPhotos < minimum || description.trim().length < 10 || !place || upload.isPending}
            loading={request.isPending}
            onClick={() =>
              request.mutate(
                {
                  category: 'BODY_PAINT',
                  description: description.trim(),
                  photos: photos.map((photo) => photo.id),
                  vehicle: vehicle ?? {},
                  placeCode: place,
                  inspectionId: damage ? inspectionId : null,
                  findingId: damage ? damage.findingId : null,
                },
                {
                  // Va directo a la cotización creada, donde llegan las respuestas de los talleres.
                  onSuccess: (created) =>
                    navigate('/mis-servicios/cotizaciones/' + encodeURIComponent(created.id), { state: { justSent: created.sent } }),
                },
              )
            }
          >
            {t('carServices.quote.send')}
          </Button>
        )}
      </section>
    </div>
  );
}

function QuoteRow({ quote, best, chosen, onChoose }: { quote: PartnerQuoteView; best: boolean; chosen: boolean; onChoose: () => void }) {
  const { t } = useTranslation();
  const format = useServicesFormat();
  return (
    <div className={best ? 'm-svc-q m-svc-q--best m-svc-q--row' : 'm-svc-q m-svc-q--row'}>
      <div>
        <b>{quote.partner?.name}</b> {best ? <Badge tone="success">{t('carServices.compare.best')}</Badge> : null}
        <div className="m-svc-q__t">
          <RatingLabel partner={quote.partner} />
          {quote.partner?.distanceKm !== null && quote.partner?.distanceKm !== undefined ? ' · ' + t('carServices.card.distance', { km: quote.partner.distanceKm }) : ''}
          {quote.workDays ? ' · ' + t('carServices.compare.days', { count: quote.workDays }) : ''}
          {quote.warranty ? ' · ' + t('carServices.compare.warranty', { text: quote.warranty }) : ''}
        </div>
        {quote.note ? <p className="m-svc-small">{quote.note}</p> : null}
        {quote.status === 'DECLINED' ? <p className="m-svc-small m-svc-muted">{t('carServices.compare.declined')}</p> : null}
      </div>
      <div className="m-svc-q__end">
        {quote.price !== null ? <b>{format.price(quote.price)}</b> : null}
        {quote.status === 'ANSWERED' ? (
          <Button variant={chosen ? 'primary' : 'secondary'} onClick={onChoose}>
            {t('carServices.compare.choose')}
          </Button>
        ) : (
          <Badge tone="neutral">{t('carServices.partnerQuoteStatus.' + quote.status)}</Badge>
        )}
      </div>
    </div>
  );
}

export function QuoteComparePage() {
  const { t } = useTranslation();
  const { id } = useParams();
  const request = useMyQuoteRequest(id);
  const accept = useAcceptQuote();
  const cancel = useCancelQuoteRequest();
  const goToCheckout = useGoToCheckout();
  const format = useServicesFormat();
  const [chosen, setChosen] = useState<PartnerQuoteView | null>(null);
  const [slot, setSlot] = useState<ServiceSlot | null>(null);
  const data = request.data;
  // Al llegar recién enviada la solicitud (QuoteRequestPage) se confirma a cuántos talleres fue.
  const sentState = (useLocation().state as { justSent?: unknown } | null)?.justSent;
  const justSent = typeof sentState === 'number' ? sentState : null;
  useBreadcrumbs(data ? { current: data.code } : null);
  if (request.isLoading) return <Loading />;
  if (request.error || !data) return <ErrorAlert error={request.error} />;
  const best = bestQuote(data.quotes);
  return (
    <div className="m-svc m-svc--narrow">
      <header className="m-svc__head">
        <h1>{t('carServices.compare.title', { code: data.code })}</h1>
        <p className="m-svc-muted">
          {data.vehicleTitle} · {t('carServices.size.' + data.size)} · {data.placeName}
        </p>
        <Badge tone={data.status === 'OPEN' ? 'info' : 'neutral'}>{t('carServices.quoteStatus.' + data.status)}</Badge>
      </header>
      {justSent !== null ? <Alert tone="success">{t('carServices.quote.justSent', { count: justSent })}</Alert> : null}
      <section className="m-svc-box">
        <p>{data.description}</p>
        <div className="m-svc-thumbs m-svc-thumbs--big">
          {data.photos.map((photo) => (photo.url ? <img key={photo.mediaId} src={photo.url} alt="" /> : null))}
        </div>
        {data.status === 'OPEN' ? (
          <p className="m-svc-small m-svc-muted">
            {t('carServices.compare.waiting', { answered: data.answered, sent: data.sent, when: format.crDateTime(data.respondBy) })}
          </p>
        ) : null}
      </section>
      <section className="m-svc-box" aria-label={t('carServices.mine.quotes')}>
        {data.quotes.length === 0 ? <p className="m-svc-muted">{t('carServices.compare.none')}</p> : null}
        {data.quotes.map((quote) => (
          <QuoteRow
            key={quote.id}
            quote={quote}
            best={quote.id === best?.id}
            chosen={quote.id === chosen?.id}
            onChoose={() => {
              setChosen(quote);
              setSlot(null);
            }}
          />
        ))}
      </section>
      {data.status === 'BOOKED' ? <Alert tone="info">{t('carServices.compare.booked')}</Alert> : null}
      {chosen && data.status === 'OPEN' && chosen.serviceId ? (
        <QuoteBooking
          quote={chosen}
          serviceId={chosen.serviceId}
          slot={slot}
          onSlot={setSlot}
          pending={accept.isPending}
          error={accept.error}
          onAccept={() =>
            slot && accept.mutate({ requestId: data.id, quoteId: chosen.id, startsAt: slot.startsAt }, { onSuccess: (booking) => goToCheckout(booking.checkoutUrl) })
          }
        />
      ) : null}
      {data.status === 'OPEN' ? (
        <Button variant="link" loading={cancel.isPending} onClick={() => cancel.mutate(data.id)}>
          {t('carServices.compare.cancel')}
        </Button>
      ) : null}
    </div>
  );
}

/** La agenda del servicio del taller elegido; el backend vuelve a validar la hora y el precio cotizado al aceptar. */
function QuoteBooking({
  quote,
  serviceId,
  slot,
  onSlot,
  onAccept,
  pending,
  error,
}: {
  quote: PartnerQuoteView;
  serviceId: Uuid;
  slot: ServiceSlot | null;
  onSlot: (slot: ServiceSlot | null) => void;
  onAccept: () => void;
  pending: boolean;
  error: unknown;
}) {
  const { t } = useTranslation();
  const format = useServicesFormat();
  return (
    <section className="m-svc-box" aria-label={t('carServices.compare.pickDate')}>
      <h2>
        {quote.partner?.name} · {format.price(quote.price)}
      </h2>
      <SlotPicker serviceId={serviceId} value={slot?.startsAt ?? null} onChange={onSlot} label={t('carServices.compare.pickDate')} />
      {error ? <ErrorAlert error={error} /> : null}
      <Button disabled={!slot} loading={pending} onClick={onAccept}>
        {t('carServices.detail.pay')}
      </Button>
      <p className="m-svc-muted m-svc-small">{t('carServices.detail.holdNote')}</p>
    </section>
  );
}

