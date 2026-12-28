import { useState } from 'react';
import { useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import { usePurchaseServices, useServicePack, type ServiceSlot, type Uuid } from '@motoria/api';
import { Alert, Button, ErrorAlert, Loading, useBreadcrumbs, useSignIn } from '@motoria/ui';
import { usePageMeta } from '../../seo';
import { HowItWorks, SlotPicker, VehicleHero, useGoToCheckout, useServiceVehicleRef, useServicesFormat } from './servicesUi';
import './servicios.css';

// Pack mixto de Motoria (add-servicios-carro): productos de Accesorios y repuestos más servicios, en un solo cobro.
// El descuento sale de la comisión de Motoria y solo vale comprando el pack completo: se elige la cita de cada
// servicio en el mismo paso y, si alguna hora ya no está libre, no se cobra nada.

export function PackPage() {
  const { t } = useTranslation();
  const auth = useAuth();
  const signIn = useSignIn();
  const { id } = useParams();
  const [vehicle, setVehicle] = useServiceVehicleRef();
  const pack = useServicePack(id, vehicle);
  const purchase = usePurchaseServices();
  const goToCheckout = useGoToCheckout();
  const format = useServicesFormat();
  const [slots, setSlots] = useState<Record<Uuid, ServiceSlot | null>>({});
  const data = pack.data;
  useBreadcrumbs(data ? { current: data.name } : null);
  usePageMeta(data ? { title: data.name + ' | Motoria', description: data.description ?? t('carServices.packs.subtitle') } : null);
  if (pack.isLoading) return <Loading />;
  if (pack.error || !data) return <ErrorAlert error={pack.error} />;
  const services = data.services.flatMap((item) => (item.service ? [{ ...item, service: item.service }] : []));
  const complete = services.length > 0 && services.every((item) => slots[item.service.id]);
  return (
    <div className="m-svc">
      <header className="m-svc__head">
        <span className="m-svc-save">{t('carServices.packs.save', { pct: data.discountPct })}</span>
        <h1>{t('carServices.pack.title', { name: data.name })}</h1>
        {data.description ? <p className="m-svc-muted">{data.description}</p> : null}
      </header>
      <div className="m-svc-cols">
        <div>
          <VehicleHero vehicle={vehicle} onChange={setVehicle} />
          {data.products.length > 0 ? (
            <section className="m-svc-box" aria-labelledby="pack-products">
              <h2 id="pack-products">{t('carServices.packs.products')}</h2>
              <ul className="m-svc-lines">
                {data.products.map((item) => (
                  <li key={item.offerId}>
                    {item.photoUrl ? <img src={item.photoUrl} alt="" /> : <span className="m-svc-lines__ph" aria-hidden="true" />}
                    <span>
                      <b>
                        {item.quantity > 1 ? item.quantity + ' × ' : ''}
                        {item.title}
                      </b>
                      <small>{item.storeName}</small>
                    </span>
                    <span className="m-svc-lines__amount">{format.price(item.lineTotal)}</span>
                  </li>
                ))}
              </ul>
              <p className="m-svc-muted m-svc-small">{t('carServices.pack.productsNote')}</p>
            </section>
          ) : null}
          <section className="m-svc-box" aria-labelledby="pack-services">
            <h2 id="pack-services">{t('carServices.pack.pickSlots')}</h2>
            <p className="m-svc-muted m-svc-small">{t('carServices.pack.pickSlotsHint')}</p>
            {services.map((item) => (
              <div key={item.service.id} className="m-svc-pack-service">
                <p className="m-svc-lines__head">
                  <b>{item.service.title}</b> · {item.service.partner?.name}
                  <span className="m-svc-lines__amount">{item.price !== null ? format.price(item.price) : '—'}</span>
                </p>
                <SlotPicker
                  serviceId={item.service.id}
                  value={slots[item.service.id]?.startsAt ?? null}
                  onChange={(slot) => setSlots((current) => ({ ...current, [item.service.id]: slot }))}
                  label={t('carServices.pack.slotFor', { service: item.service.title })}
                  firstSlot={item.service.nextSlot}
                />
              </div>
            ))}
          </section>
        </div>
        <aside className="m-svc-aside">
          <section className="m-svc-box" aria-labelledby="pack-total">
            <h2 id="pack-total">{t('carServices.detail.summary')}</h2>
            {data.size ? (
              <dl className="m-svc-sum">
                <dt>{t('carServices.packs.listTotal')}</dt>
                <dd>{format.price(data.listTotal)}</dd>
                <dt>{t('carServices.discountReason.PACK')}</dt>
                <dd>−{format.price(data.discount)}</dd>
                <dt>
                  <b>{t('carServices.packs.total')}</b>
                </dt>
                <dd>
                  <b>{format.price(data.total)}</b>
                </dd>
              </dl>
            ) : (
              <Alert tone="info">{t('carServices.packs.chooseSize')}</Alert>
            )}
            {data.size && !data.available ? <Alert tone="warning">{t('carServices.packs.unavailable')}</Alert> : null}
            {purchase.error ? <ErrorAlert error={purchase.error} /> : null}
            {auth.isAuthenticated ? (
              <Button
                disabled={!complete || !data.size || !data.available}
                loading={purchase.isPending}
                onClick={() =>
                  purchase.mutate(
                    {
                      kitId: data.id,
                      services: services.map((item) => ({ serviceId: item.service.id, startsAt: slots[item.service.id]!.startsAt })),
                      vehicle: vehicle ?? {},
                    },
                    { onSuccess: (result) => goToCheckout(result.checkoutUrl) },
                  )
                }
              >
                {t('carServices.pack.buy')}
              </Button>
            ) : (
              <Button onClick={() => signIn()}>{t('carServices.detail.signIn')}</Button>
            )}
            <p className="m-svc-muted m-svc-small">{t('carServices.detail.holdNote')}</p>
          </section>
          <HowItWorks />
        </aside>
      </div>
    </div>
  );
}
