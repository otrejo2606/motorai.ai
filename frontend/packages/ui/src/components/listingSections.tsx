import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import {
  VEHICLE_FEATURE_CATEGORIES,
  featureCategory,
  featureHighlights,
  type Fuel,
  type ListingEquipment,
  type ListingPublication,
  type Transmission,
} from '@motoria/api';
import { Alert, Card } from './feedback';
import { DeclaredStatusIcon, FeatureCategoryIcon, FeatureIcon, type DeclaredStatusKind } from '../icons/FeatureIcon';
import { SpecFieldIcon, type SpecField } from '../icons/SpecIcon';
import { EXTERIOR_COLOR_SWATCHES, INTERIOR_COLOR_SWATCHES, useMediaQuery } from './equipment';
import { useFormat } from '../format';

// Detalle del anuncio (add-caracteristicas-vehiculo, design D11, D14 y D24): insignias de marchamo y RTV, «Lo mas
// destacado», ficha tecnica en grilla y equipamiento completo por categoria. Todo declarado por el vendedor, y asi se
// rotula. Las categorias usan las mismas claves (featureCategories.*) que las pestanas del paso de equipamiento.

function statusClass(value: boolean | null): string {
  if (value === true) return 'm-status-badge m-status-badge--yes';
  if (value === false) return 'm-status-badge m-status-badge--no';
  return 'm-status-badge m-status-badge--unset';
}

export function DeclaredStatusBadges({ equipment }: { equipment: ListingEquipment }) {
  const { t } = useTranslation();
  const badges: { kind: DeclaredStatusKind; value: boolean | null }[] = [
    { kind: 'TAX', value: equipment.taxPaid },
    { kind: 'INSPECTION', value: equipment.inspectionCurrent },
  ];
  return (
    <Card title={t('listing.equipment.statusTitle')}>
      <ul className="m-status-badges" role="list">
        {badges.map((badge) => (
          <li key={badge.kind} className={statusClass(badge.value)}>
            <DeclaredStatusIcon kind={badge.kind} size={28} />
            <span>
              {t('declaredStatus.badge', {
                kind: t('declaredStatus.short.' + badge.kind),
                state:
                  badge.value === true
                    ? t('declaredStatus.yes')
                    : badge.value === false
                      ? t('declaredStatus.no')
                      : t('declaredStatus.notDeclared'),
              })}
              <span className="m-status-badge__legend">{t('declaredStatus.declaredBySeller')}</span>
            </span>
          </li>
        ))}
      </ul>
    </Card>
  );
}

export function EquipmentHighlights({ equipment }: { equipment: ListingEquipment }) {
  const { t } = useTranslation();
  const highlights = featureHighlights(equipment.features);
  if (highlights.length === 0) return null;
  return (
    <Card title={t('listing.equipment.highlightsTitle')}>
      <ul className="m-highlights" role="list">
        {highlights.map((feature) => (
          <li key={feature} className="m-highlight">
            <FeatureIcon feature={feature} size={40} />
            <span>{t('features.' + feature)}</span>
          </li>
        ))}
      </ul>
    </Card>
  );
}

interface SpecItem {
  field: SpecField;
  value: ReactNode;
}

export function TechnicalSheet({
  equipment,
  fuel,
  transmission,
  mileage,
}: {
  equipment: ListingEquipment;
  fuel: Fuel | null;
  transmission: Transmission | null;
  /** Kilometraje declarado en «Datos del anuncio» (ListingDetail.mileage); no se duplica en la ficha. */
  mileage: number | null;
}) {
  const { t } = useTranslation();
  const format = useFormat('CRC');
  const number = (value: number) => format.number(value);
  const items: SpecItem[] = [];
  const push = (field: SpecField, value: ReactNode | null) => {
    if (value !== null) items.push({ field, value });
  };
  push('mileage', mileage !== null ? t('specs.value.km', { value: number(mileage) }) : null);
  push('bodyType', equipment.bodyType ? t('specs.bodyType.' + equipment.bodyType) : null);
  push('fuel', fuel ? t('fuel.' + fuel) : null);
  push('transmission', transmission ? t('transmission.' + transmission) : null);
  push('drivetrain', equipment.drivetrain ? t('specs.drivetrain.' + equipment.drivetrain) : null);
  push('usage', equipment.usage ? t('specs.usage.' + equipment.usage) : null);
  push('doors', equipment.doors !== null ? number(equipment.doors) : null);
  push('seats', equipment.seats !== null ? number(equipment.seats) : null);
  push(
    'engineDisplacementCc',
    equipment.engineDisplacementCc !== null ? t('specs.value.cc', { value: number(equipment.engineDisplacementCc) }) : null,
  );
  push('cylinders', equipment.cylinders !== null ? number(equipment.cylinders) : null);
  push(
    'exteriorColor',
    equipment.exteriorColor ? (
      <>
        <span className="m-spec__swatch" style={{ background: EXTERIOR_COLOR_SWATCHES[equipment.exteriorColor] }} aria-hidden="true" />
        {t('specs.exteriorColor.' + equipment.exteriorColor)}
      </>
    ) : null,
  );
  push(
    'interiorColor',
    equipment.interiorColor ? (
      <>
        <span className="m-spec__swatch" style={{ background: INTERIOR_COLOR_SWATCHES[equipment.interiorColor] }} aria-hidden="true" />
        {t('specs.interiorColor.' + equipment.interiorColor)}
      </>
    ) : null,
  );
  push('origin', equipment.origin ? t('specs.origin.' + equipment.origin) : null);
  if (equipment.electricApplies) {
    push(
      'electricRangeKm',
      equipment.electricRangeKm !== null ? t('specs.value.km', { value: number(equipment.electricRangeKm) }) : null,
    );
  }

  const commercial: SpecItem[] = [];
  if (equipment.commercialApplies) {
    if (equipment.cargoBodyType) commercial.push({ field: 'cargoBodyType', value: t('specs.cargoBodyType.' + equipment.cargoBodyType) });
    if (equipment.cargoCapacityKg !== null) {
      commercial.push({ field: 'cargoCapacityKg', value: t('specs.value.kg', { value: number(equipment.cargoCapacityKg) }) });
    }
    if (equipment.axles !== null) commercial.push({ field: 'axles', value: number(equipment.axles) });
    if (equipment.cabType) commercial.push({ field: 'cabType', value: t('specs.cabType.' + equipment.cabType) });
  }

  if (items.length === 0 && commercial.length === 0) return null;
  return (
    <Card title={t('listing.equipment.specsTitle')}>
      <p className="m-field__hint">{t('listing.equipment.declaredBySeller')}</p>
      <dl className="m-specgrid">
        {items.map((item) => (
          <div key={item.field} className="m-spec">
            <SpecFieldIcon field={item.field} />
            <dt>{t('fields.' + item.field)}</dt>
            <dd>{item.value}</dd>
          </div>
        ))}
      </dl>
      {commercial.length > 0 ? (
        <>
          <h3 className="m-equip__group-title">{t('listing.equipment.commercialTitle')}</h3>
          <dl className="m-specgrid">
            {commercial.map((item) => (
              <div key={item.field} className="m-spec">
                <SpecFieldIcon field={item.field} />
                <dt>{t('fields.' + item.field)}</dt>
                <dd>{item.value}</dd>
              </div>
            ))}
          </dl>
        </>
      ) : null}
    </Card>
  );
}

/**
 * Desde este ancho las categorias van abiertas (design D24). Es el mismo corte de styles.css en el que .m-equip-cats
 * pasa de una a dos columnas (min-width: 640px); por debajo es celular y solo se abre la primera.
 */
const WIDE_QUERY = '(min-width: 640px)';

export function EquipmentByCategory({ equipment }: { equipment: ListingEquipment }) {
  const { t } = useTranslation();
  const wide = useMediaQuery(WIDE_QUERY);
  const groups = VEHICLE_FEATURE_CATEGORIES.map((category) => ({
    category,
    features: equipment.features.filter((feature) => featureCategory(feature) === category),
  })).filter((group) => group.features.length > 0);
  const extra = equipment.featuresExtra;
  return (
    <Card title={t('listing.equipment.equipmentTitle')}>
      <p className="m-field__hint">{t('listing.equipment.declaredBySeller')}</p>
      {groups.length === 0 && !extra ? <p className="m-empty">{t('listing.equipment.none')}</p> : null}
      <div className="m-equip-cats">
        {groups.map((group, index) => (
          // open solo cambia el DOM cuando cambia el ancho: lo que el comprador abre o cierra a mano se respeta.
          <details key={group.category} className="m-equip-cat" open={wide || index === 0}>
            <summary>
              <FeatureCategoryIcon category={group.category} size={20} />
              {t('featureCategories.' + group.category)}
              <span className="m-equip-cat__count">
                {t('listing.equipment.categoryCount', { count: group.features.length })}
              </span>
            </summary>
            <ul className="m-feature-list">
              {group.features.map((feature) => (
                <li key={feature}>
                  <FeatureIcon feature={feature} size={22} />
                  <span>{t('features.' + feature)}</span>
                </li>
              ))}
            </ul>
          </details>
        ))}
      </div>
      {extra ? (
        <>
          <h3 className="m-equip__group-title">{t('listing.equipment.extraTitle')}</h3>
          <p className="m-pre">{extra}</p>
        </>
      ) : null}
    </Card>
  );
}

/**
 * Estado de la publicacion pagada y de la consulta al Registro Nacional (add-publicacion-pagada).
 * Solo lo ve el vendedor: el registro confirma datos y titularidad, nunca impide publicar.
 */
export function PublicationStatusCard({ publication }: { publication: ListingPublication }) {
  const { t } = useTranslation();
  if (publication.fee != null && !publication.paid) {
    return publication.awaitingPayment ? <Alert tone="warning" title={t('listing.registryCheck.awaitingPayment')} /> : null;
  }
  if (publication.registryCheck === 'NOT_REQUESTED') {
    return null;
  }
  const ownershipTone = publication.sellerOwnership === 'MATCH' ? 'success' : 'warning';
  return (
    <section aria-labelledby="registry-check-title">
      <h2 id="registry-check-title">{t('listing.registryCheck.title')}</h2>
      {publication.registryCheck === 'DONE' && publication.sellerOwnership ? (
        <Alert tone={ownershipTone} title={t('listing.registryCheck.ownership.' + publication.sellerOwnership)} />
      ) : (
        <p>{t('listing.registryCheck.status.' + publication.registryCheck)}</p>
      )}
      {publication.corrections.length > 0 ? (
        <p>
          {t('listing.registryCheck.corrected', {
            fields: publication.corrections.map((field) => t('listing.registryCheck.field.' + field)).join(', '),
          })}
        </p>
      ) : null}
    </section>
  );
}
