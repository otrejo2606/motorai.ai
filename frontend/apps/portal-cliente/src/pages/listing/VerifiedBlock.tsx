import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { listingChecks, useHealthyMileage, type ListingCheck, type ListingChecksInput } from '@motoria/api';
import { useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import './verifiedBlock.css';

/** Fecha de solo día (aaaa-mm-dd, como la de la tarjeta) sin pasar por husos horarios; las demás, con el formato local. */
function useCheckDate() {
  const format = useFormat(appConfig.currency);
  return (value: string | null) => {
    if (!value) return null;
    if (/^\d{4}-\d{2}-\d{2}$/.test(value)) {
      const [year, month, day] = value.split('-');
      return day + '/' + month + '/' + year;
    }
    return format.date(value);
  };
}

/** Estado único del anuncio: el kilometraje frente a la tarjeta se pide aquí para que todos usen la misma regla. */
export function useListingChecks(listingId: string, input: Omit<ListingChecksInput, 'healthy'>, enabled = true): ListingCheck[] {
  const healthy = useHealthyMileage(enabled ? listingId : undefined);
  return listingChecks({ ...input, healthy: healthy.data ?? null });
}

const ICON: Record<ListingCheck['state'], string> = { VERIFIED: '✓', PENDING: '…', NOT_APPLICABLE: '–' };

/**
 * Lista «Qué está verificado»: cada punto con su estado (Verificado / Pendiente / No aplica) en texto, no solo con
 * color. `compact` (comparador) muestra solo el punto y su estado.
 */
export function VerifiedList({ checks, compact = false }: { checks: ListingCheck[]; compact?: boolean }) {
  const { t } = useTranslation();
  const date = useCheckDate();
  return (
    <ul className={'m-checks' + (compact ? ' m-checks--compact' : '')} data-testid="listing-checks">
      {checks.map((check) => {
        const when = date(check.date);
        const level = check.level ? t('certificationLevel.' + check.level) : '';
        return (
          <li key={check.key} className={'m-checks__item m-checks__item--' + check.state.toLowerCase()} data-check={check.key} data-state={check.state}>
            <span className="m-checks__icon" aria-hidden="true">
              {ICON[check.state]}
            </span>
            <span className="m-checks__body">
              <span className="m-checks__name">{t('ronda2.checks.item.' + check.key)}</span>
              {compact ? null : (
                <span className="m-checks__detail">
                  {t('ronda2.checks.detail.' + check.detail + (when ? '_date' : ''), {
                    date: when ?? '',
                    level,
                    defaultValue: t('ronda2.checks.detail.' + check.detail, { level }),
                  })}
                </span>
              )}
            </span>
            <span className="m-checks__state">{t('ronda2.checks.state.' + check.state)}</span>
          </li>
        );
      })}
    </ul>
  );
}

/** Tarjeta de la ficha: título, resumen, la lista y lo que el llamador añada debajo (informe, sello, pedir verificación). */
export function VerifiedBlock({ checks, children }: { checks: ListingCheck[]; children?: ReactNode }) {
  const { t } = useTranslation();
  const verified = checks.filter((check) => check.state === 'VERIFIED').length;
  const total = checks.filter((check) => check.state !== 'NOT_APPLICABLE').length;
  return (
    <section className="m-card m-verified" id="verificado" aria-labelledby="verificado-titulo">
      <h2 className="m-card__title" id="verificado-titulo">
        {t('ronda2.checks.title')}
      </h2>
      <p className="m-verified__summary">
        <strong>{t('ronda2.checks.summary', { verified, total })}</strong>
      </p>
      <p className="m-text-muted">{t('ronda2.checks.intro')}</p>
      <VerifiedList checks={checks} />
      {children}
    </section>
  );
}
