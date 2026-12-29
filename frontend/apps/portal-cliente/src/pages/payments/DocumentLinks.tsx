import { useTranslation } from 'react-i18next';
import { isDemoDocument, safeDocumentUrl, type Charge } from '@motoria/api';
import { Badge } from '@motoria/ui';

/**
 * Comprobante electronico del pago y nota de credito del reembolso, emitidos por OmniaBrain o Facturero. Un comprobante del
 * simulador se marca siempre como de demostracion.
 */
export function DocumentLinks({ charge }: { charge: Charge }) {
  const { t } = useTranslation();
  const invoice = safeDocumentUrl(charge.invoiceUrl, window.location.origin);
  const creditNote = safeDocumentUrl(charge.creditNoteUrl, window.location.origin);
  if (!charge.invoiceKey && !invoice && !charge.creditNoteKey && !creditNote) {
    return charge.status === 'PAID' ? <p className="m-text-muted">{t('myPayments.invoicePending')}</p> : null;
  }
  return (
    <ul>
      {charge.invoiceKey || invoice ? (
        <li>
          {invoice ? (
            <a href={invoice} target="_blank" rel="noopener noreferrer">
              {t('myPayments.invoice')}
            </a>
          ) : (
            t('myPayments.invoice')
          )}
          {charge.invoiceKey ? <span className="m-text-muted"> · {charge.invoiceKey}</span> : null}
          {isDemoDocument(charge.invoiceKey) ? (
            <>
              {' '}
              <Badge tone="warning">{t('myPayments.demo')}</Badge>
            </>
          ) : null}
        </li>
      ) : null}
      {charge.creditNoteKey || creditNote ? (
        <li>
          {creditNote ? (
            <a href={creditNote} target="_blank" rel="noopener noreferrer">
              {t('myPayments.creditNote')}
            </a>
          ) : (
            t('myPayments.creditNote')
          )}
          {charge.creditNoteKey ? <span className="m-text-muted"> · {charge.creditNoteKey}</span> : null}
          {isDemoDocument(charge.creditNoteKey) ? (
            <>
              {' '}
              <Badge tone="warning">{t('myPayments.demo')}</Badge>
            </>
          ) : null}
        </li>
      ) : null}
    </ul>
  );
}
