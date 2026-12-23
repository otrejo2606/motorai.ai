import { useMemo, type ReactNode } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { NOT_AVAILABLE_YET, useComparison, type ComparisonColumn } from '@motoria/api';
import { Badge, CertificationBadge, EmptyState, ErrorAlert, Loading, PageTitle, useFormat } from '@motoria/ui';
import { appConfig } from '../../config';
import { COMPARE_MAX, useCompareList } from './compareList';
import { FairPriceSummary, hasFairRange } from './FairPricePanel';
import { VerifiedList, useListingChecks } from '../listing/VerifiedBlock';
import { listingName } from './ComparablesPanel';
import './pricing.css';

const UUID_PATTERN = /^[0-9a-fA-F-]{36}$/;

interface Row {
  key: string;
  label: string;
  /** Texto comparable de cada columna: si difieren, la fila se resalta. */
  values: string[];
  /** Contenido a mostrar (por defecto, el texto). */
  cells?: ReactNode[];
}

/** Comparador lado a lado de 2 a 4 anuncios (add-comparador-precio, design D8). */
export function ComparePage() {
  const { t } = useTranslation();
  const format = useFormat(appConfig.currency);
  const [searchParams, setSearchParams] = useSearchParams();
  const list = useCompareList();
  const fromUrl = (searchParams.get('ids') ?? '')
    .split(',')
    .map((value) => value.trim())
    .filter((value) => UUID_PATTERN.test(value));
  // La URL manda (enlace compartible, o el que arma la bandeja «Comparar»); sin ella, la lista guardada en el navegador.
  // Tras quitar el ultimo de la URL queda `?ids=` vacio: no se vuelve a la lista guardada, que podria ser otra.
  const urlMode = fromUrl.length > 0 || (searchParams.has('ids') && searchParams.get('ids') === '');
  const idsKey = (urlMode ? fromUrl : list.ids).join(',');
  const ids = useMemo(
    () => (idsKey === '' ? [] : Array.from(new Set(idsKey.split(','))).slice(0, COMPARE_MAX)),
    [idsKey],
  );
  const comparison = useComparison(ids);

  // «Quitar» actualiza la lista guardada y, si los anuncios vienen de la URL, tambien la URL (sin nueva entrada).
  const removeColumn = (id: string) => {
    list.remove(id);
    if (!urlMode) return;
    setSearchParams(
      (current) => {
        const next = new URLSearchParams(current);
        next.set('ids', ids.filter((item) => item !== id).join(','));
        return next;
      },
      { replace: true },
    );
  };

  const noData = t('pricing.compare.noData');
  const yesNo = (value: boolean | null) => (value === null ? noData : value ? t('common.yes') : t('common.no'));

  const columns: ComparisonColumn[] = comparison.data?.columns ?? [];
  const rows = buildRows();

  function buildRows(): Row[] {
    if (columns.length === 0) return [];
    const text = (pick: (column: ComparisonColumn) => string) => columns.map(pick);
    const result: Row[] = [
      {
        key: 'price',
        label: t('pricing.compare.rows.price'),
        values: text((column) =>
          column.listing.price == null
            ? t('highEnd.card.priceOnRequest')
            : format.price(column.listing.price, column.listing.currency),
        ),
      },
      {
        key: 'fairPrice',
        label: t('pricing.compare.rows.fairPrice'),
        values: text((column) =>
          hasFairRange(column.fairPrice) ? (column.fairPrice.position ?? column.fairPrice.status) + column.fairPrice.confidenceLevel : noData,
        ),
        cells: columns.map((column) =>
          hasFairRange(column.fairPrice) ? (
            <FairPriceSummary key={column.listing.id} fairPrice={column.fairPrice} showFactors={false} />
          ) : (
            noData
          ),
        ),
      },
      {
        // La misma función de estado que la ficha («Qué está verificado»), punto por punto.
        key: 'verified',
        label: t('ronda2.checks.compareRow'),
        values: text((column) => (column.listing.trustLevel ?? 'NONE') + '/' + (column.listing.certificationLevel ?? '')),
        cells: columns.map((column) => <ColumnChecks key={column.listing.id} column={column} />),
      },
      {
        key: 'year',
        label: t('fields.year'),
        values: text((column) => (column.listing.modelYear ? String(column.listing.modelYear) : noData)),
      },
      {
        key: 'mileage',
        label: t('fields.mileage'),
        values: text((column) =>
          typeof column.listing.mileage === 'number'
            ? t('listing.mileageValue', { value: format.number(column.listing.mileage) })
            : noData,
        ),
      },
      {
        key: 'bodyType',
        label: t('fields.bodyType'),
        values: text((column) => (column.listing.bodyType ? t('specs.bodyType.' + column.listing.bodyType) : noData)),
      },
      {
        key: 'fuel',
        label: t('fields.fuel'),
        values: text((column) => (column.listing.fuel ? t('fuel.' + column.listing.fuel) : noData)),
      },
      {
        key: 'transmission',
        label: t('fields.transmission'),
        values: text((column) =>
          column.listing.transmission ? t('transmission.' + column.listing.transmission) : noData,
        ),
      },
      {
        key: 'drivetrain',
        label: t('fields.drivetrain'),
        values: text((column) => (column.drivetrain ? t('specs.drivetrain.' + column.drivetrain) : noData)),
      },
      {
        key: 'engine',
        label: t('fields.engineDisplacementCc'),
        values: text((column) =>
          typeof column.engineDisplacementCc === 'number'
            ? t('specs.value.cc', { value: format.number(column.engineDisplacementCc) })
            : noData,
        ),
      },
      {
        key: 'doors',
        label: t('fields.doors'),
        values: text((column) => (typeof column.doors === 'number' ? String(column.doors) : noData)),
      },
      {
        key: 'seats',
        label: t('fields.seats'),
        values: text((column) => (typeof column.seats === 'number' ? String(column.seats) : noData)),
      },
      {
        key: 'origin',
        label: t('fields.origin'),
        values: text((column) => (column.origin ? t('specs.origin.' + column.origin) : noData)),
      },
      {
        key: 'condition',
        label: t('fields.condition'),
        values: text((column) => (column.condition ? t('condition.' + column.condition) : noData)),
      },
      { key: 'taxPaid', label: t('fields.taxPaid'), values: text((column) => yesNo(column.taxPaid)) },
      {
        key: 'inspectionCurrent',
        label: t('fields.inspectionCurrent'),
        values: text((column) => yesNo(column.inspectionCurrent)),
      },
      { key: 'negotiable', label: t('fields.negotiable'), values: text((column) => yesNo(column.negotiable)) },
      {
        key: 'certification',
        label: t('pricing.compare.rows.certification'),
        values: text((column) => column.listing.certificationLevel ?? t('pricing.compare.none')),
        cells: columns.map((column) =>
          column.listing.certificationLevel ? (
            <CertificationBadge key={column.listing.id} level={column.listing.certificationLevel} />
          ) : (
            t('pricing.compare.none')
          ),
        ),
      },
      {
        key: 'damages',
        label: t('pricing.compare.rows.damages'),
        values: text((column) =>
          column.damages
            ? t('pricing.compare.damagesValue', { ...column.damages })
            : t('pricing.compare.noInspection'),
        ),
      },
      {
        key: 'features',
        label: t('pricing.compare.rows.features'),
        values: text((column) =>
          column.features.length === 0
            ? t('pricing.compare.none')
            : t('pricing.compare.featuresValue', { count: column.features.length }) +
              ': ' +
              column.features.map((feature) => t('features.' + feature)).join(', '),
        ),
      },
      {
        key: 'consumption',
        label: t('pricing.compare.rows.consumption'),
        values: text((column) =>
          column.runningCost && column.runningCost.kmPerLiter !== null
            ? t('pricing.compare.consumptionValue', { value: format.number(column.runningCost.kmPerLiter) }) +
              ' · ' +
              // add-costo-de-uso: sin dato cargado por Motoria, la referencia de la EPA (la misma de la ficha).
              (column.runningCost.consumptionSource === 'EPA'
                ? t(column.runningCost.approximate ? 'runningCosts.shortEpaApprox' : 'runningCosts.shortEpa')
                : t('pricing.compare.source', {
                    source: column.runningCost.sourceName,
                    date: format.date(column.runningCost.sourceDate),
                  }))
            : noData,
        ),
      },
      {
        key: 'maintenance',
        label: t('pricing.compare.rows.maintenance'),
        values: text((column) =>
          column.runningCost && column.runningCost.maintenancePerYear !== null
            ? format.price(column.runningCost.maintenancePerYear, column.runningCost.currency) +
              ' · ' +
              t('pricing.compare.source', {
                source: column.runningCost.sourceName,
                date: format.date(column.runningCost.sourceDate),
              })
            : noData,
        ),
      },
      {
        key: 'insurance',
        label: t('pricing.compare.rows.insurance'),
        values: text((column) =>
          column.insuranceStatus === NOT_AVAILABLE_YET ? t('pricing.compare.notAvailableYet') : noData,
        ),
      },
      {
        key: 'credit',
        label: t('pricing.compare.rows.credit'),
        values: text((column) =>
          column.creditStatus === NOT_AVAILABLE_YET ? t('pricing.compare.notAvailableYet') : noData,
        ),
      },
    ];
    return result;
  }

  return (
    <>
      <PageTitle subtitle={t('pricing.compare.subtitle')}>{t('pricing.compare.title')}</PageTitle>
      {ids.length < 2 ? (
        <EmptyState>
          {t('pricing.compare.needMore')} <Link to="/search">{t('nav.home')}</Link>
        </EmptyState>
      ) : null}
      {comparison.isLoading ? <Loading /> : null}
      <ErrorAlert error={comparison.error} />
      {columns.length > 0 ? (
        <div className="m-compare-scroll" tabIndex={0} role="region" aria-label={t('pricing.compare.title')}>
          <table className="m-table m-compare-table">
            <caption className="m-visually-hidden">{t('pricing.compare.subtitle')}</caption>
            <thead>
              <tr>
                <td />
                {columns.map((column, index) => {
                  const name = listingName(column.listing, t('listing.untitled'));
                  return (
                    <th key={column.listing.id} scope="col">
                      <span className="m-visually-hidden">{t('pricing.compare.column', { index: index + 1 })}: </span>
                      <Link to={'/listings/' + encodeURIComponent(column.listing.id)}>{name}</Link>
                      {column.listing.sponsored ? (
                        <>
                          {' '}
                          <Badge tone="neutral">{t('pricing.sponsored')}</Badge>
                        </>
                      ) : null}
                      <div>
                        <button
                          type="button"
                          className="m-compare-remove"
                          onClick={() => removeColumn(column.listing.id)}
                          aria-label={t('pricing.compare.remove') + ': ' + name}
                        >
                          {t('pricing.compare.remove')}
                        </button>
                      </div>
                    </th>
                  );
                })}
              </tr>
            </thead>
            <tbody>
              {rows.map((row) => {
                const differs = new Set(row.values).size > 1;
                return (
                  <tr key={row.key} className={differs ? 'm-compare-row--differs' : undefined}>
                    <th scope="row">
                      {row.label}
                      {differs ? <span className="m-visually-hidden"> ({t('pricing.compare.differs')})</span> : null}
                    </th>
                    {columns.map((column, index) => (
                      <td key={column.listing.id}>{row.cells ? row.cells[index] : row.values[index]}</td>
                    ))}
                  </tr>
                );
              })}
            </tbody>
          </table>
          <p className="m-text-muted">
            <span className="m-compare-legend" aria-hidden="true" /> {t('pricing.compare.differs')}
          </p>
        </div>
      ) : null}
    </>
  );
}

/** «Qué está verificado» de una columna: la misma función de estado de la ficha (listingChecks). */
function ColumnChecks({ column }: { column: ComparisonColumn }) {
  const listing = column.listing;
  const checks = useListingChecks(listing.id, {
    trustLevel: listing.trustLevel,
    // El comparador solo recibe anuncios publicados (o que lo estuvieron).
    published: ['PUBLISHED', 'PAUSED', 'SOLD', 'EXPIRED'].includes(listing.status),
    certificationLevel: listing.certificationLevel,
    mileage: listing.mileage,
  });
  return <VerifiedList checks={checks} compact />;
}
