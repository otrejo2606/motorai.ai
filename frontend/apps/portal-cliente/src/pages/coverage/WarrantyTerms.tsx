import { useTranslation } from 'react-i18next';
import type { WarrantyCatalog } from '@motoria/api';
import { Alert, useFormat } from '@motoria/ui';

/**
 * Lo que el comprador ve antes de pedir la garantia opcional (add-respaldo-aliados, design D12): que cubre (motor y
 * transmision primero), exclusiones, deducible, tope, carencia, talleres y plazos, quien asume el riesgo y la aclaracion
 * de que no reemplaza la garantia legal del vendedor ni el sello cubre averias. Lo no confirmado por escrito por el
 * aliado se muestra «por confirmar con el aliado».
 */
export function WarrantyTerms({ catalog }: { catalog: WarrantyCatalog }) {
  const { t } = useTranslation();
  const format = useFormat(catalog.currency);
  const toConfirm = t('coverage.warranty.toConfirm');
  const components = catalog.components.map((component) => t('coverage.component.' + component)).join(', ');
  return (
    <div className="m-coverage-terms">
      <p>{t('coverage.warranty.intro')}</p>
      <p>
        <strong>{t('coverage.warranty.covers', { list: components })}</strong>
      </p>
      {catalog.exclusions.length > 0 ? (
        <>
          <p>{t('coverage.warranty.exclusions')}</p>
          <ul>
            {catalog.exclusions.map((code) => (
              <li key={code}>{t('coverage.exclusion.' + code, { defaultValue: code })}</li>
            ))}
          </ul>
        </>
      ) : null}
      <ul className="m-coverage-facts">
        <li>
          {t('coverage.warranty.deductible', {
            value: catalog.deductible !== null ? format.price(catalog.deductible) : toConfirm,
          })}
        </li>
        <li>
          {t('coverage.warranty.maxClaim', {
            value: catalog.maxClaimAmount !== null ? format.price(catalog.maxClaimAmount) : toConfirm,
          })}
        </li>
        <li>{t('coverage.warranty.waiting', { days: catalog.waitingDays, km: format.number(catalog.waitingKm) })}</li>
        <li>{t('coverage.warranty.workshops', { value: catalog.workshops ?? toConfirm })}</li>
        <li>
          {t('coverage.warranty.times', {
            review: catalog.reviewHours,
            diagnosis: catalog.diagnosisHours,
            decision: catalog.decisionHours,
          })}
        </li>
      </ul>
      <Alert tone="warning">{t('coverage.warranty.legal')}</Alert>
      {!catalog.partnerConfirmed ? <p className="m-field__hint">{t('coverage.warranty.quoting')}</p> : null}
    </div>
  );
}
