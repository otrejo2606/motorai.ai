import { useTranslation } from 'react-i18next';
import { useAuth } from 'react-oidc-context';
import { useSellerWhatsapp, verifyRequestHref } from '@motoria/api';
import { ErrorAlert, useSignIn } from '@motoria/ui';
import { SafetyTipsNote } from './SafetyTips';
import './contact-buttons.css';

export interface ContactButtonsProps {
  listingId: string;
  name: string;
  /** Codigo corto del anuncio («MOT-2587»). */
  code: string | null | undefined;
  /** El vendedor eligio recibir compradores por WhatsApp en este anuncio. */
  sellerWhatsapp: boolean;
  /** Numero de WhatsApp de Motoria (VITE_MOTORIA_WHATSAPP); vacio lleva a /verificar. */
  motoriaWhatsapp: string;
  /** Registra el clic de salida de «Pedir verificacion». */
  onVerify?: () => void;
}

/**
 * «Escribir al vendedor» (M3): sin sesion pide iniciar sesion y vuelve a la misma pagina; con sesion pide el enlace al
 * backend (con el token y el limite diario) y abre WhatsApp.
 */
export function useOpenSellerWhatsapp(listingId: string) {
  const auth = useAuth();
  const signIn = useSignIn();
  const whatsapp = useSellerWhatsapp();
  const open = () => {
    if (!auth.isAuthenticated) {
      signIn();
      return;
    }
    whatsapp.mutate(listingId, { onSuccess: ({ url }) => window.location.assign(url) });
  };
  return { open, whatsapp };
}

/**
 * Dos botones distintos en la ficha (add-plan-maestro-comercial D2): «Escribir al vendedor» abre el WhatsApp del
 * vendedor o la agencia (el enlace lo da el backend solo con sesion y con limite diario: el numero no se publica y el
 * clic se cuenta; sin sesion se pide iniciar sesion y se vuelve a la ficha) y «Pedir
 * verificacion» abre el WhatsApp de Motoria con el codigo del anuncio. Sin WhatsApp del vendedor se mantiene el contacto
 * actual (agendar una cita en esta misma pagina).
 */
export function ContactButtons({
  listingId,
  name,
  code,
  sellerWhatsapp,
  motoriaWhatsapp,
  onVerify,
}: ContactButtonsProps) {
  const { t } = useTranslation();
  const auth = useAuth();
  const { open: openSeller, whatsapp } = useOpenSellerWhatsapp(listingId);
  const verifyHref = verifyRequestHref(motoriaWhatsapp, name, code);
  const external = verifyHref.startsWith('https://');
  return (
    <section className="m-contact" aria-label={t('commercial.contact.label')}>
      <ul className="m-contact__list">
        <li>
          {sellerWhatsapp ? (
            <button
              type="button"
              className="m-contact__btn m-contact__btn--seller"
              onClick={openSeller}
              disabled={whatsapp.isPending}
              aria-label={t('commercial.contact.sellerLabel')}
            >
              {t('commercial.contact.seller')}
            </button>
          ) : (
            <a className="m-contact__btn m-contact__btn--seller" href="#agendar">
              {t('commercial.contact.sellerNoWhatsapp')}
            </a>
          )}
          <p className="m-contact__hint">
            {!sellerWhatsapp
              ? t('commercial.contact.sellerNoWhatsappHint')
              : auth.isAuthenticated
                ? t('commercial.contact.sellerHint')
                : t('commercial.contact.sellerSignIn')}
          </p>
          {whatsapp.error ? <ErrorAlert error={whatsapp.error} /> : null}
        </li>
        <li>
          <a
            className="m-contact__btn m-contact__btn--verify"
            href={verifyHref}
            target={external ? '_blank' : undefined}
            rel={external ? 'noopener noreferrer' : undefined}
            aria-label={external ? t('commercial.contact.verifyLabel') : undefined}
            onClick={() => onVerify?.()}
          >
            {t('commercial.contact.verify')}
          </a>
          <p className="m-contact__hint">{t('commercial.contact.verifyHint')}</p>
        </li>
      </ul>
      <SafetyTipsNote />
    </section>
  );
}
