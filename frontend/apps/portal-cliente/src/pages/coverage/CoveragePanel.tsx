import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useCoverageSettings, type CoverageProduct, type CoverageRequestOrigin } from '@motoria/api';
import { Button, Card } from '@motoria/ui';
import { CoverageRequestDialog, type CoverageTarget } from './CoverageRequestDialog';
import { InsuranceContactButton } from './InsuranceContactDialog';
import './coverage.css';

/**
 * Respaldo del detalle de un anuncio y del informe de verificacion: «Solicitar contacto de …» (seguro por la corredora,
 * design D13) y «Ver garantía opcional» (design D12). Sin corredora disponible, el seguro vuelve a «Cotizar seguro».
 */
export function CoveragePanel({
  origin,
  category,
  ...target
}: CoverageTarget & { origin: CoverageRequestOrigin; category?: string | null }) {
  const { t } = useTranslation();
  const settings = useCoverageSettings();
  const [product, setProduct] = useState<CoverageProduct | null>(null);
  const broker = settings.data?.insuranceBroker;
  return (
    <Card title={t('coverage.cta.title')}>
      <p>{t('coverage.cta.body')}</p>
      {settings.data && !settings.data.partnersLive ? <p className="m-field__hint">{t('coverage.cta.negotiating')}</p> : null}
      <div className="m-coverage-actions">
        {broker?.available ? (
          <InsuranceContactButton
            origin={origin}
            target={{ listingId: target.listingId, verificationOrderId: target.verificationOrderId }}
          />
        ) : (
          <Button onClick={() => setProduct('INSURANCE')}>{t('coverage.cta.quoteInsurance')}</Button>
        )}
        <Button variant="secondary" onClick={() => setProduct('WARRANTY')}>
          {t('coverage.cta.seeWarranty')}
        </Button>
      </div>
      {product ? (
        <CoverageRequestDialog
          product={product}
          target={target}
          origin={origin}
          category={category}
          open
          onClose={() => setProduct(null)}
        />
      ) : null}
    </Card>
  );
}
