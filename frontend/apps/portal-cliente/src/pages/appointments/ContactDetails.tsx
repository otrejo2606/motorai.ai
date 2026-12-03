import { useTranslation } from 'react-i18next';
import type { Contact } from '@motoria/api';

/** Nombre, telefono y correo de una parte, con enlaces para llamar o escribir (44 px de alto en movil). */
export function ContactDetails({ title, contact }: { title: string; contact: Contact }) {
  const { t } = useTranslation();
  const missing = t('appointments.contactMissing');
  return (
    <div className="m-appt-contact">
      <h4 className="m-appt-contact__title">{title}</h4>
      <dl className="m-appt-dl">
        <dt>{t('appointments.contactName')}</dt>
        <dd>{contact.fullName || missing}</dd>
        <dt>{t('appointments.contactPhone')}</dt>
        <dd>
          {contact.phone ? (
            <a className="m-appt-link" href={'tel:' + contact.phone.replace(/[^0-9+]/g, '')}>
              {contact.phone}
            </a>
          ) : (
            missing
          )}
        </dd>
        <dt>{t('appointments.contactEmail')}</dt>
        <dd>
          {contact.email ? (
            <a className="m-appt-link" href={'mailto:' + contact.email}>
              {contact.email}
            </a>
          ) : (
            missing
          )}
        </dd>
      </dl>
    </div>
  );
}
