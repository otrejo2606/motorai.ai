import { useTranslation } from 'react-i18next';

/**
 * Motivo de revision de una inspeccion: un codigo de alerta (alertCode.X) o MANUAL_REVIEW_DEFAULT (inspectionReason.X).
 */
export function useReasonLabel() {
  const { t, i18n } = useTranslation();
  return (reason: string): string => {
    if (i18n.exists('alertCode.' + reason)) return t('alertCode.' + reason);
    if (i18n.exists('inspectionReason.' + reason)) return t('inspectionReason.' + reason);
    return reason;
  };
}
