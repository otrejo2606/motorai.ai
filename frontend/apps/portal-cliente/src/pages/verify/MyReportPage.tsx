import { Link, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useVerificationReport } from '@motoria/api';
import { ErrorAlert, Loading } from '@motoria/ui';
import { usePageMeta } from '../../seo';
import { VerificationReportView } from './VerificationReportView';
import { CoveragePanel } from '../coverage/CoveragePanel';
import './verify.css';

/** Informe de una orden propia (add-orden-verificacion). */
export function MyReportPage() {
  const { orderId } = useParams();
  const { t } = useTranslation();
  usePageMeta({ title: t('verifyOrder.mineTitle'), noindex: true });
  const report = useVerificationReport(orderId);
  return (
    <>
      <p>
        <Link to="/mis-verificaciones">{t('verifyOrder.mineTitle')}</Link>
      </p>
      <ErrorAlert error={report.error} />
      {report.isLoading ? <Loading /> : null}
      {report.data ? <VerificationReportView report={report.data} /> : null}
      {report.data && orderId ? (
        <p>
          <Link className="m-btn m-btn--secondary" to={'/informe-motoria/verificacion/' + encodeURIComponent(orderId)}>
            {t('vehicleReport.link.verification')}
          </Link>
        </p>
      ) : null}
      {report.data && orderId ? <CoveragePanel origin="VERIFICATION_REPORT" verificationOrderId={orderId} /> : null}
    </>
  );
}
