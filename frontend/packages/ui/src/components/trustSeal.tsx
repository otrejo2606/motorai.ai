import { useTranslation } from 'react-i18next';
import {
  TRUST_SEAL_REVIEWS,
  isTrustSealActive,
  trustSealCodeKey,
  trustSealReviewState,
  trustSealSuspensionKeys,
  trustSealTone,
  type ListingTrustSeal,
  type ReviewModule,
  type TrustSealStatus,
} from '@motoria/api';
import { useFormat } from '../format';
import { Badge } from './feedback';
import { ReviewModules } from './reviewModules';

// Sello «Motoria Trust Verified» (add-sello-trust-verified). El distintivo usa la lima solo como relleno con texto
// petroleo y borde jade; se oculta en cuanto vence cualquiera de las tres revisiones.

/** Traduce un codigo de observacion o alerta del sello (ALERT_*, DAMAGE_*, REGISTRY_*). */
export function useTrustSealCodeLabel() {
  const { t, i18n } = useTranslation();
  return (code: string): string => {
    const key = trustSealCodeKey(code);
    // add-lectura-obd: OBD_P0217 y MECHANICAL_OBD_P0217 muestran el codigo leido por el taller.
    // add-lectura-tive-dekra: TIVE_6.2 y MECHANICAL_TIVE_6.2 muestran el punto de la tarjeta TIVE.
    const obd = /^(?:MECHANICAL_)?(?:OBD|TIVE)_(.+)$/.exec(code);
    return i18n.exists(key) ? t(key, { code: obd ? obd[1] : code }) : t('trustSeal.code.OTHER');
  };
}

function SealIcon({ size = 14 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5" aria-hidden="true">
      <path d="M12 3l7 3v5c0 4.5-3 8.2-7 10-4-1.8-7-5.5-7-10V6z" />
      <path d="M9 12l2 2 4-4" />
    </svg>
  );
}

/** Distintivo del sello: nada si no esta activo. El vencimiento va en el tooltip y en la etiqueta accesible. */
export function TrustSealBadge({ seal, className }: { seal: ListingTrustSeal | null | undefined; className?: string }) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  if (!isTrustSealActive(seal) || !seal?.validUntil) return null;
  const tooltip = t('trustSeal.tooltip', { date: format.date(seal.validUntil) });
  return (
    <span className={'m-trust-seal' + (className ? ' ' + className : '')} title={tooltip} aria-label={t('trustSeal.name') + '. ' + tooltip}>
      <SealIcon />
      {t('trustSeal.name')}
    </span>
  );
}

/** Estado del sello para el backoffice y el vendedor. */
export function TrustSealStatusBadge({ status }: { status: TrustSealStatus | null | undefined }) {
  const { t } = useTranslation();
  if (!status) return null;
  return <Badge tone={trustSealTone(status)}>{t('trustSeal.status.' + status)}</Badge>;
}

/**
 * Detalle del sello: el distintivo o por que no se muestra, las tres revisiones con sus fechas, las observaciones
 * menores (siempre visibles) y, para el vendedor y el backoffice, las alertas criticas.
 */
export function TrustSealPanel({ seal, modules }: { seal: ListingTrustSeal | null | undefined; modules?: ReviewModule[] }) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const codeLabel = useTrustSealCodeLabel();
  if (!seal) return null;
  const active = isTrustSealActive(seal);
  return (
    <section className="m-trust-panel" aria-label={t('trustSeal.name')}>
      <p className="m-trust-panel__head">
        {active ? <TrustSealBadge seal={seal} /> : <TrustSealStatusBadge status={seal.status === 'ACTIVE' ? 'EXPIRED' : seal.status} />}
      </p>
      <p className="m-trust-panel__explain">
        {active
          ? t('trustSeal.activeExplain', { date: format.date(seal.validUntil) })
          : t('trustSeal.explain.' + (seal.status === 'ACTIVE' ? 'EXPIRED' : seal.status))}
      </p>
      {seal.status === 'SUSPENDED' ? (
        <div className="m-trust-panel__critical" role="status">
          <h4>{t('trustSeal.suspensionTitle')}</h4>
          <ul>
            {trustSealSuspensionKeys(seal).map((reason) => (
              <li key={reason}>{t('trustSeal.suspension.' + reason)}</li>
            ))}
          </ul>
          {seal.suspendedSince ? <p>{t('trustSeal.suspendedSince', { date: format.date(seal.suspendedSince) })}</p> : null}
        </div>
      ) : null}
      {modules ? <ReviewModules modules={modules} title={null} /> : null}
      {modules ? null : (
      <ul className="m-trust-panel__reviews">
        {TRUST_SEAL_REVIEWS.map((key) => {
          const review = seal[key];
          const state = trustSealReviewState(review);
          return (
            <li key={key} className={'m-trust-panel__review m-trust-panel__review--' + state}>
              <span className="m-trust-panel__review-name">{t('trustSeal.review.' + key)}</span>
              <span className="m-trust-panel__review-state">
                {state === 'missing'
                  ? t('trustSeal.reviewMissing')
                  : t(state === 'current' ? 'trustSeal.reviewCurrent' : 'trustSeal.reviewExpired', {
                      done: format.date(review.completedAt),
                      until: format.date(review.validUntil),
                    })}
              </span>
            </li>
          );
        })}
      </ul>
      )}
      {!modules && seal.observations.length > 0 ? (
        <div className="m-trust-panel__notes">
          <h4>{t('trustSeal.observationsTitle')}</h4>
          <ul>
            {seal.observations.map((code) => (
              <li key={code}>{codeLabel(code)}</li>
            ))}
          </ul>
        </div>
      ) : null}
      {seal.criticalReasons && seal.criticalReasons.length > 0 ? (
        <div className="m-trust-panel__critical">
          <h4>{t('trustSeal.criticalTitle')}</h4>
          <ul>
            {seal.criticalReasons.map((code) => (
              <li key={code}>{codeLabel(code)}</li>
            ))}
          </ul>
        </div>
      ) : null}
      {seal.review?.damageReportedAt ? (
        <p className="m-trust-panel__explain">
          {t('trustSeal.reported', {
            date: format.date(seal.review.damageReportedAt),
            by: seal.review.damageReportedBy ?? '-',
            note: seal.review.damageReportNote ?? '',
          })}
        </p>
      ) : null}
      {seal.review?.liftedAt ? (
        <p className="m-trust-panel__explain">
          {t('trustSeal.lifted', {
            date: format.date(seal.review.liftedAt),
            by: seal.review.liftedBy ?? '-',
            note: seal.review.liftNote ?? '',
          })}
        </p>
      ) : null}
      <p className="m-trust-panel__disclaimer">{t('trustSeal.disclaimer')}</p>
    </section>
  );
}
