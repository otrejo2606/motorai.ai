import { useTranslation } from 'react-i18next';
import { useInspectionTive, type Uuid } from '@motoria/api';
import { TiveCardView } from '@motoria/ui';

/**
 * Tarjeta TIVE de DEKRA del vehiculo como referencia para el taller (add-lectura-tive-dekra). El taller no la sube:
 * la sube el vendedor y la confirma Motoria; si aun no esta confirmada se marca como no verificada.
 */
export function InspectionTiveReference({ inspectionId }: { inspectionId: Uuid }) {
  const { t } = useTranslation();
  const tive = useInspectionTive(inspectionId);
  const card = tive.data?.verified ?? tive.data?.pending ?? null;
  return (
    <section aria-labelledby="capture-tive-title">
      <h3 id="capture-tive-title">{t('tive.workshop.title')}</h3>
      {card ? <TiveCardView card={card} identity /> : <p>{t('tive.workshop.none')}</p>}
    </section>
  );
}
