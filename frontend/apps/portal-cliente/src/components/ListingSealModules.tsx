import { listingReviewModules, useInspectionReport, type ListingTrustSeal } from '@motoria/api';
import { TrustSealPanel } from '@motoria/ui';

/**
 * Sello y modulos de un anuncio (add-sello-trust-verified D8): fecha y fuente por modulo, ambar para observaciones y
 * verde solo para revisiones completas. Los danos con foto vienen del informe de la inspeccion certificada. Lo usan la
 * ficha completa y el panel lateral de la busqueda.
 */
export function ListingSealModules({ seal, inspectionId }: { seal: ListingTrustSeal; inspectionId: string | null }) {
  const report = useInspectionReport(inspectionId ?? undefined);
  return <TrustSealPanel seal={seal} modules={listingReviewModules(seal, report.data)} />;
}
