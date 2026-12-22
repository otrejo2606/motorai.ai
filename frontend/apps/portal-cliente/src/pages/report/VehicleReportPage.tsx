import { Link, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useVehicleReport, type VehicleReportDoor } from '@motoria/api';
import { Alert, Loading } from '@motoria/ui';
import { usePageMeta } from '../../seo';
import { VehicleReportView, vehicleName } from './VehicleReportView';
import './report.css';

/**
 * Página del «Informe Motoria» (add-informe-vehiculo). Se llega por tres puertas, cada una con el permiso de la función
 * de la que viene: el anuncio (público si está publicado), una verificación propia o un carro de Mi garaje.
 */
export function VehicleReportPage({ door }: { door: VehicleReportDoor }) {
  const { id } = useParams();
  const { t } = useTranslation();
  const report = useVehicleReport(door, id);
  const name = report.data ? vehicleName(report.data, t('vehicleReport.vehicleFallback')) : '';
  // El informe no se indexa: el contenido indexable del vehículo es su anuncio.
  usePageMeta({ title: report.data ? t('vehicleReport.pageTitle', { vehicle: name }) : t('vehicleReport.title'), noindex: true });
  const back =
    door === 'listing'
      ? { to: '/listings/' + encodeURIComponent(id ?? ''), label: t('vehicleReport.backToListing') }
      : door === 'verification'
        ? { to: '/mis-verificaciones/' + encodeURIComponent(id ?? '') + '/informe', label: t('vehicleReport.backToVerifications') }
        : { to: '/mi-garaje', label: t('vehicleReport.backToGarage') };
  return (
    <>
      <p className="m-no-print">
        <Link to={back.to}>← {back.label}</Link>
      </p>
      {report.isLoading ? <Loading /> : null}
      {report.error ? <Alert tone="warning">{t('vehicleReport.notFound')}</Alert> : null}
      {report.data ? <VehicleReportView report={report.data} /> : null}
    </>
  );
}
