import { useTranslation } from 'react-i18next';
import { sellerWhatsappHref, verifyRequestHref } from '@motoria/api';
import { SafetyTipsNote } from './SafetyTips';
import './contact-buttons.css';

export interface ContactButtonsProps {
  listingId: string;
  name: string;
  /** Codigo corto del anuncio («MOT-2587»). */
  code: string | null | undefined;
  /** El vendedor eligio recibir compradores por WhatsApp en este anuncio. */
  sellerWhatsapp: boolean;
  apiBaseUrl: string;
  /** Numero de WhatsApp de Motoria (VITE_MOTORIA_WHATSAPP); vacio lleva a /verificar. */
  motoriaWhatsapp: string;
  /** Registra el clic de salida de «Pedir verificacion». */
  onVerify?: () => void;
}

/**
 * Dos botones distintos en la ficha (add-plan-maestro-comercial D2): «Escribir al vendedor» abre el WhatsApp del
 * vendedor o la agencia (el enlace pasa por el backend: el numero no se publica y el clic se cuenta) y «Pedir
 * verificacion» abre el WhatsApp de Motoria con el codigo del anuncio. Sin WhatsApp del vendedor se mantiene el contacto
 * actual (agendar una cita en esta misma pagina).
 */
export function ContactButtons({
  listingId,
  name,
  code,
  sellerWhatsapp,
  apiBaseUrl,
  motoriaWhatsapp,
  onVerify,
}: ContactButtonsProps) {
  const { t } = useTranslation();
  const verifyHref = verifyRequestHref(motoriaWhatsapp, name, code);
  const external = verifyHref.startsWith('https://');
  return (
    <section className="m-contact" aria-label={t('commercial.contact.label')}>
      <ul className="m-contact__list">
        <li>
          {sellerWhatsapp ? (
            <a
              className="m-contact__btn m-contact__btn--seller"
              href={sellerWhatsappHref(apiBaseUrl, listingId)}
              target="_blank"
              rel="noopener noreferrer"
              aria-label={t('commercial.contact.sellerLabel')}
            >
              {t('commercial.contact.seller')}
            </a>
          ) : (
            <a className="m-contact__btn m-contact__btn--seller" href="#agendar">
              {t('commercial.contact.sellerNoWhatsapp')}
            </a>
          )}
          <p className="m-contact__hint">
            {sellerWhatsapp ? t('commercial.contact.sellerHint') : t('commercial.contact.sellerNoWhatsappHint')}
          </p>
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
