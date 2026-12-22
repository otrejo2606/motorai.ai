import type { ReactNode } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  addToCart,
  useCart,
  type PartsAlert,
  type PartsBrand,
  type PartsCategory,
  type PartsOffer,
  type ProductCondition,
  type VehicleFitView,
} from '@motoria/api';
import { useFormat } from '@motoria/ui';

// Piezas comunes de «Accesorios y repuestos» (add-marketplace-accesorios): ícono de categoría, logo o nombre de la
// marca, condición, tarjeta de producto, aviso TIVE, «Cómo funciona» y la nota legal de las marcas.

const ICON_PATHS: Record<string, string> = {
  tire: 'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zm0 5a4 4 0 1 1 0 8 4 4 0 0 1 0-8zm0 3a1 1 0 1 0 0 2 1 1 0 0 0 0-2z',
  wheel: 'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM12 3v6M12 15v6M3 12h6M15 12h6M5.6 5.6l4.3 4.3M14.1 14.1l4.3 4.3M18.4 5.6l-4.3 4.3M9.9 14.1l-4.3 4.3',
  battery: 'M4 8h16v11H4zM7 5h3v3H7zM14 5h3v3h-3zM7 13h3M15.5 11.5v3M14 13h3',
  oil: 'M4 11h10l5-3 2 2-5 5H6l-2-4zM14 11V8h-3M18 18a1.5 1.5 0 1 1-3 0c0-1 1.5-3 1.5-3s1.5 2 1.5 3z',
  brake: 'M12 4a8 8 0 1 0 0 16 8 8 0 0 0 0-16zm0 4a4 4 0 1 1 0 8 4 4 0 0 1 0-8zM4 7a10 10 0 0 0 0 10M20 7a10 10 0 0 1 0 10',
  bulb: 'M9 18h6M10 21h4M12 3a6 6 0 0 0-3.5 10.9c.6.5 1 1.2 1 2.1h5c0-.9.4-1.6 1-2.1A6 6 0 0 0 12 3z',
  audio: 'M4 9v6h4l5 4V5L8 9H4zM16.5 8.5a5 5 0 0 1 0 7M19 6a8.5 8.5 0 0 1 0 12',
  shield: 'M12 3l8 3v6c0 4.5-3.4 8.3-8 9-4.6-.7-8-4.5-8-9V6l8-3zM9 12l2 2 4-4',
  car: 'M3 14l2-5c.3-.8 1-1.3 1.9-1.3h10.2c.9 0 1.6.5 1.9 1.3l2 5v4h-3v-2H6v2H3v-4zM6.5 14h.01M17.5 14h.01M5 11h14',
  seat: 'M8 3h5l-1 9h6l2 6h-3l-1-3H9L7 21H5l2-9L6 4l2-1z',
  spray: 'M8 9h6v12H8zM10 9V6h2v3M12 6h3M17 4l2-1M17 6h3M17 8l2 1',
  box: 'M4 7l8-4 8 4v10l-8 4-8-4V7zM4 7l8 4 8-4M12 11v10',
};

export function CategoryIcon({ icon, size = 28 }: { icon: string; size?: number }) {
  return (
    <svg
      className="m-parts-icon"
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.7"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      <path d={ICON_PATHS[icon] ?? ICON_PATHS.box} />
    </svg>
  );
}

export function useCategoryName() {
  const { i18n } = useTranslation();
  return (category: Pick<PartsCategory, 'nameEs' | 'nameEn'> | undefined, fallback = '') =>
    category ? (i18n.language === 'en' ? category.nameEn : category.nameEs) : fallback;
}

export function usePartsFormat() {
  return useFormat('CRC');
}

/** Logo de la marca cuando el backoffice lo activó; si no, el nombre en letra destacada. */
export function BrandMark({ name, logoUrl, size = 'md' }: { name: string | null; logoUrl: string | null; size?: 'sm' | 'md' }) {
  if (!name) return null;
  return logoUrl ? (
    <img className={'m-parts-brand__logo m-parts-brand__logo--' + size} src={logoUrl} alt={name} loading="lazy" />
  ) : (
    <span className={'m-parts-brand__name m-parts-brand__name--' + size}>{name}</span>
  );
}

export function BrandRow({
  brands,
  selected,
  onToggle,
  hrefOf,
}: {
  brands: PartsBrand[];
  selected?: string[];
  onToggle?: (slug: string) => void;
  hrefOf?: (brand: PartsBrand) => string;
}) {
  const { t } = useTranslation();
  if (brands.length === 0) return null;
  return (
    <div className="m-parts-brands" role="group" aria-label={t('parts.brands')}>
      <span className="m-parts-brands__label">{t('parts.brands')}:</span>
      {brands.map((brand) => {
        const active = selected?.includes(brand.slug) ?? false;
        const content = <BrandMark name={brand.name} logoUrl={brand.logoUrl} />;
        return hrefOf ? (
          <Link key={brand.id} to={hrefOf(brand)} className="m-parts-brand">
            {content}
          </Link>
        ) : (
          <button
            key={brand.id}
            type="button"
            className={'m-parts-brand' + (active ? ' m-parts-brand--on' : '')}
            aria-pressed={active}
            onClick={() => onToggle?.(brand.slug)}
          >
            {content}
          </button>
        );
      })}
    </div>
  );
}

export function ConditionBadge({ condition }: { condition: ProductCondition }) {
  const { t } = useTranslation();
  return (
    <span className={'m-parts-condition m-parts-condition--' + condition.toLowerCase()} title={t('parts.conditionHint.' + condition)}>
      {t('parts.condition.' + condition)}
    </span>
  );
}

export function warrantyText(t: (key: string, options?: Record<string, unknown>) => string, months: number | null): string | null {
  if (!months) return null;
  return months % 12 === 0 ? t('parts.card.warrantyYears', { count: months / 12 }) : t('parts.card.warranty', { count: months });
}

export function fitText(
  t: (key: string, options?: Record<string, unknown>) => string,
  fit: VehicleFitView,
): string {
  const name = [fit.makeName, fit.modelName].filter(Boolean).join(' ');
  if (fit.from && fit.to) return name + ' ' + t('parts.product.compatYears', { from: fit.from, to: fit.to });
  if (fit.from) return name + ' ' + t('parts.product.compatFrom', { from: fit.from });
  if (fit.to) return name + ' ' + t('parts.product.compatTo', { to: fit.to });
  return name;
}

/** Ficha técnica corta de una llanta: «98V · Ruta / ciudad · fabricada 2026». */
export function tireSpec(t: (key: string, options?: Record<string, unknown>) => string, offer: PartsOffer): string {
  return [
    offer.loadIndex && offer.speedIndex ? String(offer.loadIndex) + offer.speedIndex : null,
    offer.usage ? t('parts.usageShort.' + offer.usage) : null,
    offer.dotYear ? t('parts.card.dot', { year: offer.dotYear }) : null,
  ]
    .filter(Boolean)
    .join(' · ');
}

export function OfferCard({
  offer,
  carId,
  showCompat,
  tag,
  footer,
  hideActions = false,
}: {
  offer: PartsOffer;
  carId: string | null;
  showCompat: boolean;
  /** add-accesorios-compatibles: etiqueta de compatibilidad (verde, ámbar, rojo o gris) bajo el título. */
  tag?: ReactNode;
  /** Acción en lugar de «Agregar» (p. ej. «Ver aros 6×139,7» en uno que no calza). */
  footer?: ReactNode;
  hideActions?: boolean;
}) {
  const { t } = useTranslation();
  const format = usePartsFormat();
  const cart = useCart();
  const inCart = cart.some((entry) => entry.offerId === offer.id);
  const href = '/accesorios/producto/' + offer.id + (carId ? '?carro=' + encodeURIComponent(carId) : '');
  const warranty = warrantyText(t, offer.warrantyMonths);
  const isTire = offer.tireSize !== null;
  const add = () =>
    addToCart({
      offerId: offer.id,
      storeId: offer.storeId,
      storeName: offer.storeName,
      title: offer.title,
      price: offer.price,
      quantity: isTire ? 4 : 1,
      install: offer.installAtStore && isTire,
      alignment: offer.installAtStore && isTire,
    });
  return (
    <article className="m-parts-card">
      <Link to={href} className="m-parts-card__media" tabIndex={-1} aria-hidden="true">
        {offer.photos[0] ? (
          <img src={offer.photos[0]} alt="" loading="lazy" />
        ) : (
          <span className="m-parts-card__placeholder">
            <CategoryIcon icon={isTire ? 'tire' : 'box'} size={72} />
          </span>
        )}
      </Link>
      {offer.sponsored ? <span className="m-parts-tag m-parts-tag--sponsored">{t('parts.card.sponsored')}</span> : null}
      {!offer.sponsored && offer.bestSeller ? <span className="m-parts-tag m-parts-tag--best">{t('parts.card.bestSeller')}</span> : null}
      <div className="m-parts-card__body">
        <div className="m-parts-card__brand">
          <BrandMark name={offer.brandName} logoUrl={offer.brandLogoUrl} size="sm" />
          <ConditionBadge condition={offer.condition} />
        </div>
        <h3 className="m-parts-card__title">
          <Link to={href}>{offer.title}</Link>
        </h3>
        {isTire ? <p className="m-parts-card__spec">{tireSpec(t, offer)}</p> : <p className="m-parts-card__spec">{offer.categoryName}</p>}
        {tag}
        <div className="m-parts-chips">
          {showCompat && offer.compatible && !offer.universal ? (
            <span className="m-parts-chip m-parts-chip--fit">✓ {t('parts.card.compatible')}</span>
          ) : null}
          {offer.universal && !isTire ? <span className="m-parts-chip">{t('parts.card.universal')}</span> : null}
          {offer.installAtStore ? <span className="m-parts-chip">{t('parts.card.installAvailable')}</span> : null}
          {!offer.installAtStore && offer.pickup ? <span className="m-parts-chip">{t('parts.card.pickup')}</span> : null}
          {offer.shipping ? <span className="m-parts-chip">{t('parts.card.shipping')}</span> : null}
          {warranty ? <span className="m-parts-chip">{warranty}</span> : null}
        </div>
        <p className="m-parts-card__price">
          {format.price(offer.price, offer.currency)} <small>{isTire ? t('parts.card.perTire') : t('parts.card.perUnit')}</small>
        </p>
        {offer.setPrice !== null ? (
          <p className="m-parts-card__set">
            {offer.setPriceMode === 'STORE' ? t('parts.card.setStore') : t('parts.card.setPartner')}{' '}
            <b>{format.price(offer.setPrice, offer.currency)}</b>
          </p>
        ) : null}
        {showCompat && offer.compatible === false ? <p className="m-parts-card__nofit">{t('parts.card.notCompatible')}</p> : null}
        <p className="m-parts-card__store">
          {offer.storeName} · {offer.canton}
        </p>
        {footer}
        {hideActions ? null : (
        <div className="m-parts-card__actions">
          {offer.stock > 0 ? (
            inCart ? (
              <Link className="m-btn m-btn--secondary m-btn--pill" to="/accesorios/carrito">
                {t('parts.card.added')}
              </Link>
            ) : (
              <button type="button" className="m-btn m-btn--primary m-btn--pill" onClick={add}>
                {t('parts.card.add')}
              </button>
            )
          ) : (
            <span className="m-parts-card__out">{t('parts.card.outOfStock')}</span>
          )}
          <Link className="m-btn m-btn--secondary m-btn--pill" to={href}>
            {t('parts.card.details')}
          </Link>
        </div>
        )}
      </div>
    </article>
  );
}

export function HowItWorks() {
  const { t } = useTranslation();
  return (
    <section className="m-parts-how" aria-labelledby="parts-how">
      <h2 id="parts-how">{t('parts.how.title')}</h2>
      <ol>
        <li>{t('parts.how.step1')}</li>
        <li>{t('parts.how.step2')}</li>
        <li>{t('parts.how.step3')}</li>
        <li>{t('parts.how.step4')}</li>
      </ol>
    </section>
  );
}

export function LegalNote() {
  const { t } = useTranslation();
  return <p className="m-parts-legal">{t('parts.legal')}</p>;
}

/** Aviso ámbar con los defectos de la tarjeta TIVE que corresponden a una categoría. */
export function TiveAlertBox({ alert, href, alignmentHref }: { alert: PartsAlert; href?: string; alignmentHref?: string }) {
  const { t } = useTranslation();
  const format = usePartsFormat();
  const defects = alert.defects
    .map((defect) =>
      [[defect.code, defect.description].filter(Boolean).join(' '), defect.rating ? '(' + t('parts.alert.rating.' + defect.rating, defect.rating.toLowerCase()) + ')' : null]
        .filter(Boolean)
        .join(' '),
    )
    .join('; ');
  const title =
    alert.category === 'llantas'
      ? t('parts.alert.title_llantas')
      : t('parts.alert.title_other', { category: alert.categoryName.toLowerCase() });
  return (
    <aside className="m-parts-alert" role="note">
      <span className="m-parts-alert__icon" aria-hidden="true">
        !
      </span>
      <div>
        <h3>{title}</h3>
        <p>{t('parts.alert.body', { date: format.date(alert.inspectionDate), defects })}</p>
        <p className="m-parts-alert__links">
          {href ? (
            <Link to={href}>
              {alert.category === 'llantas' ? t('parts.alert.cta_llantas') : t('parts.alert.cta', { category: alert.categoryName.toLowerCase() })}
            </Link>
          ) : null}
          {alignmentHref ? (
            <>
              {href ? ' · ' : null}
              <Link to={alignmentHref}>{t('parts.alert.alignment')} →</Link>
            </>
          ) : null}
        </p>
      </div>
    </aside>
  );
}
