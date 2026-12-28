import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { Card } from '@motoria/ui';
import './credit.css';

/** Tarjeta «Financiamiento» del detalle del anuncio (add-estudio-crediticio): lleva al simulador de credito. */
export function FinancingCard({ listingId }: { listingId: string }) {
  const { t } = useTranslation();
  return (
    <Card
      title={t('credit.listingCard.title')}
      actions={
        <Link className="m-btn m-btn--primary" to={'/listings/' + encodeURIComponent(listingId) + '/financing'}>
          {t('credit.listingCard.cta')}
        </Link>
      }
    >
      <p>{t('credit.listingCard.body')}</p>
    </Card>
  );
}
