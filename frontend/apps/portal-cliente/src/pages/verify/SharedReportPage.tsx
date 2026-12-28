import { useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { isReportToken, useSharedVerificationReport } from '@motoria/api';
import { Alert, Loading } from '@motoria/ui';
import { usePageMeta } from '../../seo';
import { VerificationReportView } from './VerificationReportView';
import { InsuranceContactCard } from '../coverage/InsuranceContactDialog';
import './verify.css';

/**
 * Informe compartido por enlace (add-orden-verificacion): publico, solo lectura y nunca indexado. Quien lo lee puede
 * pedir contacto de la corredora de seguros sobre ese carro (add-respaldo-aliados D13).
 */
export function SharedReportPage() {
  const { token } = useParams();
  const { t } = useTranslation();
  usePageMeta({ title: t('verifyOrder.mineTitle'), noindex: true });
  const report = useSharedVerificationReport(token);
  if (!isReportToken(token) || report.isError) {
    return <Alert tone="warning">{t('verifyOrder.reportNotFound')}</Alert>;
  }
  if (!report.data) return <Loading />;
  return (
    <>
      <VerificationReportView report={report.data} />
      <InsuranceContactCard origin="SHARED_REPORT" target={{ reportToken: token }} />
    </>
  );
}
