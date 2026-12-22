import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import { useInstallations, usePurchaseServices, type Installation, type ServiceSlot } from '@motoria/api';
import { Button, ErrorAlert, useSignIn } from '@motoria/ui';
import { SlotPicker, useGoToCheckout, useServicesFormat, vehicleFromParams } from './servicesUi';
import './servicios.css';

// «+ Instalación en <Taller> ₡X» (add-servicios-carro): un producto que se instala puede comprarse con la cita en un
// taller aliado, producto e instalación en un solo cobro. Sin hora libre no se cobra nada.

export function InstallOffer({ offerId, quantity }: { offerId: string; quantity: number }) {
  const { t } = useTranslation();
  const auth = useAuth();
  const signIn = useSignIn();
  const vehicle = vehicleFromParams(new URLSearchParams(window.location.search));
  const installations = useInstallations(offerId, vehicle);
  const purchase = usePurchaseServices();
  const goToCheckout = useGoToCheckout();
  const format = useServicesFormat();
  const [chosen, setChosen] = useState<Installation | null>(null);
  const [slot, setSlot] = useState<ServiceSlot | null>(null);
  const options = installations.data ?? [];
  if (options.length === 0) return null;
  return (
    <section className="m-parts-box m-svc-install" aria-label={t('carServices.install.hint')}>
      {options.map((option) => (
        <label key={option.service.id} className="m-parts-filter__check">
          <input
            type="radio"
            name="svc-install"
            checked={chosen?.service.id === option.service.id}
            onChange={() => {
              setChosen(option);
              setSlot(null);
            }}
          />
          <span>
            {t('carServices.install.title', { partner: option.service.partner?.name ?? '' })}{' '}
            <b>{option.price !== null ? format.price(option.price) : format.price(option.service.fromPrice)}</b>
          </span>
        </label>
      ))}
      <p className="m-parts__sub">{t('carServices.install.hint')}</p>
      {chosen ? (
        <>
          <SlotPicker serviceId={chosen.service.id} value={slot?.startsAt ?? null} onChange={setSlot} label={t('carServices.install.pick')} firstSlot={chosen.service.nextSlot} />
          {purchase.error ? <ErrorAlert error={purchase.error} /> : null}
          {auth.isAuthenticated ? (
            <Button
              disabled={!slot}
              loading={purchase.isPending}
              onClick={() =>
                slot &&
                purchase.mutate(
                  { offerId, quantity, services: [{ serviceId: chosen.service.id, startsAt: slot.startsAt }], vehicle: vehicle ?? {} },
                  { onSuccess: (result) => goToCheckout(result.checkoutUrl) },
                )
              }
            >
              {t('carServices.install.buy')}
            </Button>
          ) : (
            <Button onClick={() => signIn()}>{t('carServices.detail.signIn')}</Button>
          )}
        </>
      ) : null}
    </section>
  );
}
